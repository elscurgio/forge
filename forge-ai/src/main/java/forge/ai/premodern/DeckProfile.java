package forge.ai.premodern;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Public, versioned strategy. Keep the complete guide for display, and expose typed
 * signals to policies. Sideboard plans are directed from this deck to the named opponent.
 */
public record DeckProfile(String id, int revision, Status status, String referenceSha256,
                          String primer, List<String> strategies, Map<String, String> versus,
                          Map<String, List<String>> mainSignals, Map<String, List<String>> sideRisks,
                          Map<String, SideboardPlan> plans) {
    public enum Status { OPPONENT_DRAFT, PILOT_CANDIDATE, PLAYABLE, VALIDATED }

    public DeckProfile {
        if (!id.matches("[a-z0-9-]+") || revision < 1 || primer.isBlank()) {
            throw new IllegalArgumentException("Missing or invalid profile, revision or primer");
        }
        Objects.requireNonNull(status);
        requireDigest(referenceSha256);
        strategies = List.copyOf(strategies);
        versus = Map.copyOf(versus);
        mainSignals = signals(mainSignals);
        sideRisks = signals(sideRisks);
        plans = Map.copyOf(plans);
    }

    static void requireDigest(String digest) {
        if (!digest.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid SHA-256 fingerprint");
        }
    }

    private static Map<String, List<String>> signals(Map<String, List<String>> source) {
        Map<String, List<String>> copy = new TreeMap<>();
        source.forEach((key, value) -> copy.put(key, List.copyOf(value)));
        return Collections.unmodifiableMap(copy);
    }
}
