package forge.ai.premodern;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;

import org.testng.annotations.Test;

import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext.Seat;
import forge.util.MyRandom;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

public class PremodernOpeningSimulatorTest {
    @Test
    public void forgeWorkerPlaysBothLandAlternativesInTheSameSampleWithoutTouchingParentRng() throws Exception {
        var island = option("Island", 0, Action.Kind.PLAY);
        var mountain = option("Mountain", 1, Action.Kind.PLAY);
        var pass = option("pass", 0, Action.Kind.PASS);
        var view = opening();
        var decision = new Decision(view, List.of(island, mountain, pass));
        var request = new Simulator.Request(decision, Simulator.Mode.ALL_CHOICES, 417, 3);
        Path home = Files.createTempDirectory("premodern-opening-worker");
        Random previous = MyRandom.getRandom();
        try (var simulator = new PremodernOpeningSimulator(home, Duration.ofSeconds(100))) {
            MyRandom.setRandom(new Random(14));
            Random parent = MyRandom.getRandom();
            long calls = MyRandom.callCount();
            var first = simulator.evaluate(request);
            assertTrue(first.complete());
            assertEquals(first.successors(), 3);
            assertEquals(first.scoresFor(request), Map.of(island.key(), 1, mountain.key(), 1, pass.key(), 0));

            var limited = new Simulator.Request(decision, Simulator.Mode.ALL_CHOICES, 417, 1);
            var partial = simulator.evaluate(limited);
            assertFalse(partial.complete());
            assertEquals(partial.successors(), 1);
            assertEquals(partial.scoresFor(limited), Map.of(island.key(), 1));

            var unsupported = new Simulator.Request(new Decision(view, List.of(pass,
                    option("attack", 0, Action.Kind.ATTACK))), Simulator.Mode.ALL_CHOICES, 417, 3);
            assertFalse(simulator.evaluate(unsupported).complete());
            assertTrue(simulator.evaluate(unsupported).scoresFor(unsupported).isEmpty());
            assertSame(MyRandom.getRandom(), parent);
            assertEquals(MyRandom.callCount(), calls);
            assertEquals(parent.nextInt(), new Random(14).nextInt());
        } finally {
            MyRandom.setRandom(previous);
            try (var paths = Files.walk(home)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private static Action option(String key, int rank, Action.Kind kind) {
        return new Action(new Action.Key(key, rank), kind, List.of(), 0, List.of(), List.of());
    }

    private static AuthorizedView opening() {
        var profile = new DeckProfile("worker-test", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "Worker test", List.of("TEST"), Map.of(), Map.of(), Map.of(), Map.of());
        var deck = new Registration(profile, Map.of("Island", 30, "Mountain", 30),
                Map.of("Plains", 15), "b".repeat(64));
        var context = new SeatContext(Seat.FIRST, deck, deck, 1, List.of());
        return new AuthorizedView(context, 1, 1, "MAIN1", Seat.FIRST, new Totals(20, 2, 58),
                new Totals(20, 7, 53), List.of(ownCard(0, "Island"), ownCard(1, "Mountain")));
    }

    private static SeenObject ownCard(int rank, String name) {
        return new SeenObject(rank, Seat.FIRST, Zone.HAND, Optional.of(new Face(name, Access.OWN)),
                false, false, OptionalInt.empty());
    }
}
