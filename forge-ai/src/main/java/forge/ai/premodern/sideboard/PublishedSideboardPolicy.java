package forge.ai.premodern.sideboard;

import forge.ai.premodern.SeatContext;
import forge.ai.premodern.SideboardPlan;

import java.util.Optional;

/** Selects the published plan from this seat's profile for the declared matchup. */
public final class PublishedSideboardPolicy implements SideboardPlan.Policy {
    @Override
    public Optional<SideboardPlan> plan(SeatContext context) {
        return Optional.ofNullable(context.own().profile().plans().get(context.opponent().profile().id()));
    }
}
