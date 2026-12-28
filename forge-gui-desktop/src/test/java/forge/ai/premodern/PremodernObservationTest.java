package forge.ai.premodern;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.testng.annotations.Test;

import forge.ai.AITest;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.observation.OpeningObservation;
import forge.ai.premodern.observation.PremodernHiddenObservation;
import forge.game.Game;
import forge.game.card.CardView;
import forge.game.event.EventValueChangeType;
import forge.game.event.GameEventZone;
import forge.game.phase.PhaseType;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;
import forge.util.collect.FCollectionView;

import static org.testng.Assert.*;

public class PremodernObservationTest extends AITest {
    private static final String DIGEST = "a".repeat(64);

    private static SeatContext context(Seat seat) {
        var profile = new DeckProfile("fixture", 1, DeckProfile.Status.PILOT_CANDIDATE, DIGEST,
                "Observation fixture", List.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var initial = new Registration(profile, Map.of("Plains", 30, "Forest", 30), Map.of("Mountain", 15), DIGEST);
        return new SeatContext(seat, initial, initial, 1, List.of());
    }

    private static OpeningObservation observer(Game game, Seat seat) {
        int self = seat == Seat.FIRST ? 0 : 1;
        return new OpeningObservation(context(seat), game.getPlayers().get(self).getView(),
                game.getPlayers().get(1 - self).getView());
    }

    private record Opening(Decision decision, Action.Key choice, String trace) {}

    private Opening deal(boolean swapHidden, int knownPlains) {
        var game = initAndCreateGame();
        var collector = observer(game, Seat.SECOND);
        game.subscribeToEvents(collector);
        for (var player : game.getPlayers()) {
            int plains = player == game.getPlayers().get(1) ? knownPlains : swapHidden ? 2 : 5;
            for (int i = 0; i < 7; i++) {
                addCardToZone(i < plains ? "Plains" : "Forest", player, ZoneType.Hand);
            }
            for (int i = 0; i < 53; i++) {
                int position = swapHidden ? 52 - i : i;
                addCardToZone(position < 30 - plains ? "Plains" : "Forest", player, ZoneType.Library);
            }
        }
        var view = collector.beforeMulligan(Seat.FIRST, 0);
        assertEquals(view.objects().size(), 7);
        assertEquals(view.opponent().handSize(), 7);
        assertEquals(view.own().librarySize(), 53);
        assertEquals(view.opponent().librarySize(), 53);
        assertThrows(IllegalStateException.class, () -> collector.beforeMulligan(Seat.FIRST, 1));

        // A deliberately simple witness policy, independent of future pilot strategy.
        var keep = new Action(new Action.Key("keep", 0), Action.Kind.MULLIGAN, List.of(), 0, List.of(), List.of());
        var redraw = new Action(new Action.Key("redraw", 0), Action.Kind.MULLIGAN, List.of(), 0, List.of(), List.of());
        Decision.Candidates options = input -> List.of(keep, redraw);
        var decision = new Decision(view, options.enumerate(view));
        Decision.Policy witness = input -> Optional.of(input.select(input.view().objects().stream()
                .filter(o -> o.face().orElseThrow().name().equals("Plains")).count() >= 3 ? keep : redraw));
        var choice = decision.resolve(witness.choose(decision).orElseThrow()).key();
        return new Opening(decision, choice, view.context().seat() + "/MULLIGAN/" + choice.value());
    }

    @Test
    public void g09HiddenChangesAreInvisibleButOwnCardsMatter() {
        var first = deal(false, 3);
        assertEquals(first.choice().value(), "keep");
        assertEquals(first.trace(), "SECOND/MULLIGAN/keep");
        assertEquals(deal(true, 3), first);
        var changed = deal(true, 2);
        assertNotEquals(changed.decision().view(), first.decision().view());
        assertEquals(changed.choice().value(), "redraw");
    }

    private SeenObject morph(String name) {
        var game = initAndCreateGame();
        var first = observer(game, Seat.FIRST);
        var second = observer(game, Seat.SECOND);
        var other = addCard(name, game.getPlayers().get(0));
        var angel = addCard("Exalted Angel", game.getPlayers().get(1));
        assertTrue(other.turnFaceDown());
        assertTrue(angel.turnFaceDown());
        var unknown = second.permanent(0, other.getView());
        assertTrue(unknown.faceDown());
        assertTrue(unknown.face().isEmpty());
        assertEquals(first.permanent(0, other.getView()).face().orElseThrow().name(), name);
        assertTrue(first.permanent(1, angel.getView()).face().isEmpty());
        assertEquals(second.permanent(1, angel.getView()).face().orElseThrow().name(), "Exalted Angel");
        other.forceTurnFaceUp();
        assertEquals(second.permanent(0, other.getView()).face().orElseThrow().name(), name);
        return unknown;
    }

    @Test
    public void c06OnlyTheEntitledSeatCanIdentifyAMorph() {
        assertEquals(morph("Bane of the Living"), morph("Nantuko Vigilante"));
    }

    @Test
    public void p04LiveProjectionNeverEnumeratesAnUnobservedHandOrLibrary() {
        var game = initAndCreateGame();
        var self = guardedPlayerView(game, 123, false);
        var opponent = guardedPlayerView(game, 124, true);
        var collector = new PremodernHiddenObservation(context(Seat.FIRST), self, opponent);
        var view = collector.snapshot(1, PhaseType.MAIN1, self, List.of());
        assertEquals(view.own().librarySize(), 53);
        assertEquals(view.opponent().librarySize(), 53);
        assertEquals(view.opponent().handSize(), 7);
        assertTrue(view.objects().isEmpty());
    }

    private static PlayerView guardedPlayerView(Game game, int id, boolean opponent) {
        return new PlayerView(id, game.getTracker()) {
            private static final long serialVersionUID = 1L;

            @Override
            public FCollectionView<CardView> getCards(ZoneType zone) {
                if (zone == ZoneType.Library || (opponent && zone == ZoneType.Hand)) {
                    throw new AssertionError("Attempt to enumerate hidden zone " + zone);
                }
                return super.getCards(zone);
            }

            @Override
            public FCollectionView<CardView> getLibrary() {
                throw new AssertionError("Attempt to read the live library");
            }

            @Override
            public int getZoneSize(ZoneType zone) {
                return zone == ZoneType.Library ? 53 : zone == ZoneType.Hand && opponent ? 7 : 0;
            }
        };
    }

    @Test
    public void forbiddenFacesAndForeignDrawsAreNeverInspected() {
        var game = initAndCreateGame();
        var owner = game.getPlayers().get(0).getView();
        var self = game.getPlayers().get(1).getView();
        var collector = observer(game, Seat.SECOND);
        var sentinel = new CardView(99, game.getTracker()) {
            @Override public ZoneType getZone() { return ZoneType.Battlefield; }
            @Override public PlayerView getController() { return owner; }
            @Override public boolean isFaceDown() { return true; }
            @Override public CardStateView getAlternateState() { throw new AssertionError("Forbidden face"); }
            @Override public CardStateView getCurrentState() { throw new AssertionError("Forbidden state"); }
        };
        assertThrows(AssertionError.class, sentinel::getAlternateState);
        assertTrue(collector.permanent(0, sentinel).face().isEmpty());
        var hidden = new CardView(100, game.getTracker()) {
            @Override public ZoneType getZone() { throw new AssertionError("Forbidden zone payload"); }
        };
        assertThrows(AssertionError.class, hidden::getZone);
        collector.onZoneChange(new GameEventZone(ZoneType.Hand, owner, EventValueChangeType.Added, hidden, null));
        collector.onZoneChange(new GameEventZone(ZoneType.Library, self, EventValueChangeType.Added, hidden, null));
        collector.onZoneChange(new GameEventZone(ZoneType.Library, owner, EventValueChangeType.Added, hidden, null));
        assertThrows(IllegalStateException.class, () -> collector.beforeMulligan(Seat.FIRST, 0));
    }
}
