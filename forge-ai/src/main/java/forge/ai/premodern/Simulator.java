package forge.ai.premodern;

import java.util.Map;
import java.util.Objects;

/**
 * One batch per decision. Reconstruct hypothetical positions from the view alone.
 * Use the same samples for competing lines and an isolated local RNG.
 */
@FunctionalInterface
public interface Simulator {
    enum Mode { ALL_CHOICES, CRITICAL_ONLY }
    enum Proof { FORCED_WIN, FORCED_LOSS }

    record Request(Decision decision, Mode mode, long seed, int successorBudget) {
        public Request {
            Objects.requireNonNull(decision);
            Objects.requireNonNull(mode);
            if (successorBudget < 1) {
                throw new IllegalArgumentException("Expected a positive successor budget");
            }
        }

        /** A process adapter must correlate the response before binding it to this local request. */
        public Evaluation result(Map<Action.Key, Integer> scores, int successors, boolean complete) {
            return result(scores, Map.of(), successors, complete);
        }

        /** Proofs require exhaustive coverage of the relevant replies, independent of the score horizon. */
        public Evaluation result(Map<Action.Key, Integer> scores, Map<Action.Key, Proof> proofs,
                                 int successors, boolean complete) {
            return new Evaluation(this, scores, proofs, successors, complete);
        }
    }

    /** Missing lines cannot establish a forced result. Late responses belong to their original request. */
    final class Evaluation {
        private final Request issuer;
        private final Map<Action.Key, Integer> scores;
        private final Map<Action.Key, Proof> proofs;
        private final int successors;
        private final boolean complete;

        private Evaluation(Request request, Map<Action.Key, Integer> scores, Map<Action.Key, Proof> proofs,
                           int successors, boolean complete) {
            this.issuer = request;
            this.scores = Map.copyOf(scores);
            this.proofs = Map.copyOf(proofs);
            this.successors = successors;
            this.complete = complete;
            var options = request.decision().options();
            if (successors < 0 || successors > request.successorBudget()
                    || (complete && this.scores.size() != options.size())
                    || (!complete && !this.proofs.isEmpty()) || !this.scores.keySet().containsAll(this.proofs.keySet())
                    || !options.stream().map(Action::key).toList().containsAll(this.scores.keySet())) {
                throw new IllegalArgumentException("Invalid simulation coverage");
            }
        }

        public Map<Action.Key, Integer> scoresFor(Request request) {
            requireIssuer(request);
            return scores;
        }

        public Map<Action.Key, Proof> proofsFor(Request request) {
            requireIssuer(request);
            return proofs;
        }

        private void requireIssuer(Request request) {
            if (issuer != request) {
                throw new IllegalArgumentException("Stale or foreign evaluation");
            }
        }

        public int successors() {
            return successors;
        }

        public boolean complete() {
            return complete;
        }
    }

    Evaluation evaluate(Request request);
}
