package forge.ai.premodern;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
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
import forge.ai.premodern.AuthorizedView.StackLine;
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
            var attack = new Action(new Action.Key("attack", 0), Action.Kind.ATTACK,
                    List.of(), 0, List.of("0"), List.of());
            var hold = option("hold", 0, Action.Kind.ATTACK);
            var combat = new Decision(combat(), List.of(attack, hold));
            var combatRequest = new Simulator.Request(combat, Simulator.Mode.CRITICAL_ONLY, 417, 256);
            var evaluated = simulator.evaluate(combatRequest);
            assertTrue(evaluated.complete());
            assertTrue(evaluated.successors() > first.successors());
            assertEquals(evaluated.scoresFor(combatRequest).get(attack.key()).intValue(), -10_000);
            assertTrue(evaluated.scoresFor(combatRequest).get(hold.key()) > -10_000);

            var interrupted = new Simulator.Request(combat, Simulator.Mode.ALL_CHOICES, 417, 1);
            var partialCombat = simulator.evaluate(interrupted);
            assertFalse(partialCombat.complete());
            assertEquals(partialCombat.successors(), 1);

            var counter = new Action(new Action.Key("Counterspell", 0), Action.Kind.PLAY,
                    List.of(), 0, List.of("4"), List.of());
            var removal = new Decision(stack(false), List.of(counter, pass));
            var removalRequest = new Simulator.Request(removal, Simulator.Mode.ALL_CHOICES, 417, 32);
            var protectedLine = simulator.evaluate(removalRequest);
            assertTrue(protectedLine.complete());
            assertTrue(protectedLine.scoresFor(removalRequest).get(counter.key())
                    > protectedLine.scoresFor(removalRequest).get(pass.key()));

            var reply = new Decision(stack(true), List.of(counter, pass));
            var replyRequest = new Simulator.Request(reply, Simulator.Mode.ALL_CHOICES, 417, 32);
            var replyLine = simulator.evaluate(replyRequest);
            assertTrue(replyLine.complete());
            assertEquals(replyLine.scoresFor(replyRequest).get(counter.key()),
                    replyLine.scoresFor(replyRequest).get(pass.key()));
            assertTrue(replyLine.successors() > protectedLine.successors());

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

    private static AuthorizedView combat() {
        var profile = new DeckProfile("worker-combat", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "Worker combat", List.of("TEST"), Map.of(), Map.of(), Map.of(), Map.of());
        var deck = new Registration(profile, Map.of("Grizzly Bears", 4, "Hill Giant", 4, "Forest", 52),
                Map.of("Plains", 15), "b".repeat(64));
        var context = new SeatContext(Seat.FIRST, deck, deck, 1, List.of());
        var bears = new SeenObject(0, Seat.FIRST, Zone.BATTLEFIELD,
                Optional.of(new Face("Grizzly Bears", Access.PUBLIC)), false, false, OptionalInt.empty(),
                Optional.of(new AuthorizedView.Battlefield(Seat.FIRST, false, 0, 2, 2, true)));
        var giant = new SeenObject(1, Seat.SECOND, Zone.BATTLEFIELD,
                Optional.of(new Face("Hill Giant", Access.PUBLIC)), false, false, OptionalInt.empty(),
                Optional.of(new AuthorizedView.Battlefield(Seat.SECOND, false, 0, 3, 3, true)));
        return new AuthorizedView(context, 1, 5, "COMBAT_DECLARE_ATTACKERS", Seat.FIRST,
                new Totals(3, 0, 59), new Totals(20, 0, 59), List.of(bears, giant));
    }

    private static AuthorizedView stack(boolean reply) {
        var profile = new DeckProfile("worker-stack", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "Worker stack", List.of("TEST"), Map.of(), Map.of(), Map.of(), Map.of());
        var own = new Registration(profile, Map.of("Counterspell", 4, "Island", 52, "Grizzly Bears", 4),
                Map.of("Plains", 15), "b".repeat(64));
        var opponent = new Registration(profile, Map.of("Counterspell", 4, "Island", 52, "Swords to Plowshares", 4),
                Map.of("Plains", 15), "c".repeat(64));
        var context = new SeatContext(Seat.FIRST, own, opponent, 1, List.of());
        var objects = new ArrayList<>(List.of(ownCard(0, "Counterspell"),
                permanent(1, Seat.FIRST, "Grizzly Bears", 2, 2, false),
                permanent(2, Seat.FIRST, "Island", 0, 0, false),
                permanent(3, Seat.FIRST, "Island", 0, 0, false),
                new SeenObject(4, Seat.SECOND, Zone.STACK, Optional.of(new Face("Swords to Plowshares", Access.PUBLIC)),
                        false, false, OptionalInt.empty())));
        if (reply) {
            objects.add(permanent(5, Seat.SECOND, "Island", 0, 0, false));
            objects.add(permanent(6, Seat.SECOND, "Island", 0, 0, false));
            objects.add(new SeenObject(7, Seat.SECOND, Zone.HAND, Optional.of(new Face("Counterspell", Access.REVEALED)),
                    false, false, OptionalInt.empty()));
        }
        return new AuthorizedView(context, 1, 5, "MAIN1", Seat.SECOND, new Totals(20, 1, 56),
                new Totals(20, reply ? 1 : 0, reply ? 56 : 59), objects,
                List.of(new StackLine(4, false, false, List.of(1), List.of(), List.of(), 0)));
    }

    private static SeenObject permanent(int rank, Seat seat, String name, int power, int toughness, boolean tapped) {
        return new SeenObject(rank, seat, Zone.BATTLEFIELD, Optional.of(new Face(name, Access.PUBLIC)),
                tapped, false, OptionalInt.empty(),
                Optional.of(new AuthorizedView.Battlefield(seat, false, 0, power, toughness, true)));
    }

    private static SeenObject ownCard(int rank, String name) {
        return new SeenObject(rank, Seat.FIRST, Zone.HAND, Optional.of(new Face(name, Access.OWN)),
                false, false, OptionalInt.empty());
    }
}
