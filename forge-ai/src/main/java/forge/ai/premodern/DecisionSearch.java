package forge.ai.premodern;

import java.util.Comparator;
import java.util.Map;
import java.util.Objects;

/** Arbitrates one decision using a simulator that receives only a detached request. */
public final class DecisionSearch {
    public enum Reason { FORCED, QUICK, SEARCHED, INCOMPLETE, TIMEOUT }

    public record Outcome(Decision.Selection selection, Reason reason, int successors) {}

    /** The transport signals this only after cancelling the timed-out evaluation. */
    public static final class TimedOut extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private final Simulator simulator;
    private final Simulator.Mode mode;
    private final int ordinaryBudget;
    private final int criticalBudget;
    private final Decision.Policy deck;
    private final Decision.Policy common;
    private final Decision.Policy audited;

    public DecisionSearch(Simulator simulator, Simulator.Mode mode, int ordinaryBudget, int criticalBudget,
                          Decision.Policy deck, Decision.Policy common, Decision.Policy audited) {
        if (ordinaryBudget < 1 || criticalBudget < ordinaryBudget) {
            throw new IllegalArgumentException("Invalid search budgets");
        }
        this.simulator = Objects.requireNonNull(simulator);
        this.mode = Objects.requireNonNull(mode);
        this.ordinaryBudget = ordinaryBudget;
        this.criticalBudget = criticalBudget;
        this.deck = Objects.requireNonNull(deck);
        this.common = Objects.requireNonNull(common);
        this.audited = Objects.requireNonNull(audited);
    }

    public Outcome choose(Decision decision, boolean critical, long seed) {
        if (decision.options().size() == 1) {
            return new Outcome(decision.select(decision.options().get(0)), Reason.FORCED, 0);
        }
        var fallback = decision.fallback(deck, common, audited);
        if (mode == Simulator.Mode.CRITICAL_ONLY && !critical) {
            return new Outcome(fallback, Reason.QUICK, 0);
        }

        var request = new Simulator.Request(decision, mode, seed, critical ? criticalBudget : ordinaryBudget);
        Simulator.Evaluation evaluation;
        try {
            evaluation = simulator.evaluate(request);
        } catch (TimedOut timeout) {
            return new Outcome(fallback, Reason.TIMEOUT, 0);
        }

        Map<Action.Key, Integer> scores = evaluation.scoresFor(request);
        if (!evaluation.complete()) {
            return new Outcome(fallback, Reason.INCOMPLETE, evaluation.successors());
        }
        var best = decision.options().stream().min(Comparator
                .<Action>comparingInt(action -> scores.get(action.key())).reversed()
                .thenComparing(action -> !action.key().equals(fallback.key()))
                .thenComparing(Action::key)).orElseThrow();
        return new Outcome(decision.select(best), Reason.SEARCHED, evaluation.successors());
    }
}
