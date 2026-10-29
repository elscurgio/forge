package forge.ai;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.StringUtils;

import forge.game.spellability.SpellAbility;

/**
 * Records the AI's opinion of every spell ability it evaluates, so the AI review mode can
 * show why the AI played or passed. Off by default; nothing is recorded unless enabled.
 */
public final class AiDecisionTrace {
    private static volatile boolean enabled = false;
    private static final List<String> lines = new ArrayList<>();

    private AiDecisionTrace() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(final boolean enabled0) {
        enabled = enabled0;
        clear();
    }

    public static void record(final SpellAbility sa, final AiPlayDecision opinion) {
        if (!enabled || sa.isManaAbility()) {
            return;
        }
        final String target = sa.usesTargeting() && !sa.getTargets().isEmpty() ? " -> " + sa.getTargets() : "";
        final String line = String.format("%s [%s] %s : %s%s", sa.getActivatingPlayer(), opinion,
                sa.getHostCard().getName(), StringUtils.abbreviate(sa.toString(), 120), target);
        synchronized (lines) {
            lines.add(line);
        }
    }

    /** Returns the lines recorded since the last call and clears them. */
    public static List<String> take() {
        synchronized (lines) {
            final List<String> result = new ArrayList<>(lines);
            lines.clear();
            return result;
        }
    }

    public static void clear() {
        synchronized (lines) {
            lines.clear();
        }
    }
}
