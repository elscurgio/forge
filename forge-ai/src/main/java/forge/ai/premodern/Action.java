package forge.ai.premodern;

import java.util.List;
import java.util.Objects;

/** An observable option. No engine card IDs, ability instances or lazy evaluators. */
public record Action(Key key, Kind kind, List<String> modes, int x,
                     List<String> targets, List<String> payments) {
    public enum Kind { PLAY, ACTIVATE, MANA, ATTACK, BLOCK, MULLIGAN, CHOICE, PASS }

    /** Stable semantic action key, then observable rank for interchangeable copies. */
    public record Key(String value, int rank) implements Comparable<Key> {
        public Key {
            if (value.isBlank() || rank < 0) {
                throw new IllegalArgumentException("Invalid action key");
            }
        }

        @Override
        public String toString() {
            return "Key[rank=" + rank + "]";
        }

        @Override
        public int compareTo(Key other) {
            int byValue = value.compareTo(other.value);
            return byValue == 0 ? Integer.compare(rank, other.rank) : byValue;
        }
    }

    @Override
    public String toString() {
        return "Action[" + kind + ", rank=" + key.rank() + "]";
    }

    public Action {
        Objects.requireNonNull(key);
        Objects.requireNonNull(kind);
        modes = List.copyOf(modes);
        targets = List.copyOf(targets);
        payments = List.copyOf(payments);
        if (x < 0 || (kind == Kind.PASS
                && (x != 0 || !modes.isEmpty() || !targets.isEmpty() || !payments.isEmpty()))) {
            throw new IllegalArgumentException("Invalid action parameters");
        }
    }
}
