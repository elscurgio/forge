package forge.ai.premodern;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;

/** Always relative to the initial registration, never the previous game's deck. */
public record SideboardPlan(Map<String, Integer> in, Map<String, Integer> out) {
    public SideboardPlan {
        in = Registration.counts(in);
        out = Registration.counts(out);
        if (in.isEmpty() || Registration.size(in) != Registration.size(out)
                || !Collections.disjoint(in.keySet(), out.keySet())) {
            throw new IllegalArgumentException("Empty, unbalanced or circular sideboard plan");
        }
    }

    @Override
    public String toString() {
        return "SideboardPlan[private]";
    }

    @FunctionalInterface
    public interface Policy {
        /** Empty means no safe swap. Invalid data must fail, never become an empty plan. */
        Optional<SideboardPlan> plan(SeatContext context);
    }
}
