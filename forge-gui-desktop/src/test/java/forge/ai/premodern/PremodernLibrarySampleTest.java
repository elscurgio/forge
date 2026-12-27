package forge.ai.premodern;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SplittableRandom;
import java.util.stream.Stream;

import org.testng.annotations.Test;

import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext.Seat;

import static org.testng.Assert.*;

public class PremodernLibrarySampleTest {
    @Test
    public void drawsWithoutReplacementAndDoesNotChangeTheView() {
        var view = view(1, 2, 8, List.of());
        var outside = Map.of("Island", 50);
        var first = LibrarySample.draw(view, Seat.SECOND, outside, 19);
        assertEquals(LibrarySample.draw(view, Seat.SECOND, outside, 19), first);
        assertEquals(first.hand().size(), 2);
        assertEquals(first.library().size(), 8);
        assertEquals(countPlains(first), 2L);
        var seeds = new SplittableRandom(417);
        int hits = 0;
        for (int i = 0; i < 2000; i++) {
            var sample = LibrarySample.draw(view, Seat.SECOND, outside, seeds.nextLong());
            if (sample.hand().contains("Plains")) {
                hits++;
            }
        }
        double expected = 1.0 - (8.0 / 10) * (7.0 / 9); // 17/45
        assertTrue(Math.abs(hits / 2000.0 - expected) < 0.04, "Observed hits: " + hits);
        assertTrue(view.objects().isEmpty());
    }

    @Test
    public void pinsKnownTopAndCountsEachObservedCopyOnce() {
        var top = seen(0, Zone.LIBRARY, "Plains", OptionalInt.of(0));
        var inHand = seen(1, Zone.HAND, "Plains", OptionalInt.empty());
        var unordered = seen(2, Zone.LIBRARY, "Island", OptionalInt.empty());
        var outside = Map.of("Island", 50);
        var sample = LibrarySample.draw(view(1, 2, 8, List.of(top, inHand, unordered)), Seat.SECOND, outside, 7);
        assertEquals(sample.library().get(0), "Plains");
        assertTrue(sample.hand().contains("Plains"));
        assertEquals(countPlains(sample), 2L);
        assertEquals(LibrarySample.draw(view(1, 2, 8, List.of(unordered, inHand, top)), Seat.SECOND, outside, 7),
                sample);
    }

    @Test
    public void reserveCannotAppearBeforeSideboarding() {
        var sideboardCard = seen(0, Zone.LIBRARY, "Mountain", OptionalInt.of(0));
        assertThrows(IllegalArgumentException.class, () ->
                LibrarySample.draw(view(1, 2, 8, List.of(sideboardCard)), Seat.SECOND, Map.of(), 7));
        assertEquals(LibrarySample.draw(view(2, 2, 8, List.of(sideboardCard)), Seat.SECOND, Map.of(), 7)
                .library().get(0), "Mountain");
    }

    private static long countPlains(LibrarySample sample) {
        return Stream.concat(sample.hand().stream(), sample.library().stream()).filter("Plains"::equals).count();
    }

    private static SeenObject seen(int rank, Zone zone, String name, OptionalInt index) {
        return new SeenObject(rank, Seat.SECOND, zone, Optional.of(new Face(name, Access.REVEALED)),
                false, false, index);
    }

    private static AuthorizedView view(int game, int hand, int library, List<SeenObject> objects) {
        String digest = "a".repeat(64);
        var profile = new DeckProfile("fixture", 1, DeckProfile.Status.PILOT_CANDIDATE, digest,
                "Sampling fixture", List.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var registration = new Registration(profile, Map.of("Island", 58, "Plains", 2),
                Map.of("Mountain", 15), digest);
        var context = new SeatContext(Seat.FIRST, registration, registration, game, List.of());
        return new AuthorizedView(context, 1, 1, "MAIN1", Seat.FIRST,
                new Totals(20, 0, 60), new Totals(20, hand, library), objects);
    }
}
