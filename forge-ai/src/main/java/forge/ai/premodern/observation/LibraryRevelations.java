package forge.ai.premodern.observation;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext.Seat;

/** Observation memory for one seat in one local Premodern duel. Owned by the game adapter. */
public final class LibraryRevelations {
    public enum Lifetime { TRACKED, EFFECT }

    // The occurrence is an adapter-local handle. Only observable ranks leave this class.
    private record Occurrence(Seat owner, long handle) {}
    private record Observation(Seat owner, Face face, OptionalInt position) {}

    private static final Comparator<Observation> OBSERVABLE_ORDER = Comparator
            .comparing(Observation::owner)
            .thenComparingInt(o -> o.position().orElse(-1))
            .thenComparing(o -> o.face().name())
            .thenComparing(o -> o.face().access());

    private final Seat observer;
    private final Map<Occurrence, Observation> tracked = new HashMap<>();
    private final Map<Occurrence, Observation> effects = new HashMap<>();
    private long window = -1;

    public LibraryRevelations(Seat observer) {
        this.observer = Objects.requireNonNull(observer);
    }

    public void openWindow(long nextWindow) {
        if (nextWindow <= window) {
            throw new IllegalArgumentException("Observation windows must advance");
        }
        endEffect();
        window = nextWindow;
    }

    /**
     * Accept only notifications already authorized by the rules adapter. A position is
     * optional evidence supplied by that effect, never inferred from the occurrence.
     * The face reader is invoked only for this seat and current window, and is never retained.
     */
    public void reveal(long eventWindow, Seat recipient, Seat owner, long occurrence,
                       OptionalInt position, Lifetime lifetime, Supplier<String> readFace) {
        if (window < 0 || eventWindow != window || recipient != observer) {
            return;
        }
        Objects.requireNonNull(owner);
        Objects.requireNonNull(lifetime);
        if (position.isPresent() && position.getAsInt() < 0) {
            throw new IllegalArgumentException("Negative library position");
        }
        var key = new Occurrence(owner, occurrence);
        if (position.isPresent()
                && (positionOccupied(tracked, key, position) || positionOccupied(effects, key, position))) {
            throw new IllegalArgumentException("Conflicting observed library position");
        }
        Access access = lifetime == Lifetime.TRACKED ? Access.REVEALED : Access.EFFECT;
        var observation = new Observation(owner, new Face(readFace.get(), access), position);
        if (lifetime == Lifetime.TRACKED) {
            tracked.put(key, observation);
            effects.remove(key);
        } else {
            effects.put(key, observation);
        }
    }

    private static boolean positionOccupied(Map<Occurrence, Observation> observations,
                                            Occurrence key, OptionalInt position) {
        return observations.entrySet().stream().anyMatch(entry -> !entry.getKey().equals(key)
                && entry.getKey().owner() == key.owner() && entry.getValue().position().equals(position));
    }

    public void endEffect() {
        effects.clear();
    }

    /** Call for a shuffle or other movement after which this library cannot be tracked. */
    public void invalidateLibrary(Seat owner) {
        Objects.requireNonNull(owner);
        tracked.keySet().removeIf(occurrence -> occurrence.owner() == owner);
        effects.keySet().removeIf(occurrence -> occurrence.owner() == owner);
    }

    public List<SeenObject> snapshot(int firstRank) {
        if (firstRank < 0) {
            throw new IllegalArgumentException("Negative first observable rank");
        }
        var visible = new HashMap<>(tracked);
        visible.putAll(effects);
        var ordered = visible.values().stream().sorted(OBSERVABLE_ORDER).toList();
        return IntStream.range(0, ordered.size()).mapToObj(i -> {
            var item = ordered.get(i);
            return new SeenObject(Math.addExact(firstRank, i), item.owner(), Zone.LIBRARY,
                    Optional.of(item.face()), false, false, item.position());
        }).toList();
    }
}
