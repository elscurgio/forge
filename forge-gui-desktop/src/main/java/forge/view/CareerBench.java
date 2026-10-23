package forge.view;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.google.common.eventbus.Subscribe;

import forge.ai.ComputerUtilMana;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.event.GameEvent;
import forge.game.event.GameEventSpellAbilityCast;
import forge.game.event.GameEventTurnPhase;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.gamemodes.career.CareerSession;
import forge.gamemodes.career.OpponentDeck;
import forge.item.IPaperCard;
import forge.model.FModel;
import forge.player.GamePlayerUtil;
import forge.util.MyRandom;

/**
 * AI-vs-AI bench over a bloc's Career AI decks. Plays random pairings and records, for every card of the bloc, how
 * often the AI had it castable (in hand at its first main phase, with the mana to pay) or activatable (on the
 * battlefield) and how often it actually cast or activated it. A card that is castable many times and never cast is
 * one the AI does not know how to play.
 *
 * <p>Usage: {@code forge bench [-b "Invasion Block"] [-g 200] [-c 120] [-s seed] [-a profile] [-o out.csv]}
 */
public final class CareerBench {
    private CareerBench() { }

    private static final class CardStats {
        int castable, cast, activatable, activated;
    }

    public static void run(String[] args) {
        FModel.initialize(null, null);
        Map<String, String> params = new HashMap<>();
        for (int i = 1; i + 1 < args.length; i += 2) {
            params.put(args[i].replaceFirst("^-", ""), args[i + 1]);
        }
        String bloc = params.getOrDefault("b", "Invasion Block");
        int games = Integer.parseInt(params.getOrDefault("g", "200"));
        int timeout = Integer.parseInt(params.getOrDefault("c", "120"));
        long seed = Long.parseLong(params.getOrDefault("s", "1"));
        String profile = params.getOrDefault("a", "");
        Path out = Paths.get(params.getOrDefault("o", "career-bench.csv"));
        MyRandom.setRandom(new Random(seed));

        CareerSession session = CareerSession.forBloc(bloc);
        Set<String> blocCards = session.getEditions().getCardNames();
        List<OpponentDeck> decks = session.getAiDecks();
        Map<String, CardStats> stats = new TreeMap<>();
        Random rng = new Random(seed);
        int draws = 0, errors = 0;
        long totalMs = 0;

        System.out.printf("Bench: %d games over %d %s AI decks, seed %d%n", games, decks.size(), bloc, seed);
        for (int g = 0; g < games; g++) {
            OpponentDeck a = decks.get(rng.nextInt(decks.size()));
            OpponentDeck b = decks.get(rng.nextInt(decks.size()));
            // alternate who sits first, so neither deck always plays first
            OpponentDeck first = g % 2 == 0 ? a : b, second = g % 2 == 0 ? b : a;
            List<RegisteredPlayer> players = new ArrayList<>();
            players.add(registered(first, 0, profile));
            players.add(registered(second, 1, profile));

            Match match = new Match(new GameRules(GameType.Career), players, "Bench");
            Game game = match.createGame();
            game.setNoGUIUser();
            game.subscribeToEvents(new Recorder(game, blocCards, stats));
            long start = System.currentTimeMillis();
            String result;
            try {
                TimeLimitedCodeBlock.runWithTimeout(() -> match.startGame(game), timeout, TimeUnit.SECONDS);
                result = game.getOutcome() == null || game.getOutcome().isDraw() ? "draw"
                        : game.getOutcome().getWinningLobbyPlayer().getName();
            } catch (TimeoutException e) {
                result = "timeout";
                draws++;
            } catch (Exception | StackOverflowError e) {
                result = "error: " + e;
                errors++;
                e.printStackTrace();
            } finally {
                game.setGameOver(GameEndReason.Draw);
            }
            long ms = System.currentTimeMillis() - start;
            totalMs += ms;
            System.out.printf("Game %d: %s vs %s -> %s (%d turns, %d ms)%n", g + 1, first.getName(), second.getName(), result,
                    game.getPhaseHandler().getTurn(), ms);
        }

        write(out, stats);
        System.out.printf("%nDone: %d games, %d timeouts, %d errors, %d ms per game. Per-card stats in %s%n",
                games, draws, errors, games == 0 ? 0 : totalMs / games, out.toAbsolutePath());
        System.out.println("Castable or activatable but never used:");
        stats.forEach((name, s) -> {
            if (s.castable > 0 && s.cast == 0 || s.activatable > 0 && s.activated == 0) {
                System.out.printf("  %-30s castable %d / cast %d, activatable %d / activated %d%n",
                        name, s.castable, s.cast, s.activatable, s.activated);
            }
        });
    }

    private static RegisteredPlayer registered(OpponentDeck deck, int seat, String profile) {
        RegisteredPlayer rp = new RegisteredPlayer(CareerSession.toDeck(deck.getName(), deck.getMain(), deck.getSideboard()));
        rp.setPlayer(GamePlayerUtil.createAiPlayer("Ai(" + (seat + 1) + ")-" + deck.getName(), seat, profile));
        return rp;
    }

    private static void write(Path out, Map<String, CardStats> stats) {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
            w.println("name,castable,cast,activatable,activated");
            stats.forEach((name, s) -> w.printf("\"%s\",%d,%d,%d,%d%n", name, s.castable, s.cast, s.activatable, s.activated));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Counts castable and activatable cards at each player's first main phase, and every cast and activation. */
    public static final class Recorder {
        private final Game game;
        private final Set<String> blocCards;
        private final Map<String, CardStats> stats;

        Recorder(Game game, Set<String> blocCards, Map<String, CardStats> stats) {
            this.game = game;
            this.blocCards = blocCards;
            this.stats = stats;
        }

        @Subscribe
        public void receive(GameEvent ev) {
            if (ev instanceof GameEventTurnPhase phase && phase.phase() == PhaseType.MAIN1) {
                Player player = game.getPhaseHandler().getPlayerTurn();
                for (Card c : player.getCardsIn(ZoneType.Hand)) {
                    if (!c.isLand() && usable(c, player, true)) {
                        stats(c).ifPresent(s -> s.castable++);
                    }
                }
                for (Card c : player.getCardsIn(ZoneType.Battlefield)) {
                    if (usable(c, player, false)) {
                        stats(c).ifPresent(s -> s.activatable++);
                    }
                }
            } else if (ev instanceof GameEventSpellAbilityCast cast && !cast.si().isTrigger()) {
                Card host = cast.sa().getHostCard() == null ? null : game.findById(cast.sa().getHostCard().getId());
                if (host != null) {
                    stats(host).ifPresent(s -> {
                        if (cast.sa().isSpell()) {
                            s.cast++;
                        } else {
                            s.activated++;
                        }
                    });
                }
            }
        }

        private Optional<CardStats> stats(Card c) {
            IPaperCard paper = c.getPaperCard();
            String name = paper == null ? c.getName() : paper.getName();
            if (!blocCards.contains(name)) {
                return Optional.empty();
            }
            return Optional.of(stats.computeIfAbsent(name, n -> new CardStats()));
        }

        /** A spell of the card the player could cast now, or a non-mana ability it could activate now. */
        private static boolean usable(Card c, Player player, boolean spells) {
            for (SpellAbility sa : c.getAllSpellAbilities()) {
                if (spells ? !sa.isSpell() : !sa.isActivatedAbility() || sa.isManaAbility()) {
                    continue;
                }
                sa.setActivatingPlayer(player);
                if (sa.canPlay() && ComputerUtilMana.canPayManaCost(sa, player, 0, false)) {
                    return true;
                }
            }
            return false;
        }
    }
}
