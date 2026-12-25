package forge.ai.premodern;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import org.testng.annotations.Test;

import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext.Seat;

import static org.testng.Assert.*;

/** Value boundary only. Live-game authorization and simulation need their own integration tests. */
public class PremodernContractsTest {
    private static final String REFERENCE = "a".repeat(64);
    private static final String EFFECTIVE = "b".repeat(64);
    private static final Decision.Policy ABSTAIN = ignored -> Optional.empty();

    private static DeckProfile profile(String id, Map<String, List<String>> signals) {
        return new DeckProfile(id, 2, DeckProfile.Status.PILOT_CANDIDATE, REFERENCE,
                "Example guide", List.of("TAX"), Map.of("goblins", "SURVIVE"), signals, Map.of(), Map.of());
    }

    private static Registration registration(String id) {
        return new Registration(profile(id, Map.of()), Map.of("Plains", 60), Map.of("Island", 15), EFFECTIVE);
    }

    private static SeatContext mirror(Seat seat, int game) {
        var deck = registration("mirror");
        return new SeatContext(seat, deck, deck, game, List.of());
    }

    private static AuthorizedView view(SeatContext context, long window, List<SeenObject> objects) {
        return new AuthorizedView(context, window, 1, "MAIN1", Seat.FIRST,
                new Totals(20, 7, 53), new Totals(20, 7, 53), objects);
    }

    private static Action action(String key, int rank, Action.Kind kind) {
        return new Action(new Action.Key(key, rank), kind, List.of(), 0, List.of(), List.of());
    }

    private static Decision decision(Action... actions) {
        return new Decision(view(mirror(Seat.FIRST, 1), 10, List.of()), List.of(actions));
    }

    @Test
    public void publicRegistrationIsDeeplyFrozen() {
        var cards = new ArrayList<>(List.of("Goblin Warchief"));
        var signals = new HashMap<>(Map.of("HASTE", cards));
        var main = new HashMap<>(Map.of("Mountain", 60));
        var deck = new Registration(profile("goblins", Map.copyOf(signals)), main, Map.of("Forest", 15), EFFECTIVE);
        cards.clear();
        signals.clear();
        main.clear();
        assertEquals(deck.main(), Map.of("Mountain", 60));
        assertEquals(deck.profile().mainSignals().get("HASTE"), List.of("Goblin Warchief"));
        assertThrows(UnsupportedOperationException.class, () -> deck.profile().mainSignals().get("HASTE").clear());
        assertThrows(UnsupportedOperationException.class, () -> deck.sideboard().clear());
        assertEquals(deck.profile().referenceSha256(), REFERENCE);
        assertEquals(deck.sha256(), EFFECTIVE);
    }

    @Test
    public void rejectMalformedSubmission() {
        var profile = profile("test", Map.of());
        assertThrows(IllegalArgumentException.class,
                () -> new Registration(profile, Map.of("Plains", 59), Map.of("Island", 15), EFFECTIVE));
        assertThrows(IllegalArgumentException.class,
                () -> new Registration(profile, Map.of("Plains", 60), Map.of("Island", 15), "broken"));
    }

    @Test
    public void sideboardDeltaIsBalancedAndImmutable() {
        var in = new HashMap<>(Map.of("Wrath of God", 1));
        var plan = new SideboardPlan(in, Map.of("Armageddon", 1));
        in.clear();
        assertEquals(plan.in().get("Wrath of God").intValue(), 1);
        assertThrows(IllegalArgumentException.class, () -> new SideboardPlan(plan.in(), plan.in()));
        assertThrows(IllegalArgumentException.class, () -> new SideboardPlan(plan.in(), Map.of("Armageddon", 2)));
        assertThrows(IllegalArgumentException.class, () -> new SideboardPlan(Map.of("A", 0), Map.of("B", 0)));
    }

    @Test
    public void matchupComesFromDeclarationsBeforeAnyObservation() {
        for (Seat seat : Seat.values()) {
            var context = new SeatContext(seat, registration("mono-white-control"), registration("goblins"), 1, List.of());
            assertEquals(context.initialRole(), Optional.of("SURVIVE"));
            assertTrue(context.history().isEmpty());
        }
        assertTrue(mirror(Seat.SECOND, 1).initialRole().isEmpty());
    }

    @Test
    public void carryOnlyEarlierPublicPlays() {
        var deck = registration("mirror");
        var plays = new ArrayList<>(List.of(new SeatContext.PublicPlay(1, 4, Seat.SECOND, "Wrath of God")));
        assertThrows(IllegalArgumentException.class, () -> new SeatContext(Seat.FIRST, deck, deck, 1, plays));
        var next = new SeatContext(Seat.FIRST, deck, deck, 2, plays);
        plays.clear();
        assertEquals(next.history().size(), 1);
        assertTrue(mirror(Seat.FIRST, 1).history().isEmpty());
    }

