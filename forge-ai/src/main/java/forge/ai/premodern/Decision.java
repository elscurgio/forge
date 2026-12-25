package forge.ai.premodern;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import forge.ai.premodern.SeatContext.Seat;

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

    public record Selection(Seat seat, int game, long window, Action.Key key) {
        public Selection {
            Objects.requireNonNull(seat);
            Objects.requireNonNull(key);
        }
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
        return new Selection(view.context().seat(), view.context().gameNumber(), view.window(), action.key());
    }

    /** This check precedes, and does not replace, revalidation by Forge. */
    public Action resolve(Selection selection) {
        if (selection.seat() != view.context().seat() || selection.game() != view.context().gameNumber()
                || selection.window() != view.window()) {
            throw new IllegalArgumentException("Stale or foreign selection");
        }
        return options.stream().filter(action -> action.key().equals(selection.key())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown option"));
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
