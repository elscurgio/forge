package forge.gui.control;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Observable;
import java.util.Observer;

import com.google.common.collect.Multiset;
import com.google.common.eventbus.Subscribe;

import forge.ai.AiDecisionTrace;
import forge.game.card.CounterType;
import forge.game.Game;
import forge.game.GameLogEntry;
import forge.game.card.Card;
import forge.game.event.GameEvent;
import forge.game.event.GameEventGameFinished;
import forge.game.event.GameEventPlayerPriority;
import forge.game.event.GameEventPriorityPassed;
import forge.game.player.Player;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.zone.ZoneType;
import forge.localinstance.properties.ForgeConstants;

/**
 * AI review mode: AI vs AI, the game stops each time an AI passes priority at a meaningful moment,
 * the spectator can type a comment, and everything (game log, hands, AI reasoning, comments) is written
 * to a text file under {@code <user dir>/ai-review/} for later analysis.
 * When a human plays against the AI ({@link #watch}), the game never stops and comments are written as they come.
 */
public class AiReviewSession implements Observer {
    public static final String COMMENT_PREFIX = "[Commentaire] ";

    private static volatile AiReviewSession current;

    private final Game game;
    private final PrintWriter out;
    private final File file;
    private int logEntriesWritten = 0;
    private int skipUntilTurn = -1;
    private String pendingComment = null;
    /** a human plays: no "Continuer" will come to write the comment */
    private final boolean playing;

    public static AiReviewSession getCurrent() {
        return current;
    }

    /** Called by the desktop prompt when the spectator typed a comment before continuing. */
    public static void submitComment(final String comment) {
        final AiReviewSession session = current;
        if (session != null && comment != null && !comment.isBlank()) {
            if (session.playing) {
                session.writeComment(comment.trim());
            } else {
                session.pendingComment = comment.trim();
            }
        }
    }

    /** A human plays against the AI: log the game without stopping it, until it ends. */
    public static AiReviewSession watch(final Game game) {
        final AiReviewSession session = new AiReviewSession(game, true);
        game.subscribeToEvents(new Object() {
            @Subscribe
            public void receive(final GameEvent ev) {
                if (ev instanceof GameEventPlayerPriority) {
                    session.onPriority();
                } else if (ev instanceof GameEventPriorityPassed passed) {
                    session.onPriorityPassed(passed);
                } else if (ev instanceof GameEventGameFinished) {
                    session.close();
                }
            }
        });
        return session;
    }

    public AiReviewSession(final Game game0) {
        this(game0, false);
    }

