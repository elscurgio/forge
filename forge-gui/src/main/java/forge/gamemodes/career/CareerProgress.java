package forge.gamemodes.career;

import java.util.List;

/**
 * The career's invitations, jokers and record. The lowest tier is always open; a good enough result in a tier gives
 * the invitation to the next one for good. Each event pays rare jokers, one more than its Swiss wins. The score is the
 * number of events entered before the title. A career cannot be lost.
 */
public class CareerProgress {
    private int highestInvitation = 0;
    private int jokers = 0;
    private int eventsPlayed = 0;
    private boolean champion = false;

    public boolean canEnter(CareerEventTier tier, List<CareerEventTier> tiers) {
        return !champion && tiers.indexOf(tier) <= highestInvitation;
    }

    public void enter(CareerEventTier tier, List<CareerEventTier> tiers) {
        if (!canEnter(tier, tiers)) {
            throw new IllegalStateException("No invitation to " + tier);
        }
        eventsPlayed++;
    }

    /** Pays the jokers for an event's Swiss wins and gives the next tier's invitation when they are enough. */
    public void finish(CareerEventTier tier, List<CareerEventTier> tiers, int swissWins) {
        jokers += swissWins + 1;
        int index = tiers.indexOf(tier);
        if (tier.getQualifyWins() >= 0 && swissWins >= tier.getQualifyWins()) {
            highestInvitation = Math.max(highestInvitation, index + 1);
        }
    }

    public void spendJoker() {
        if (jokers == 0) {
            throw new IllegalStateException("No joker left");
        }
        jokers--;
    }

    public void crown() {
        champion = true;
    }

    /** The index of the highest tier the career is invited to; 0 is the lowest tier, always open. */
    public int getHighestInvitation() { return highestInvitation; }
    public int getJokers() { return jokers; }
    public int getEventsPlayed() { return eventsPlayed; }
    public boolean isChampion() { return champion; }

    /** The number of events entered before the title, lower is better; only meaningful once crowned. */
    public int getScore() { return eventsPlayed; }
}
