package forge.ai.premodern;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import org.testng.annotations.Test;

import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.observation.LibraryRevelations;
import forge.ai.premodern.observation.LibraryRevelations.Lifetime;

import static org.testng.Assert.*;

public class PremodernLibraryRevelationsTest {
    @Test
    public void onlyCurrentRecipientMayReadTheFace() {
        var memory = new LibraryRevelations(Seat.SECOND);
        memory.openWindow(3);
        memory.reveal(3, Seat.FIRST, Seat.SECOND, 101, OptionalInt.of(0), Lifetime.TRACKED,
                PremodernLibraryRevelationsTest::forbidden);
        memory.reveal(2, Seat.SECOND, Seat.SECOND, 102, OptionalInt.of(0), Lifetime.TRACKED,
                PremodernLibraryRevelationsTest::forbidden);
        assertTrue(memory.snapshot(0).isEmpty());

        memory.reveal(3, Seat.SECOND, Seat.SECOND, 103, OptionalInt.of(0), Lifetime.TRACKED, () -> "Island");
        assertEquals(memory.snapshot(0).get(0).libraryIndex(), OptionalInt.of(0));
        assertEquals(memory.snapshot(0).get(0).face().orElseThrow().name(), "Island");
    }

    @Test
    public void duplicateFacesHaveObservableRanksIndependentOfPrivateHandlesAndNotificationOrder() {
        var a = twoCopies(10, 20, false);
        var b = twoCopies(200, 100, true);
        assertEquals(view(a.snapshot(4)), view(b.snapshot(4)));
        var old = a.snapshot(4);
        assertEquals(old.stream().map(SeenObject::rank).toList(), List.of(4, 5));
        assertEquals(old.stream().map(SeenObject::libraryIndex).toList(),
                List.of(OptionalInt.empty(), OptionalInt.of(0)));
        assertEquals(old.stream().map(o -> o.face().orElseThrow().name()).toList(), List.of("Island", "Island"));
        a.reveal(5, Seat.SECOND, Seat.FIRST, 10, OptionalInt.of(0), Lifetime.TRACKED, () -> "Island");
        assertEquals(a.snapshot(4), old, "Repeated notification for one copy must not create a third copy");

        a.reveal(5, Seat.SECOND, Seat.SECOND, 10, OptionalInt.of(0), Lifetime.TRACKED, () -> "Plains");
        a.invalidateLibrary(Seat.FIRST);
        assertEquals(a.snapshot(4).size(), 1);
        assertEquals(a.snapshot(4).get(0).controller(), Seat.SECOND);
        assertEquals(old.size(), 2, "A previously emitted snapshot is immutable");
        assertEquals(old.get(1).libraryIndex(), OptionalInt.of(0));
        assertThrows(UnsupportedOperationException.class, () -> old.clear());
    }

    @Test
    public void effectPermissionExpiresAtItsEndOrAtTheNextWindow() {
        var memory = twoCopies(1, 2, false);
        var tracked = memory.snapshot(0);
        memory.reveal(5, Seat.SECOND, Seat.SECOND, 3, OptionalInt.of(0), Lifetime.EFFECT, () -> "Plains");
        assertEquals(memory.snapshot(0).get(2).face().orElseThrow().access(), Access.EFFECT);
        memory.endEffect();
        assertEquals(memory.snapshot(0), tracked);

        memory.reveal(5, Seat.SECOND, Seat.SECOND, 4, OptionalInt.of(0), Lifetime.EFFECT, () -> "Forest");
        memory.openWindow(6);
        assertEquals(memory.snapshot(0), tracked);
        memory.reveal(5, Seat.SECOND, Seat.SECOND, 4, OptionalInt.of(0), Lifetime.EFFECT,
                PremodernLibraryRevelationsTest::forbidden);
        assertThrows(IllegalArgumentException.class, () -> memory.openWindow(6));
    }

    @Test
    public void temporaryPositionDoesNotErasePersistentKnowledgeOfTheSameCopy() {
        var memory = new LibraryRevelations(Seat.FIRST);
        memory.openWindow(1);
        memory.reveal(1, Seat.FIRST, Seat.SECOND, 80, OptionalInt.empty(), Lifetime.TRACKED, () -> "Island");
        var tracked = memory.snapshot(0);
        memory.reveal(1, Seat.FIRST, Seat.SECOND, 80, OptionalInt.of(0), Lifetime.EFFECT, () -> "Island");
        var withPosition = memory.snapshot(0);
        assertEquals(withPosition.size(), 1);
        assertEquals(withPosition.get(0).libraryIndex(), OptionalInt.of(0));
        memory.endEffect();
        assertEquals(memory.snapshot(0), tracked);
        assertTrue(tracked.get(0).libraryIndex().isEmpty());
        assertEquals(tracked.get(0).face().orElseThrow().access(), Access.REVEALED);
    }

    private static LibraryRevelations twoCopies(long top, long unordered, boolean reverse) {
        var memory = new LibraryRevelations(Seat.SECOND);
        memory.openWindow(5);
        Runnable showTop = () -> memory.reveal(5, Seat.SECOND, Seat.FIRST, top,
                OptionalInt.of(0), Lifetime.TRACKED, () -> "Island");
        Runnable showUnordered = () -> memory.reveal(5, Seat.SECOND, Seat.FIRST, unordered,
                OptionalInt.empty(), Lifetime.TRACKED, () -> "Island");
        if (reverse) {
            showUnordered.run();
            showTop.run();
        } else {
            showTop.run();
            showUnordered.run();
        }
        return memory;
    }

    private static AuthorizedView view(List<SeenObject> observations) {
        String digest = "a".repeat(64);
        var profile = new DeckProfile("fixture", 1, DeckProfile.Status.PILOT_CANDIDATE, digest,
                "Library observation fixture", List.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var deck = new Registration(profile, Map.of("Island", 60), Map.of("Plains", 15), digest);
        return new AuthorizedView(new SeatContext(Seat.SECOND, deck, deck, 1, List.of()),
                5, 1, "MAIN1", Seat.FIRST, new Totals(20, 7, 53), new Totals(20, 7, 53), observations);
    }

    private static String forbidden() {
        throw new AssertionError("Face reader invoked without a current grant");
    }
}
