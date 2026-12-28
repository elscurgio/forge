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
                             Seat active, Totals own, Totals opponent, List<SeenObject> objects,
                             List<StackLine> stack) {
    public AuthorizedView(SeatContext context, long window, int turn, String phase, Seat active,
                          Totals own, Totals opponent, List<SeenObject> objects) {
        this(context, window, turn, phase, active, own, opponent, objects, List.of());
    }

    /** Stack relationships use ranks from this snapshot and never expose engine identifiers. */
    public record StackLine(int rank, boolean ability, boolean trigger, List<Integer> cardTargets,
                            List<Integer> stackTargets, List<Seat> playerTargets, int opaqueTargets) {
        public StackLine {
            cardTargets = List.copyOf(cardTargets);
            stackTargets = List.copyOf(stackTargets);
            playerTargets = List.copyOf(playerTargets);
            if (rank < 0 || opaqueTargets < 0) {
                throw new IllegalArgumentException("Invalid stack observation");
            }
        }
    }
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

    public record Mana(int white, int blue, int black, int red, int green, int colorless) {
        public static final Mana EMPTY = new Mana(0, 0, 0, 0, 0, 0);

        public Mana {
            if (white < 0 || blue < 0 || black < 0 || red < 0 || green < 0 || colorless < 0) {
                throw new IllegalArgumentException("Negative mana quantity");
            }
        }
    }

    public record Totals(int life, int handSize, int librarySize, Mana mana) {
        public Totals(int life, int handSize, int librarySize) {
            this(life, handSize, librarySize, Mana.EMPTY);
        }

        public Totals {
            Objects.requireNonNull(mana);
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
        stack = List.copyOf(stack);
        var ranks = new HashSet<Integer>();
        var stackRanks = new HashSet<Integer>();
        var ownPositions = new HashSet<Integer>();
        var otherPositions = new HashSet<Integer>();
        for (SeenObject object : objects) {
            if (!ranks.add(object.rank())) {
                throw new IllegalArgumentException("Duplicate observable rank");
            }
            if (object.zone() == Zone.STACK) {
                stackRanks.add(object.rank());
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
        var stackEntries = new HashSet<Integer>();
        for (StackLine line : stack) {
            if (!stackRanks.contains(line.rank()) || !stackEntries.add(line.rank())
                    || !ranks.containsAll(line.cardTargets()) || !stackRanks.containsAll(line.stackTargets())) {
                throw new IllegalArgumentException("Stack entry references an unobserved object");
            }
        }
    }

    @Override
    public String toString() {
        return "AuthorizedView[seat=" + context.seat() + ", game=" + context.gameNumber()
                + ", window=" + window + "]";
    }
}
