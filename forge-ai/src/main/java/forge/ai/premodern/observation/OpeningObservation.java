package forge.ai.premodern.observation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import com.google.common.eventbus.Subscribe;

import forge.ai.premodern.AuthorizedView;
import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext;
import forge.ai.premodern.SeatContext.Seat;
import forge.game.card.CardView;
import forge.game.event.EventValueChangeType;
import forge.game.event.GameEventZone;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;

/**
 * Forge-side adapter for one initial deal. Subscribe before drawing. The first
 * mulligan snapshot permanently closes the event collector. Only snapshots can enter a policy.
 */
public final class OpeningObservation {
    private final SeatContext context;
    private final PlayerView viewer;
    private final PlayerView opponent;
    private final List<String> received = new ArrayList<>();
    private boolean closed;

    public OpeningObservation(SeatContext context, PlayerView viewer, PlayerView opponent) {
        this.context = Objects.requireNonNull(context);
        this.viewer = Objects.requireNonNull(viewer);
        this.opponent = Objects.requireNonNull(opponent);
        if (viewer.equals(opponent)) {
            throw new IllegalArgumentException("Expected two distinct seats");
        }
    }

    @Subscribe
    public void onZoneChange(GameEventZone event) {
        // Test the event envelope first. Even requesting the other payload is forbidden.
        if (closed || event.zoneType() != ZoneType.Hand || event.player() != viewer) {
            return;
        }
        if (event.mode() != EventValueChangeType.Added || received.size() >= 7) {
            close();
            return;
        }
        CardView card = event.card();
        if (card == null || card.getZone() != ZoneType.Hand || card.getController() != viewer
                || !card.canBeShownTo(viewer) || card.isFaceDown()) {
            close();
            return;
        }
        received.add(card.getCurrentState().getName());
    }

    public AuthorizedView beforeDeal(Seat first, long window) {
        Totals self = totals(viewer);
        Totals other = totals(opponent);
        if (closed || !received.isEmpty() || self.handSize() != 0 || other.handSize() != 0) {
            throw new IllegalStateException("Opening deal has already started");
        }
        return new AuthorizedView(context, window, 0, "BEFORE_DEAL", first, self, other, List.of());
    }

    public AuthorizedView beforeMulligan(Seat first, long window) {
        Totals own = totals(viewer);
        if (closed || received.size() != 7 || received.size() != own.handSize()) {
            throw new IllegalStateException("Incomplete opening observation");
        }
        var objects = new ArrayList<SeenObject>();
        for (String name : received.stream().sorted().toList()) {
            objects.add(new SeenObject(objects.size(), context.seat(), Zone.HAND,
                    Optional.of(new Face(name, Access.OWN)), false, false, OptionalInt.empty()));
        }
        close();
        return new AuthorizedView(context, window, 0, "MULLIGAN", first, own, totals(opponent), objects);
    }

    private void close() {
        closed = true;
        received.clear();
    }

    private static Totals totals(PlayerView player) {
        return new Totals(player.getLife(), player.getZoneSize(ZoneType.Hand), player.getZoneSize(ZoneType.Library));
    }

    /** Project a public permanent already observed on the battlefield. Never resolve a view via Game. */
    public SeenObject permanent(int rank, CardView card) {
        if (card.getZone() != ZoneType.Battlefield || !card.canBeShownTo(viewer)) {
            throw new IllegalArgumentException("Expected a visible permanent");
        }
        boolean self = card.getController() == viewer;
        if (!self && card.getController() != opponent) {
            throw new IllegalArgumentException("Foreign controller");
        }
        boolean down = card.isFaceDown();
        Optional<Face> face = Optional.empty();
        if (!down) {
            face = Optional.of(new Face(card.getCurrentState().getName(), Access.PUBLIC));
        } else if (card.canFaceDownBeShownTo(viewer)) {
            face = Optional.of(new Face(card.getAlternateState().getName(), self ? Access.OWN : Access.EFFECT));
        }
        Seat other = context.seat() == Seat.FIRST ? Seat.SECOND : Seat.FIRST;
        return new SeenObject(rank, self ? context.seat() : other, Zone.BATTLEFIELD,
                face, card.isTapped(), down, OptionalInt.empty());
    }
}
