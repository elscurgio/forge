package forge.gamemodes.career;

import java.util.List;

/**
 * The career's economy and record: rating pays entries, results pay rating and boosters, and the score is the
 * number of events entered before the title. A career cannot be lost.
 */
public class CareerProgress {
    private int rating = 0;
    private int unopenedBoosters = 0;
    private int eventsPlayed = 0;
    private boolean leftLowestTier = false;
    private boolean champion = false;

    public boolean canEnter(CareerEventTier tier) {
        return !champion && rating >= tier.getEntry();
    }

    /** Pays the entry at registration: a match quit later does not give it back. */
    public void enter(CareerEventTier tier, List<CareerEventTier> tiers) {
        if (!canEnter(tier)) {
            throw new IllegalStateException("Cannot enter " + tier + " with " + rating + " rating");
        }
        rating -= tier.getEntry();
        eventsPlayed++;
        if (tiers.indexOf(tier) > 0) {
            leftLowestTier = true;
        }
    }

    public void award(CareerEventTier.Payout payout) {
        rating += payout.getRating();
        unopenedBoosters += payout.getBoosters();
    }

    public void takeBooster() {
        if (unopenedBoosters == 0) {
            throw new IllegalStateException("No booster left to open");
        }
        unopenedBoosters--;
    }

    public void crown() {
        champion = true;
    }

    public int getRating() { return rating; }
    public int getUnopenedBoosters() { return unopenedBoosters; }
    public int getEventsPlayed() { return eventsPlayed; }
    public boolean isChampion() { return champion; }

    /** Boosters keep to the starter deck's colors until the first event above the lowest tier (the first PTQ). */
    public boolean isBoostersLockedToStarterColors() { return !leftLowestTier; }

    /** The number of events entered before the title, lower is better; only meaningful once crowned. */
    public int getScore() { return eventsPlayed; }
}
