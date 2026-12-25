package forge.ai.premodern;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** One nonempty set of legal options for a single seat, game and priority window. */
public record Decision(AuthorizedView view, List<Action> options) {
    @FunctionalInterface
    public interface Candidates {
        List<Action> enumerate(AuthorizedView view);
    }

    @FunctionalInterface
    public interface Policy {
        /** Empty means abstention. A deliberate pass must select an offered PASS action. */
        Optional<Selection> choose(Decision decision);
    }

    /** Local capability. Only stable keys, never this token, travel to a simulator or replay. */
    public static final class Selection {
        private final Decision issuer;
        private final Action action;

        private Selection(Decision issuer, Action action) {
            this.issuer = issuer;
            this.action = action;
        }

        public Action.Key key() {
            return action.key();
        }
    }

    @Override
    public String toString() {
        return "Decision[" + view + ", options=" + options.size() + "]";
    }

    public Decision {
        Objects.requireNonNull(view);
        options = options.stream().sorted(Comparator.comparing(Action::key)).toList();
        if (options.isEmpty() || options.stream().map(Action::key).distinct().count() != options.size()) {
            throw new IllegalArgumentException("Expected distinct legal options");
        }
    }

    public Selection select(Action action) {
        if (!options.contains(action)) {
            throw new IllegalArgumentException("Action not offered");
        }
        return new Selection(this, action);
    }

    /** This check precedes, and does not replace, revalidation by Forge. */
    public Action resolve(Selection selection) {
        if (selection.issuer != this) {
            throw new IllegalArgumentException("Stale or foreign selection");
        }
        return selection.action;
    }

    /** Compute before exploration. Never use a timeout or a partial evaluation as a tie breaker. */
    public Selection fallback(Policy deck, Policy common, Policy audited) {
        if (options.size() == 1) {
            return select(options.get(0));
        }
        for (Policy policy : List.of(deck, common, audited)) {
            Optional<Selection> choice = policy.choose(this);
            if (choice.isPresent()) {
                resolve(choice.get());
                return choice.get();
            }
        }
        return select(options.get(0));
    }
}
