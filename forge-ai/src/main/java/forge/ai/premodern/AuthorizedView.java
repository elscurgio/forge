package forge.ai.premodern;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import forge.ai.premodern.SeatContext.Seat;

/**
 * Detached input for one decision. The adapter checks permission BEFORE reading
 * an object. Unknown hands and libraries contribute counts only, never placeholders.
 */
public record AuthorizedView(SeatContext context, long window, int turn, String phase,
                             Seat active, Totals own, Totals opponent, List<SeenObject> objects) {
    public enum Zone { HAND, LIBRARY, BATTLEFIELD, GRAVEYARD, EXILE, STACK }
    public enum Access { PUBLIC, OWN, REVEALED, EFFECT }

    /** Public state needed to reconstruct an ordinary permanent in a hypothetical game. */
    public record Battlefield(Seat owner, boolean sick, int damage, int power, int toughness,
                              boolean plainState) {
        public Battlefield {
            Objects.requireNonNull(owner);
            if (damage < 0) {
                throw new IllegalArgumentException("Negative marked damage");
            }
        }
    }

    public record Totals(int life, int handSize, int librarySize) {
        public Totals {
            if (handSize < 0 || librarySize < 0) {
                throw new IllegalArgumentException("Negative zone size");
            }
        }
    }

    /** EFFECT is scoped to this window. REVEALED requires unbroken legal tracking. */
    public record Face(String name, Access access) {
        @Override
        public String toString() {
            return "Face[access=" + access + "]";
        }

        public Face {
            Objects.requireNonNull(access);
            if (name.isBlank()) {
                throw new IllegalArgumentException("Missing face name");
            }
        }
    }

    /**
     * Rank is local to this view, including duplicates. In a private zone controller
     * denotes the zone owner. A known face implies no knowledge of library order.
     * A legally tracked position is zero-based from the top and expires on shuffle.
     */
    public record SeenObject(int rank, Seat controller, Zone zone, Optional<Face> face,
                             boolean tapped, boolean faceDown, OptionalInt libraryIndex,
                             Optional<Battlefield> battlefield) {
        public SeenObject(int rank, Seat controller, Zone zone, Optional<Face> face,
                          boolean tapped, boolean faceDown, OptionalInt libraryIndex) {
            this(rank, controller, zone, face, tapped, faceDown, libraryIndex, Optional.empty());
        }

        public SeenObject {
            Objects.requireNonNull(controller);
            Objects.requireNonNull(zone);
            Objects.requireNonNull(face);
            Objects.requireNonNull(battlefield);
            if (rank < 0 || (face.isEmpty() && zone != Zone.STACK && (!faceDown || zone == Zone.HAND || zone == Zone.LIBRARY))
                    || (tapped && zone != Zone.BATTLEFIELD)
                    || (battlefield.isPresent() && (zone != Zone.BATTLEFIELD || faceDown
                            || face.map(Face::access).orElse(null) != Access.PUBLIC))
                    || (libraryIndex.isPresent() && (zone != Zone.LIBRARY || libraryIndex.getAsInt() < 0))) {
                throw new IllegalArgumentException("Invalid observable object");
            }
        }

        @Override
        public String toString() {
            return "SeenObject[rank=" + rank + "]";
        }
    }

    public AuthorizedView {
        Objects.requireNonNull(context);
        Objects.requireNonNull(active);
        Objects.requireNonNull(own);
        Objects.requireNonNull(opponent);
        if (window < 0 || turn < 0 || phase.isBlank()) {
            throw new IllegalArgumentException("Invalid decision window");
        }
        objects = List.copyOf(objects);
        var ranks = new HashSet<Integer>();
        var ownPositions = new HashSet<Integer>();
        var otherPositions = new HashSet<Integer>();
        for (SeenObject object : objects) {
            if (!ranks.add(object.rank())) {
                throw new IllegalArgumentException("Duplicate observable rank");
            }
            if (object.libraryIndex().isPresent()) {
                int index = object.libraryIndex().getAsInt();
                boolean self = object.controller() == context.seat();
                if (index >= (self ? own : opponent).librarySize()
                        || !(self ? ownPositions : otherPositions).add(index)) {
                    throw new IllegalArgumentException("Invalid or duplicate known library position");
                }
            }
            object.face().ifPresent(face -> {
                if (face.access() == Access.OWN
                        && (object.controller() != context.seat() || object.zone() == Zone.LIBRARY)) {
                    throw new IllegalArgumentException("Ownership does not grant this visibility");
                }
                if (face.access() == Access.PUBLIC
                        && (object.zone() == Zone.HAND || object.zone() == Zone.LIBRARY)) {
                    throw new IllegalArgumentException("Hidden zones require an explicit permission");
                }
            });
        }
    }

    @Override
    public String toString() {
        return "AuthorizedView[seat=" + context.seat() + ", game=" + context.gameNumber()
                + ", window=" + window + "]";
    }
}
