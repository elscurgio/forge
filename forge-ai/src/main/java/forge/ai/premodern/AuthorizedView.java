package forge.ai.premodern;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import forge.ai.premodern.SeatContext.Seat;

/**
 * Detached input for one decision. The adapter checks permission BEFORE reading
 * an object. Unknown hands and libraries contribute counts only, never placeholders.
 */
public record AuthorizedView(SeatContext context, long window, int turn, String phase,
                             Seat active, Totals own, Totals opponent, List<SeenObject> objects) {
    public enum Zone { HAND, LIBRARY, BATTLEFIELD, GRAVEYARD, EXILE, STACK }
    public enum Access { PUBLIC, OWN, REVEALED, EFFECT }

    public record Totals(int life, int handSize, int librarySize) {
        public Totals {
            if (handSize < 0 || librarySize < 0) {
                throw new IllegalArgumentException("Negative zone size");
            }
        }
    }

    /** EFFECT is scoped to this window. REVEALED requires unbroken legal tracking. */
    public record Face(String name, Access access) {
        public Face {
            Objects.requireNonNull(access);
            if (name.isBlank()) {
                throw new IllegalArgumentException("Missing face name");
            }
        }
    }

    /** Rank is local to this view and unique across objects, including duplicates. */
    public record SeenObject(int rank, Seat controller, Zone zone, Optional<Face> face) {
        public SeenObject {
            Objects.requireNonNull(controller);
            Objects.requireNonNull(zone);
            Objects.requireNonNull(face);
            if (rank < 0 || (face.isEmpty() && (zone == Zone.HAND || zone == Zone.LIBRARY))) {
                throw new IllegalArgumentException("Invalid observable object");
            }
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
        for (SeenObject object : objects) {
            if (!ranks.add(object.rank())) {
                throw new IllegalArgumentException("Duplicate observable rank");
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
