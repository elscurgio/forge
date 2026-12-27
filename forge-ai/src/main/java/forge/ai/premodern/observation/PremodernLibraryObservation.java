package forge.ai.premodern.observation;

import java.util.ArrayList;
import java.util.Objects;
import java.util.OptionalInt;

import com.google.common.eventbus.Subscribe;

import forge.ai.premodern.AuthorizedView;
import forge.ai.premodern.SeatContext;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.observation.LibraryRevelations.Lifetime;
import forge.game.card.CardView;
import forge.game.event.GameEventPlayerPriority;
import forge.game.event.GameEventShuffle;
import forge.game.event.GameEventSnapshotRestored;
import forge.game.event.GameEventSpellResolved;
import forge.game.event.GameEventTurnPhase;
import forge.game.event.GameEventZone;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;

/** Owns the Forge notification boundary for one prepared Premodern AI seat. */
public final class PremodernLibraryObservation {
    private final SeatContext context;
    private final PlayerView self;
    private final PlayerView opponent;
    private final LibraryRevelations memory;
    private long window;
    private boolean closed;
    private boolean restoring;

    public PremodernLibraryObservation(SeatContext context, PlayerView self, PlayerView opponent) {
        this.context = Objects.requireNonNull(context);
        this.self = Objects.requireNonNull(self);
        this.opponent = Objects.requireNonNull(opponent);
        if (self == opponent) {
            throw new IllegalArgumentException("Expected distinct seats");
        }
        memory = new LibraryRevelations(context.seat());
        memory.openWindow(window);
    }

    public long window() {
        return window;
    }

    /** Only a callback that supplies an ordered top slice can assert a position. */
    public void reveal(ZoneType zone, PlayerView owner, Iterable<CardView> cards,
                       Lifetime lifetime, boolean orderedTop) {
        Seat library = seatOf(owner);
        if (closed || restoring || zone != ZoneType.Library || library == null) {
            return;
        }
        int index = 0;
        for (CardView card : cards) {
            if (card.getZone() == ZoneType.Library && card.getOwner() == owner && !card.isFaceDown()) {
                memory.reveal(window, context.seat(), library, card.getId(),
                        orderedTop ? OptionalInt.of(index) : OptionalInt.empty(), lifetime,
                        () -> card.getCurrentState().getName());
            }
            index++;
        }
    }

    /** Augment an existing authorized snapshot without inspecting a live zone. */
    public AuthorizedView appendTo(AuthorizedView base) {
        if (closed || restoring || base.context() != context || base.window() != window) {
            throw new IllegalArgumentException("Foreign or stale observation window");
        }
        var objects = new ArrayList<>(base.objects());
        if (objects.stream().anyMatch(o -> o.zone() == AuthorizedView.Zone.LIBRARY)) {
            throw new IllegalArgumentException("Library observations are already present");
        }
        int firstRank = Math.addExact(objects.stream().mapToInt(AuthorizedView.SeenObject::rank).max().orElse(-1), 1);
        objects.addAll(memory.snapshot(firstRank));
        return new AuthorizedView(context, window, base.turn(), base.phase(), base.active(),
                base.own(), base.opponent(), objects);
    }

    @Subscribe
    public void shuffled(GameEventShuffle event) {
        invalidate(event.player());
    }

    @Subscribe
    public void zoneChanged(GameEventZone event) {
        if (event.zoneType() == ZoneType.Library) {
            // A change to an unknown library can shift positions. Never inspect event.card().
            invalidate(event.player());
        }
    }

    @Subscribe
    public void resolved(GameEventSpellResolved event) {
        advance();
    }

    @Subscribe
    public void priority(GameEventPlayerPriority event) {
        advance();
    }

    @Subscribe
    public void phase(GameEventTurnPhase event) {
        advance();
    }

    @Subscribe
    public void snapshotRestored(GameEventSnapshotRestored event) {
        if (closed) {
            return;
        }
        if (event.start()) {
            clearLibraries();
            advance();
        }
        restoring = event.start();
    }

    public void close() {
        clearLibraries();
        closed = true;
    }

    private void clearLibraries() {
        memory.invalidateLibrary(Seat.FIRST);
        memory.invalidateLibrary(Seat.SECOND);
    }

    private void advance() {
        if (!closed) {
            memory.openWindow(++window);
        }
    }

    private void invalidate(PlayerView player) {
        Seat seat = seatOf(player);
        if (!closed && seat != null) {
            memory.invalidateLibrary(seat);
        }
    }

    private Seat seatOf(PlayerView player) {
        if (player == self) {
            return context.seat();
        }
        return player == opponent ? Seat.values()[1 - context.seat().ordinal()] : null;
    }
}
