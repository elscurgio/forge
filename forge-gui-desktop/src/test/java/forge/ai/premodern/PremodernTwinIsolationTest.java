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
import static org.testng.Assert.assertThrows;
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
        List<Game> gamesUnderTest = List.of(first, second);
        var undoBefore = gamesUnderTest.stream().map(PremodernTwinIsolationTest::prepareUndo).toList();
        Simulator.Request a = request(first, 2);
        Simulator.Request b = request(second, 2);
        assertEquals(a, b);

        String inputA = JSON.toJson(project(a));
        String inputB = JSON.toJson(project(b));
        assertEquals(inputA, inputB);

        AtomicInteger callbacks = new AtomicInteger();
        for (Game game : gamesUnderTest) {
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
            var firstCall = new PendingRequest(1, a);
            var secondCall = new PendingRequest(2, b);
            var replay = new PendingRequest(3, a);
            var limitedCall = new PendingRequest(4, limited);
            List<Reply> replies = runWorker(List.of(firstCall, secondCall, replay, limitedCall).stream()
                    .map(PendingRequest::toWorkerRequest).toList());
            assertEquals(replies.size(), 4);
            assertThrows(IllegalArgumentException.class, () -> bind(firstCall, replies.get(1)));
            assertThrows(IllegalArgumentException.class, () -> bind(replay, replies.get(0)));
            assertThrows(IllegalArgumentException.class, () -> bind(firstCall,
                    new Reply(firstCall.id(), List.of(new Score(new Action.Key("foreign", 0), 1)))));
            var resultA = bind(firstCall, replies.get(0));
            var resultB = bind(secondCall, replies.get(1));
            assertThrows(IllegalArgumentException.class, () -> resultB.scoresFor(a));
            assertEquals(resultA.scoresFor(a), resultB.scoresFor(b));
            assertEquals(bind(replay, replies.get(2)).scoresFor(a), resultA.scoresFor(a));
            assertTrue(resultA.complete());
            assertEquals(resultA.successors(), 2);
            assertEquals(resultA.scoresFor(a).size(), 2);
            var partial = bind(limitedCall, replies.get(3));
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
            assertEquals(gamesUnderTest.stream().map(PremodernTwinIsolationTest::undoState).toList(), undoBefore);
            // Demonstrate that the saved entry still restores its original state.
            for (Game game : gamesUnderTest) {
                assertTrue(game.getUndoManager().undo(game));
                assertEquals(game.getPlayers().get(1).getLife(), 19);
            }
        } finally {
            MyRandom.setRandom(original);
        }
    }

    private record UndoState(int depth, boolean available, String reason) {}

    private static UndoState undoState(Game game) {
        var undo = game.getUndoManager();
        return new UndoState(undo.depth(), undo.canUndo(game.getPlayers().get(1)), undo.whyNot());
    }

    private static UndoState prepareUndo(Game game) {
        Player owner = game.getPlayers().get(1);
        var undo = game.getUndoManager();
        owner.setLife(19, null);
        undo.checkpoint(game, owner);
        owner.setLife(20, null);
        undo.checkpoint(game, owner);
        var state = undoState(game);
        assertTrue(state.available() && state.depth() > 0, "Fixture must have usable undo history");
        return state;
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
    private record WorkerRequest(long id, Input input) {}
    /** Kept in the parent JVM so an equal view cannot substitute for the issuing request. */
    private record PendingRequest(long id, Simulator.Request issuer) {
        WorkerRequest toWorkerRequest() {
            return new WorkerRequest(id, project(issuer));
        }
    }
    private record Score(Action.Key action, int value) {}
    private record Reply(long id, List<Score> scores) {}

    private static Input project(Simulator.Request request) {
        var view = request.decision().view();
        return new Input(view.objects().stream().map(object -> object.face().orElseThrow().name()).toList(),
                view.own(), view.opponent(), view.context().own().main(), view.context().opponent().main(),
                request.decision().options().stream().map(Action::key).toList(), request.seed(),
                request.successorBudget());
    }

    private static Simulator.Evaluation bind(PendingRequest sent, Reply reply) {
        if (reply.id() != sent.id()) {
            throw new IllegalArgumentException("Reply does not belong to this request");
        }
        var request = sent.issuer();
        Map<Action.Key, Integer> scores = new LinkedHashMap<>();
        for (Score score : reply.scores()) {
            if (scores.putIfAbsent(score.action(), score.value()) != null) {
                throw new IllegalArgumentException("Duplicate action score");
            }
        }
        return request.result(scores, scores.size(), scores.size() == request.decision().options().size());
    }

    private static List<Reply> runWorker(List<WorkerRequest> requests) throws Exception {
        Path dir = Files.createTempDirectory("forge-t03a");
        Path input = dir.resolve("requests.jsonl");
        Path output = dir.resolve("replies.jsonl");
        Path log = dir.resolve("worker.log");
        try {
            Files.write(input, requests.stream().map(JSON::toJson).toList());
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
            var request = JSON.fromJson(line, WorkerRequest.class);
            replies.add(JSON.toJson(new Reply(request.id(), worker.simulate(request.input()))));
        }
        Files.write(Path.of(args[1]), replies);
        System.exit(0);
    }

    private List<Score> simulate(Input input) {
        Random random = new Random(input.seed());
        List<String> ownUnknown = sample(input.ownMain(), input.hand(), random);
        List<String> opponentUnknown = sample(input.opponentMain(), List.of(), random);
        assertEquals(ownUnknown.size(), input.own().librarySize());
        assertEquals(opponentUnknown.size(), input.opponent().librarySize() + input.opponent().handSize());
        MyRandom.setRandom(new Random(input.seed()));
        // Exercise an engine RNG draw on a hypothetical world without returning its identity.
        assertTrue(input.opponentMain().containsKey(
                opponentUnknown.get(MyRandom.getRandom().nextInt(opponentUnknown.size()))));
        List<Score> scores = new ArrayList<>();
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
            scores.add(new Score(action, own.getZone(ZoneType.Battlefield).size()));
        }
        return scores;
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
