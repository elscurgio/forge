package forge.ai.premodern;

import com.google.common.eventbus.Subscribe;
import com.google.gson.Gson;
import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.SeatContext.Seat;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.event.GameEvent;
import forge.game.event.GameEventLandPlayed;
import forge.game.player.Player;
import forge.game.spellability.LandAbility;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

/** T03A proof of concept for a G1 main phase with two legal land plays. */
public class PremodernTwinIsolationTest extends PremodernAiTest {
    private static final Gson JSON = new Gson();
    private static final List<String> LANDS = List.of("Island", "Mountain");
    private static final long SEED = 417;

    @Test
    public void equalViewsProduceEqualForgeTransitionsWithoutTouchingEitherGame() throws Exception {
        Game first = twin(false);
        Game second = twin(true);
        Simulator.Request a = request(first, 2);
        Simulator.Request b = request(second, 2);
        assertEquals(a, b);

        String inputA = JSON.toJson(project(a));
        String inputB = JSON.toJson(project(b));
        assertEquals(inputA, inputB);

        AtomicInteger callbacks = new AtomicInteger();
        for (Game game : List.of(first, second)) {
            game.subscribeToEvents(new Object() {
                @Subscribe public void receive(GameEvent event) { callbacks.incrementAndGet(); }
            });
        }
        Random original = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(SEED));
            Random installed = MyRandom.getRandom();
            long calls = MyRandom.callCount();
            int games = idCounter(Game.class);
            int abilities = idCounter(SpellAbility.class);
            Simulator.Request limited = request(first, 1);
            List<Reply> replies = runWorker(List.of(inputA, inputB, inputA, JSON.toJson(project(limited))));
            assertEquals(replies.size(), 4);
            var resultA = bind(a, replies.get(0));
            var resultB = bind(b, replies.get(1));
            assertEquals(resultA.scoresFor(a), resultB.scoresFor(b));
            assertEquals(replies.get(0), replies.get(2));
            assertTrue(resultA.complete());
            assertEquals(resultA.successors(), 2);
            assertEquals(resultA.scoresFor(a).size(), 2);
            var partial = bind(limited, replies.get(3));
            assertEquals(partial.successors(), 1);
            assertEquals(partial.complete(), false);