    @Test
    public void visibleObjectDoesNotRequireAKnownFace() {
        var other = new SeenObject(0, Seat.SECOND, Zone.BATTLEFIELD, Optional.empty(), false, true, OptionalInt.empty());
        var own = new SeenObject(1, Seat.FIRST, Zone.BATTLEFIELD,
                Optional.of(new Face("Exalted Angel", Access.OWN)), false, true, OptionalInt.empty());
        var objects = new ArrayList<>(List.of(other, own));
        var snapshot = view(mirror(Seat.FIRST, 1), 2, objects);
        objects.clear();
        assertTrue(snapshot.objects().get(0).face().isEmpty());
        assertEquals(snapshot.objects().get(1).face().orElseThrow().name(), "Exalted Angel");
        assertFalse(snapshot.toString().contains("Exalted Angel"));
        assertThrows(IllegalArgumentException.class, () -> view(mirror(Seat.SECOND, 1), 2, List.of(own)));
    }

    @Test
    public void ownershipNeverGrantsLibraryAccess() {
        var context = mirror(Seat.FIRST, 1);
        var own = Optional.of(new Face("Mountain", Access.OWN));
        assertThrows(IllegalArgumentException.class,
                () -> view(context, 1, List.of(new SeenObject(0, Seat.FIRST, Zone.LIBRARY, own, false, false, OptionalInt.empty()))));
        assertThrows(IllegalArgumentException.class,
                () -> view(context, 1, List.of(new SeenObject(0, Seat.SECOND, Zone.HAND, own, false, false, OptionalInt.empty()))));
        assertThrows(IllegalArgumentException.class, () -> new SeenObject(0, Seat.SECOND, Zone.HAND, Optional.empty(), false, false, OptionalInt.empty()));
    }

    @Test
    public void knownCopiesHaveDistinctObservableRanks() {
        var face = Optional.of(new Face("Counterspell", Access.REVEALED));
        var first = new SeenObject(0, Seat.SECOND, Zone.HAND, face, false, false, OptionalInt.empty());
        var second = new SeenObject(1, Seat.SECOND, Zone.HAND, face, false, false, OptionalInt.empty());
        var context = mirror(Seat.FIRST, 1);
        assertEquals(view(context, 3, List.of(first, second)).objects().size(), 2);
        assertThrows(IllegalArgumentException.class, () -> view(context, 3, List.of(first, first)));
    }

    @Test
    public void preservePublicOrientationEvenWhenTheFaceIsKnown() {
        var context = mirror(Seat.FIRST, 1);
        var face = Optional.of(new Face("Island", Access.PUBLIC));
        var tapped = new SeenObject(0, Seat.SECOND, Zone.BATTLEFIELD, face, true, false, OptionalInt.empty());
        var untapped = new SeenObject(0, Seat.SECOND, Zone.BATTLEFIELD, face, false, false, OptionalInt.empty());
        assertNotEquals(view(context, 1, List.of(tapped)), view(context, 1, List.of(untapped)));
    }

    @Test
    public void aKnownIdentityDoesNotImplyAPosition() {
        var context = mirror(Seat.FIRST, 1);
        var face = Optional.of(new Face("Island", Access.REVEALED));
        var top = new SeenObject(0, Seat.SECOND, Zone.LIBRARY, face, false, false, OptionalInt.of(0));
        var other = new SeenObject(1, Seat.SECOND, Zone.LIBRARY, face, false, false, OptionalInt.empty());
        assertTrue(view(context, 1, List.of(top, other)).objects().get(1).libraryIndex().isEmpty());
        var duplicate = new SeenObject(1, Seat.SECOND, Zone.LIBRARY, face, false, false, OptionalInt.of(0));
        assertThrows(IllegalArgumentException.class, () -> view(context, 1, List.of(top, duplicate)));
        var invalid = new SeenObject(2, Seat.SECOND, Zone.LIBRARY, face, false, false, OptionalInt.of(53));
        assertThrows(IllegalArgumentException.class, () -> view(context, 1, List.of(invalid)));
    }

    @Test
    public void modesTargetsAndFinancingAreDetached() {
        var inputs = new ArrayList<>(List.of("observable"));
        var spell = new Action(new Action.Key("spell", 0), Action.Kind.PLAY, inputs, 3, inputs, inputs);
        inputs.clear();
        assertEquals(spell.x(), 3);
        assertEquals(spell.modes(), List.of("observable"));
        assertEquals(spell.targets(), spell.modes());
        assertEquals(spell.payments(), spell.modes());
        assertThrows(UnsupportedOperationException.class, () -> spell.targets().clear());
        assertThrows(IllegalArgumentException.class, () -> decision(spell, spell));
        assertThrows(IllegalArgumentException.class, () -> decision());
    }

