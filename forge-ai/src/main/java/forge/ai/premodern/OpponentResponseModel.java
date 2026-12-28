package forge.ai.premodern;

import java.util.Objects;

/** Evaluates two already legal opponent continuations under a public mana signal. */
public record OpponentResponseModel(int hesitationPercent) {
    public OpponentResponseModel {
        if (hesitationPercent < 0 || hesitationPercent > 100) {
            throw new IllegalArgumentException("Expected an opponent response probability from 0 to 100");
        }
    }

    /**
     * Scores are from the acting seat's perspective. A public registration can make the response
     * credible even when a hypothetical hand lacks it. This calculation changes no game state.
     */
    public int score(Registration published, String representedResponse, int availableBlue, int requiredBlue,
                     int opponentCommits, int opponentWaits) {
        Objects.requireNonNull(published);
        if (requiredBlue < 1 || availableBlue < 0 || representedResponse.isBlank()) {
            throw new IllegalArgumentException("Invalid public mana signal");
        }
        boolean credible = published.main().containsKey(representedResponse)
                || published.sideboard().containsKey(representedResponse);
        int wait = credible && availableBlue >= requiredBlue ? hesitationPercent : 0;
        long total = (long) opponentCommits * (100 - wait) + (long) opponentWaits * wait;
        return Math.toIntExact(Math.floorDiv(total, 100));
    }
}
