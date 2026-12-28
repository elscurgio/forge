package forge.ai.premodern;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import forge.ai.premodern.Simulator.Proof;

/** Arbitrates one decision using a simulator that receives only a detached request. */
public final class DecisionSearch {
    public enum Reason { FORCED, QUICK, SEARCHED, INCOMPLETE, TIMEOUT }

    public record PublicTrace(SeatContext.Seat seat, int turn, long window, Action.Kind kind,
                              Reason reason, int successors) {}

    public record Outcome(Decision.Selection selection, Reason reason, int successors) {
        public PublicTrace publicTrace(Decision decision) {
            Action action = decision.resolve(selection);
            var view = decision.view();
            return new PublicTrace(view.context().seat(), view.turn(), view.window(),
                    action.kind(), reason, successors);
        }
    }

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
        return choose(decision, critical, seed, Set.of());
    }

    /** The adapter identifies offered actions that follow the current primer role. */
    public Outcome choose(Decision decision, boolean critical, long seed, Set<Action.Key> followsRole) {
        Set<Action.Key> preferred = Set.copyOf(followsRole);
        if (!decision.options().stream().map(Action::key).toList().containsAll(preferred)) {
            throw new IllegalArgumentException("Role preferences must belong to the decision");
        }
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
        var best = eligible(decision.options(), evaluation.proofsFor(request), preferred).stream().min(Comparator
                .<Action>comparingInt(action -> scores.get(action.key())).reversed()
                .thenComparing(action -> !action.key().equals(fallback.key()))
                .thenComparing(Action::key)).orElseThrow();
        return new Outcome(decision.select(best), Reason.SEARCHED, evaluation.successors());
    }

    private static List<Action> eligible(List<Action> options, Map<Action.Key, Proof> proofs,
                                         Set<Action.Key> preferred) {
        var wins = options.stream().filter(action -> proofs.get(action.key()) == Proof.FORCED_WIN).toList();
        if (!wins.isEmpty()) {
            return wins;
        }
        var viable = options.stream().filter(action -> proofs.get(action.key()) != Proof.FORCED_LOSS).toList();
        if (viable.isEmpty()) {
            return options;
        }
        var inRole = viable.stream().filter(action -> preferred.contains(action.key())).toList();
        return inRole.isEmpty() ? viable : inRole;
    }
}
