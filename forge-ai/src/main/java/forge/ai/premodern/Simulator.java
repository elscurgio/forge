package forge.ai.premodern;

import java.util.Map;
import java.util.Objects;

/**
 * One batch per decision. Reconstruct hypothetical positions from the view alone.
 * Use the same determinizations for competing lines and an isolated local RNG.
 */
@FunctionalInterface
public interface Simulator {
    enum Mode { ALL_CHOICES, CRITICAL_ONLY }

    record Request(Decision decision, Mode mode, long seed, int successorBudget) {
        public Request {
            Objects.requireNonNull(decision);
            Objects.requireNonNull(mode);
            if (successorBudget < 1) {
                throw new IllegalArgumentException("Expected a positive successor budget");
            }
        }
    }

    /** Scores are keyed by offered actions. Missing lines cannot establish a forced result. */
    record Evaluation(Map<Action.Key, Integer> scores, int successors, boolean complete) {
        public Evaluation {
            scores = Map.copyOf(scores);
            if (successors < 0) {
                throw new IllegalArgumentException("Negative successor count");
            }
        }

        public void validate(Request request) {
            var options = request.decision().options();
            if (successors > request.successorBudget()
                    || (complete && scores.size() != options.size())
                    || !options.stream().map(Action::key).toList().containsAll(scores.keySet())) {
                throw new IllegalArgumentException("Invalid simulation coverage");
            }
        }
    }

    Evaluation evaluate(Request request);
}