    public AiReviewSession(final Game game0, final boolean playing0) {
        game = game0;
        playing = playing0;
        final List<String> decks = new ArrayList<>();
        for (final Player p : game.getRegisteredPlayers()) {
            decks.add(p.getRegisteredPlayer().getDeck().getName());
        }
        final String stamp = new SimpleDateFormat("yyyy-MM-dd_HHmmss").format(new Date());
        final String name = (stamp + "_" + String.join("_vs_", decks)).replaceAll("[^A-Za-z0-9._-]+", "-");
        final File dir = new File(ForgeConstants.USER_DIR, "ai-review");
        dir.mkdirs();
        file = new File(dir, name + ".log");
        PrintWriter w;
        try {
            w = new PrintWriter(Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8), true);
        } catch (final IOException e) {
            e.printStackTrace();
            w = new PrintWriter(System.out, true);
        }
        out = w;
        out.println("=== REVUE AI: " + String.join(" vs ", decks) + " (" + stamp + ")");
        for (final Player p : game.getRegisteredPlayers()) {
            out.println("Joueur " + p.getName() + " : deck " + p.getRegisteredPlayer().getDeck().getName());
        }
        current = this;
        AiDecisionTrace.setEnabled(true);
        game.getGameLog().addObserver(this);
    }

    public File getFile() {
        return file;
    }

    // ---- game log mirroring ------------------------------------------------

    @Override
    public synchronized void update(final Observable o, final Object arg) {
        final List<GameLogEntry> all = game.getGameLog().getAllEntries();
        if (all.size() < logEntriesWritten) {
            logEntriesWritten = all.size(); // undo truncated the log
        }
        for (int i = logEntriesWritten; i < all.size(); i++) {
            final GameLogEntry e = all.get(i);
            if (e.message().startsWith(COMMENT_PREFIX)) {
                continue; // written as ### COMMENTAIRE already
            }
            out.println("  " + e.type().getCaption() + ": " + e.message());
        }
        logEntriesWritten = all.size();
    }

    // ---- priority handling -------------------------------------------------

    /** A new priority starts: flush the AI's reasoning about its previous decision (the one that led to a play). */
    public synchronized void onPriority() {
        final List<String> trace = AiDecisionTrace.take();
        if (!trace.isEmpty()) {
            out.println("  -- Raisonnement AI (action choisie = dernière ligne WillPlay) :");
            for (final String l : trace) {
                out.println("     " + l);
            }
        }
    }

    /**
     * Writes the snapshot of a pass and tells whether the game should stop for the spectator.
     */
    public synchronized boolean onPriorityPassed(final GameEventPriorityPassed ev) {
        final List<String> trace = AiDecisionTrace.take();
        final boolean stop = isMeaningful(ev) && game.getPhaseHandler().getTurn() >= skipUntilTurn;

        out.println();
        out.println(">>> PASSE " + ev.player() + " | tour " + game.getPhaseHandler().getTurn() + " (" + ev.turn() + ") | "
                + ev.phase().nameForUi + (ev.stackEmpty() ? "" : " | pile non vide") + (stop ? "" : " | (sans pause)"));
        if (!trace.isEmpty()) {
            out.println("  -- Raisonnement AI (rien retenu) :");
            for (final String l : trace) {
                out.println("     " + l);
            }
        }
        if (stop) {
            writeSnapshot();
        }
        return stop;
    }

    /** Stops on a non-empty stack, in main phases, on declared attackers/blockers and in the end step. */
    private boolean isMeaningful(final GameEventPriorityPassed ev) {
        if (!ev.stackEmpty()) {
            return true;
        }
        return switch (ev.phase()) {
            case MAIN1, MAIN2, END_OF_TURN -> true;
            case COMBAT_DECLARE_ATTACKERS, COMBAT_DECLARE_BLOCKERS -> game.getCombat() != null && !game.getCombat().getAttackers().isEmpty();
            default -> false;
        };
    }

    private String lastSnapshot = null;

    /** Writes the board, or a short note when nothing changed since the last stop. */
    private void writeSnapshot() {
        final StringWriter sw = new StringWriter();
        final PrintWriter out = new PrintWriter(sw);
        for (final Player p : game.getRegisteredPlayers()) {
            out.println("  [" + p.getName() + "] PV " + p.getLife()
                    + (p.getPoisonCounters() > 0 ? ", poison " + p.getPoisonCounters() : "")
                    + ", bibliothèque " + p.getCardsIn(ZoneType.Library).size());
            out.println("    Main (" + p.getCardsIn(ZoneType.Hand).size() + ") : " + names(p.getCardsIn(ZoneType.Hand)));
            out.println("    Champ de bataille : " + battlefield(p));
            out.println("    Cimetière : " + names(p.getCardsIn(ZoneType.Graveyard)));
            if (!p.getCardsIn(ZoneType.Exile).isEmpty()) {
                out.println("    Exil : " + names(p.getCardsIn(ZoneType.Exile)));
            }
        }
        if (!game.getStack().isEmpty()) {
            out.println("  Pile :");
            for (final SpellAbilityStackInstance si : game.getStack()) {
                out.println("    - " + si.getStackDescription());
            }
        }
        out.flush();
        final String snapshot = sw.toString();
        if (snapshot.equals(lastSnapshot)) {
            this.out.println("  == ÉTAT inchangé ==");
        } else {
            this.out.println("  == ÉTAT ==");
            this.out.print(snapshot);
            lastSnapshot = snapshot;
        }
    }

    private static String names(final Iterable<Card> cards) {
        final List<String> l = new ArrayList<>();
        for (final Card c : cards) {
            l.add(c.getName());
        }
        return l.isEmpty() ? "-" : String.join(", ", l);
    }

    private static String battlefield(final Player p) {
        final List<String> l = new ArrayList<>();
        for (final Card c : p.getCardsIn(ZoneType.Battlefield)) {
            final StringBuilder sb = new StringBuilder(c.getName());
            if (c.isCreature()) {
                sb.append(' ').append(c.getNetPower()).append('/').append(c.getNetToughness());
            }
            if (c.isTapped()) {
                sb.append(" (engagé)");
            }
            if (c.isSick()) {
                sb.append(" (mal d'invocation)");
            }
            final Multiset<CounterType> counters = c.getCounters();
            for (final Multiset.Entry<CounterType> e : counters.entrySet()) {
                sb.append(" [").append(e.getCount()).append(' ').append(e.getElement()).append(']');
            }
            l.add(sb.toString());
        }
        return l.isEmpty() ? "-" : String.join(" ; ", l);
    }

    // ---- spectator decisions -----------------------------------------------

    /** Spectator pressed "Continuer" (or "Fin du tour" when {@code toNextTurn}). */
    public synchronized void onContinue(final boolean toNextTurn) {
        final String comment = pendingComment;
        pendingComment = null;
        if (comment != null) {
            writeComment(comment);
        }
        if (toNextTurn) {
            skipUntilTurn = game.getPhaseHandler().getTurn() + 1;
            out.println("  (spectateur : avance jusqu'au tour " + skipUntilTurn + ")");
        }
    }

    private synchronized void writeComment(final String comment) {
        out.println("### COMMENTAIRE: " + comment);
        game.getGameLog().add(forge.game.GameLogEntryType.INFORMATION, COMMENT_PREFIX + comment);
    }

    public synchronized void close() {
        if (game.getOutcome() != null) {
            out.println();
            out.println("=== RÉSULTAT ===");
            for (final String s : game.getOutcome().getOutcomeStrings()) {
                out.println(s);
            }
        }
        game.getGameLog().deleteObserver(this);
        AiDecisionTrace.setEnabled(false);
        out.close();
        if (current == this) {
            current = null;
        }
    }
}