    @Test
    public void passIsAnOfferedActionAndAbstentionDefers() {
        var play = action("a", 0, Action.Kind.PLAY);
        var pass = action("pass", 0, Action.Kind.PASS);
        var choice = decision(play, pass);
        Decision.Policy passPolicy = d -> Optional.of(d.select(pass));
        Decision.Policy playPolicy = d -> Optional.of(d.select(play));
        assertEquals(choice.resolve(choice.fallback(ABSTAIN, passPolicy, playPolicy)), pass);
        assertEquals(choice.resolve(choice.fallback(playPolicy, passPolicy, ABSTAIN)), play);
        assertThrows(IllegalArgumentException.class, () -> decision(play).select(pass));
        Decision.Policy forbidden = d -> { throw new AssertionError("Forced choice must not call a policy"); };
        assertEquals(decision(play).fallback(forbidden, forbidden, forbidden).key(), play.key());
    }

    @Test
    public void fallbackIsIndependentOfEnumerationOrder() {
        var a = action("land", 0, Action.Kind.PLAY);
        var b = action("land", 1, Action.Kind.PLAY);
        assertEquals(decision(b, a), decision(a, b));
        assertEquals(decision(b, a).fallback(ABSTAIN, ABSTAIN, ABSTAIN).key(), a.key());
    }

    @Test
    public void rejectStaleForeignAndUnknownChoicesEvenInAMirror() {
        var play = action("land", 0, Action.Kind.PLAY);
        var selected = decision(play).select(play);
        for (var current : List.of(view(mirror(Seat.FIRST, 1), 11, List.of()),
                view(mirror(Seat.SECOND, 1), 10, List.of()), view(mirror(Seat.FIRST, 2), 10, List.of()))) {
            assertThrows(IllegalArgumentException.class, () -> new Decision(current, List.of(play)).resolve(selected));
        }
        assertThrows(IllegalArgumentException.class, () -> decision(action("other", 0, Action.Kind.PLAY)).resolve(selected));
    }

    @Test
    public void identicalMirrorMatchesCannotExchangeSelections() {
        var pass = action("pass", 0, Action.Kind.PASS);
        var play = action("land", 0, Action.Kind.PLAY);
        var first = decision(pass, play);
        var second = decision(pass, play);
        assertEquals(first, second); // The replay inputs must stay identical.
        var selected = first.select(pass);
        assertEquals(first.resolve(selected), pass);
        assertThrows(IllegalArgumentException.class, () -> second.resolve(selected));
        assertThrows(IllegalArgumentException.class,
                () -> second.fallback(ignored -> Optional.of(selected), ABSTAIN, ABSTAIN));
    }

    @Test
    public void diagnosticsDoNotPrintPrivateFacesPlansOrActions() {
        String privateName = "Exalted Angel";
        var face = new Face(privateName, Access.OWN);
        var plan = new SideboardPlan(Map.of(privateName, 1), Map.of("Plains", 1));
        var spell = new Action(new Action.Key(privateName, 0), Action.Kind.PLAY, List.of(privateName),
                0, List.of(privateName), List.of(privateName));
        var request = new Simulator.Request(decision(spell), Simulator.Mode.ALL_CHOICES, 1, 1);
        for (Object value : List.of(face, plan, spell, spell.key(), decision(spell), request,
                request.result(Map.of(spell.key(), 1), 1, true))) {
            assertFalse(value.toString().contains(privateName), value.getClass().getName());
        }
    }

    @Test
    public void rejectScoresFromOtherOrRepeatedRequests() {
        var play = action("land", 0, Action.Kind.PLAY);
        var request = new Simulator.Request(decision(play), Simulator.Mode.ALL_CHOICES, 10, 2);
        var scores = Map.of(play.key(), 5);
        var result = request.result(scores, 1, true);
        assertEquals(result.scoresFor(request), scores);
        for (long seed : List.of(10L, 23L)) {
            var other = new Simulator.Request(decision(play), Simulator.Mode.ALL_CHOICES, seed, 2);
            assertThrows(IllegalArgumentException.class, () -> result.scoresFor(other));
        }
    }

    @Test
    public void checkSimulationBudgetAndCoverageAgainstTheBatch() {
        var a = action("attack", 0, Action.Kind.ATTACK);
        var b = action("attack", 1, Action.Kind.ATTACK);
        var request = new Simulator.Request(decision(a, b), Simulator.Mode.ALL_CHOICES, 42L, 32);
        var scores = Map.of(a.key(), 5);
        var partial = request.result(scores, 32, false);
        assertEquals(partial.scoresFor(request), scores);
        assertFalse(partial.complete());
        assertEquals(partial.successors(), 32);
        assertThrows(IllegalArgumentException.class, () -> request.result(scores, 33, false));
        assertThrows(IllegalArgumentException.class, () -> request.result(scores, 2, true));
        var foreign = Map.of(new Action.Key("unknown", 0), 5);
        assertThrows(IllegalArgumentException.class, () -> request.result(foreign, 1, false));
    }
}
