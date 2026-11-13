package forge.view;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import forge.deck.Deck;
import forge.deck.io.DeckSerializer;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.player.RegisteredPlayer;
import forge.item.PaperCard;
import forge.model.FModel;
import forge.player.GamePlayerUtil;
import forge.util.MyRandom;

/**
 * AI-vs-AI bench over a folder of .dck files. Every deck of the pool plays every deck of the pool (itself included) and
 * every optional reference deck, who sits first alternating from game to game. Prints a win-rate table per matchup,
 * counts timeouts and exceptions, and writes the same per-card castable/cast/activatable/activated CSV as
 * {@link CareerBench} for the cards of the pool decks.
 *
 * <p>Usage: {@code forge deckbench -d poolDir [-r referenceDir] [-g 20] [-c 120] [-s seed] [-a profile] [-o out.csv]}
 * where {@code -g} is the number of games per ordered pairing.
 */
public final class DeckBench {
    private DeckBench() { }

    private static final class Tally {
        int wins, losses, draws;
    }

    public static void run(String[] args) {
        FModel.initialize(null, null);
        Map<String, String> params = new HashMap<>();
        for (int i = 1; i + 1 < args.length; i += 2) {
            params.put(args[i].replaceFirst("^-", ""), args[i + 1]);
        }
        int games = Integer.parseInt(params.getOrDefault("g", "20"));
        int timeout = Integer.parseInt(params.getOrDefault("c", "120"));
        long seed = Long.parseLong(params.getOrDefault("s", "1"));
        String profile = params.getOrDefault("a", "");
        Path out = Paths.get(params.getOrDefault("o", "deck-bench.csv"));
        MyRandom.setRandom(new Random(seed));

        List<Deck> pool = load(params.get("d"));
        List<Deck> reference = params.containsKey("r") ? load(params.get("r")) : new ArrayList<>();
        if (pool.isEmpty()) {
            System.out.println("No deck in " + params.get("d"));
            return;
        }
        Set<String> cards = new HashSet<>();
        for (Deck d : pool) {
            for (Map.Entry<PaperCard, Integer> e : d.getAllCardsInASinglePool()) {
                cards.add(e.getKey().getName());
            }
        }

        Map<String, CareerBench.CardStats> stats = new TreeMap<>();
        Map<String, Tally> matchups = new TreeMap<>();
        int timeouts = 0, errors = 0, played = 0;
        long totalMs = 0;
        System.out.printf("DeckBench: %d pool decks, %d reference decks, %d games per pairing, seed %d%n",
                pool.size(), reference.size(), games, seed);

        for (Deck a : pool) {
            List<Deck> opponents = new ArrayList<>(pool);
            opponents.addAll(reference);
            for (Deck b : opponents) {
                for (int g = 0; g < games; g++) {
                    boolean aFirst = g % 2 == 0;
                    Deck first = aFirst ? a : b, second = aFirst ? b : a;
                    List<RegisteredPlayer> players = new ArrayList<>();
                    players.add(registered(first, 0, profile));
                    players.add(registered(second, 1, profile));
                    Match match = new Match(new GameRules(GameType.Constructed), players, "DeckBench");
                    Game game = match.createGame();
                    game.setNoGUIUser();
                    game.subscribeToEvents(new CareerBench.Recorder(game, cards, stats));
                    long start = System.currentTimeMillis();
                    String winner = "draw";
                    try {
                        TimeLimitedCodeBlock.runWithTimeout(() -> match.startGame(game), timeout, TimeUnit.SECONDS);
                        if (game.getOutcome() != null && !game.getOutcome().isDraw()) {
                            winner = game.getOutcome().getWinningLobbyPlayer().getName();
                        }
                    } catch (TimeoutException e) {
                        winner = "timeout";
                        timeouts++;
                    } catch (Exception | StackOverflowError e) {
                        winner = "error";
                        errors++;
                        e.printStackTrace();
                    } finally {
                        game.setGameOver(GameEndReason.Draw);
                    }
                    long ms = System.currentTimeMillis() - start;
                    totalMs += ms;
                    played++;
                    // seat 0 is "first": the winner's name starts with its deck name
                    boolean aWon = winner.endsWith("-" + a.getName()) && (aFirst ? winner.startsWith("Ai(1)") : winner.startsWith("Ai(2)"));
                    boolean bWon = winner.endsWith("-" + b.getName()) && (aFirst ? winner.startsWith("Ai(2)") : winner.startsWith("Ai(1)"));
                    Tally t = matchups.computeIfAbsent(a.getName() + " vs " + b.getName(), k -> new Tally());
                    if (aWon) {
                        t.wins++;
                    } else if (bWon) {
                        t.losses++;
                    } else {
                        t.draws++;
                    }
                    System.out.printf("%s vs %s (%s first) -> %s, %d turns, %d ms%n", a.getName(), b.getName(),
                            first.getName(), winner, game.getPhaseHandler().getTurn(), ms);
                }
            }
        }

        CareerBench.write(out, stats);
        System.out.printf("%nMatchups (wins-losses-draws or timeouts, for the first-named deck):%n");
        matchups.forEach((k, t) -> System.out.printf("  %-90s %d-%d-%d%n", k, t.wins, t.losses, t.draws));
        System.out.printf("%nDone: %d games, %d timeouts, %d errors, %d ms per game. Per-card stats in %s%n",
                played, timeouts, errors, played == 0 ? 0 : totalMs / played, out.toAbsolutePath());
        System.out.println("Castable or activatable but never used:");
        stats.forEach((name, s) -> {
            if (s.castable > 0 && s.cast == 0 || s.activatable > 0 && s.activated == 0) {
                System.out.printf("  %-30s castable %d / cast %d, activatable %d / activated %d%n",
                        name, s.castable, s.cast, s.activatable, s.activated);
            }
        });
    }

    private static List<Deck> load(String dir) {
        List<Deck> decks = new ArrayList<>();
        File[] files = dir == null ? null : new File(dir).listFiles((d, n) -> n.endsWith(".dck"));
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                Deck deck = DeckSerializer.fromFile(f);
                if (deck != null) {
                    decks.add(deck);
                }
            }
        }
        return decks;
    }

    private static RegisteredPlayer registered(Deck deck, int seat, String profile) {
        RegisteredPlayer rp = new RegisteredPlayer(deck);
        rp.setPlayer(GamePlayerUtil.createAiPlayer("Ai(" + (seat + 1) + ")-" + deck.getName(), seat, profile));
        return rp;
    }
}
