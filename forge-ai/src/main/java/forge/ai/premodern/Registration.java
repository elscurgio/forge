package forge.ai.premodern;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** The public, validated G1 submission. Its fingerprint may differ from the reference. */
public record Registration(DeckProfile profile, Map<String, Integer> main,
                           Map<String, Integer> sideboard, String sha256) {
    public Registration {
        Objects.requireNonNull(profile);
        DeckProfile.requireDigest(sha256);
        main = counts(main);
        sideboard = counts(sideboard);
        if (size(main) != 60 || size(sideboard) != 15) {
            throw new IllegalArgumentException("Expected a 60+15 registration");
        }
    }

    static Map<String, Integer> counts(Map<String, Integer> source) {
        Map<String, Integer> copy = new TreeMap<>(Map.copyOf(source));
        copy.forEach((name, count) -> {
            if (name.isBlank() || count <= 0) {
                throw new IllegalArgumentException("Invalid card name or quantity for " + name);
            }
        });
        return Collections.unmodifiableMap(copy);
    }

    static long size(Map<String, Integer> counts) {
        return counts.values().stream().mapToLong(Integer::longValue).sum();
    }
}