            assertSame(MyRandom.getRandom(), installed);
            assertEquals(MyRandom.callCount(), calls);
            assertEquals(MyRandom.getRandom().nextInt(), new Random(SEED).nextInt());
            assertEquals(idCounter(Game.class), games);
            assertEquals(idCounter(SpellAbility.class), abilities);
            assertEquals(callbacks.get(), 0);
            assertEquals(request(first, 2), a);
            assertEquals(request(second, 2), b);
        } finally {
            MyRandom.setRandom(original);
        }
    }

    private Game twin(boolean reverse) {
        Game game = initAndCreateGame();
        var own = game.getPlayers().get(1);
        var opponent = game.getPlayers().get(0);
        LANDS.forEach(name -> addCardToZone(name, own, ZoneType.Hand));
        var unknown = new ArrayList<>(List.of("Island", "Mountain", "Island", "Mountain"));
        if (reverse) {
            Collections.reverse(unknown);
        }
        for (int i = 0; i < 58; i++) {
            addCardToZone(unknown.get(i % unknown.size()), own, ZoneType.Library);
        }
        addCardToZone(reverse ? "Mountain" : "Island", opponent, ZoneType.Hand);
        for (int i = 1; i < 60; i++) {
            addCardToZone(unknown.get(i % unknown.size()), opponent, ZoneType.Library);
        }
        return game;
    }

    private static Simulator.Request request(Game game, int budget) {
        var own = game.getPlayers().get(1);
        var opponent = game.getPlayers().get(0);
        var deck = new Registration(new DeckProfile("lands", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "T03A test", List.of("LAND"), Map.of(), Map.of(), Map.of(), Map.of()),
                Map.of("Island", 30, "Mountain", 30), Map.of("Plains", 15), "b".repeat(64));
        var context = new SeatContext(Seat.SECOND, deck, deck, 1, List.of());
        List<SeenObject> objects = new ArrayList<>();
        for (Card card : own.getCardsIn(ZoneType.Hand)) {
            objects.add(new SeenObject(objects.size(), Seat.SECOND, AuthorizedView.Zone.HAND,
                    Optional.of(new Face(card.getName(), Access.OWN)), false, false, OptionalInt.empty()));
        }
        var view = new AuthorizedView(context, 1, 1, game.getPhaseHandler().getPhase().name(),
                Seat.SECOND, totals(own), totals(opponent), objects);
        var options = objects.stream().map(object -> new Action(
                new Action.Key(object.face().orElseThrow().name(), object.rank()),
                Action.Kind.PLAY, List.of(), 0, List.of(), List.of())).toList();
        return new Simulator.Request(new Decision(view, options), Simulator.Mode.ALL_CHOICES, SEED, budget);
    }

    private static Totals totals(Player player) {
        return new Totals(player.getLife(), player.getZone(ZoneType.Hand).size(),
                player.getZone(ZoneType.Library).size());
    }

    private record Input(List<String> hand, Totals own, Totals opponent, Map<String, Integer> ownMain,
                         Map<String, Integer> opponentMain, List<Action.Key> actions, long seed, int budget) {}
    private record Reply(List<Integer> scores) {}

    private static Input project(Simulator.Request request) {
        var view = request.decision().view();
        return new Input(view.objects().stream().map(object -> object.face().orElseThrow().name()).toList(),
                view.own(), view.opponent(), view.context().own().main(), view.context().opponent().main(),
                request.decision().options().stream().map(Action::key).toList(), request.seed(),
                request.successorBudget());
    }

    private static Simulator.Evaluation bind(Simulator.Request request, Reply reply) {
        var options = request.decision().options();
        Map<Action.Key, Integer> scores = new LinkedHashMap<>();
        for (int i = 0; i < reply.scores().size(); i++) {
            scores.put(options.get(i).key(), reply.scores().get(i));
        }
        return request.result(scores, scores.size(), scores.size() == options.size());
    }

    private static List<Reply> runWorker(List<String> requests) throws Exception {
        Path dir = Files.createTempDirectory("forge-t03a");
        Path input = dir.resolve("requests.jsonl");
        Path output = dir.resolve("replies.jsonl");
        Path log = dir.resolve("worker.log");
        try {
            Files.write(input, requests);
            Path java = Path.of(System.getProperty("java.home"), "bin", "java");
            String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
            Process worker = new ProcessBuilder(java.toString(), "-Djava.awt.headless=true", "-cp", classpath,
                    PremodernTwinIsolationTest.class.getName(), input.toString(), output.toString())
                    .redirectErrorStream(true).redirectOutput(log.toFile()).start();
            try {
                assertTrue(worker.waitFor(180, TimeUnit.SECONDS), "T03A worker timed out");
                assertEquals(worker.exitValue(), 0, Files.readString(log));
                return Files.readAllLines(output).stream().map(line -> JSON.fromJson(line, Reply.class)).toList();
            } finally {
                if (worker.isAlive()) {
                    worker.destroyForcibly();
                    worker.waitFor();
                }
            }
        } finally {
            for (Path path : List.of(input, output, log, dir)) {
                Files.deleteIfExists(path);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        var worker = new PremodernTwinIsolationTest();
        worker.initializeModel();
        List<String> replies = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(args[0]))) {
            replies.add(JSON.toJson(worker.simulate(JSON.fromJson(line, Input.class))));
        }
        Files.write(Path.of(args[1]), replies);
        System.exit(0);
    }

    private Reply simulate(Input input) {
        Random random = new Random(input.seed());
        List<String> ownUnknown = sample(input.ownMain(), input.hand(), random);
        List<String> opponentUnknown = sample(input.opponentMain(), List.of(), random);
        assertEquals(ownUnknown.size(), input.own().librarySize());
        assertEquals(opponentUnknown.size(), input.opponent().librarySize() + input.opponent().handSize());
        MyRandom.setRandom(new Random(input.seed()));
        // Exercise an engine RNG draw on a hypothetical world without returning its identity.
        assertTrue(input.opponentMain().containsKey(
                opponentUnknown.get(MyRandom.getRandom().nextInt(opponentUnknown.size()))));
        List<Integer> scores = new ArrayList<>();
        for (Action.Key action : input.actions().stream().limit(input.budget()).toList()) {
            Game game = initAndCreateGame();
            Player own = game.getPlayers().get(1);
            Player opponent = game.getPlayers().get(0);
            own.setLife(input.own().life(), null);
            opponent.setLife(input.opponent().life(), null);
            ownUnknown.forEach(name -> addCardToZone(name, own, ZoneType.Library));
            for (int i = 0; i < opponentUnknown.size(); i++) {
                addCardToZone(opponentUnknown.get(i), opponent,
                        i < input.opponent().handSize() ? ZoneType.Hand : ZoneType.Library);
            }
            var cards = input.hand().stream().map(name -> addCardToZone(name, own, ZoneType.Hand)).toList();
            Card land = cards.get(action.rank());
            assertEquals(land.getName(), action.value());
            LandAbility play = new LandAbility(land, land.getCurrentState());
            play.setActivatingPlayer(own);
            var played = new AtomicInteger();
            game.subscribeToEvents(new Object() {
                @Subscribe public void receive(GameEventLandPlayed event) { played.incrementAndGet(); }
            });
            assertTrue(play.canPlay());
            play.resolve();
            assertEquals(played.get(), 1);
            assertEquals(own.getLandsPlayedThisTurn(), 1);
            assertEquals(own.getZone(ZoneType.Hand).size(), input.own().handSize() - 1);
            assertTrue(land.isInZone(ZoneType.Battlefield));
            scores.add(own.getZone(ZoneType.Battlefield).size());
        }
        return new Reply(scores);
    }

    private static List<String> sample(Map<String, Integer> main, List<String> known, Random random) {
        List<String> cards = new ArrayList<>();
        main.keySet().stream().sorted().forEach(name -> cards.addAll(Collections.nCopies(main.get(name), name)));
        known.forEach(name -> assertTrue(cards.remove(name), "Known card absent from registration"));
        Collections.shuffle(cards, random);
        return cards;
    }

    private static int idCounter(Class<?> type) throws ReflectiveOperationException {
        var counter = type.getDeclaredField("maxId");
        counter.setAccessible(true);
        return counter.getInt(null);
    }
}
