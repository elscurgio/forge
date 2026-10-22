package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A kind of career event (FNM, PTQ, Pro Tour, Worlds), read from res/career/events.txt so new tiers are a data line.
 */
public final class CareerEventTier {
    private final String name;
    private final int players;
    private final int rounds;
    private final int bestOf;
    private final int entry;
    private final boolean top8;
    private final String pool;
    private final List<Payout> payouts;

    private CareerEventTier(String name, int players, int rounds, int bestOf, int entry, boolean top8, String pool, List<Payout> payouts) {
        this.name = name;
        this.players = players;
        this.rounds = rounds;
        this.bestOf = bestOf;
        this.entry = entry;
        this.top8 = top8;
        this.pool = pool;
        this.payouts = Collections.unmodifiableList(payouts);
    }

    /** Parses lines of the form {@code Name|Players|Rounds|BestOf|Entry|Top8|Pool|boosters/rating,...}, lowest tier first. */
    public static List<CareerEventTier> parse(List<String> lines) {
        List<CareerEventTier> tiers = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] fields = trimmed.split("\\|");
            if (fields.length != 8) {
                throw new IllegalArgumentException("Career tier needs 8 fields: " + trimmed);
            }
            String name = fields[0].trim();
            int players = Integer.parseInt(fields[1].trim());
            int rounds = Integer.parseInt(fields[2].trim());
            List<Payout> payouts = new ArrayList<>();
            for (String cell : fields[7].split(",")) {
                String[] parts = cell.trim().split("/");
                payouts.add(new Payout(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())));
            }
            if (payouts.size() != rounds + 1) {
                throw new IllegalArgumentException(name + " pays " + payouts.size() + " win counts but plays " + rounds + " rounds");
            }
            // Every field is a power of two, so Swiss never needs a bye and the top 8 cut is always full
            if (players < 2 || players % 2 != 0) {
                throw new IllegalArgumentException(name + " needs an even field, not " + players);
            }
            tiers.add(new CareerEventTier(name, players, rounds, Integer.parseInt(fields[3].trim()),
                    Integer.parseInt(fields[4].trim()), Boolean.parseBoolean(fields[5].trim()), fields[6].trim(), payouts));
        }
        return tiers;
    }

    public String getName() { return name; }
    public int getPlayers() { return players; }
    public int getRounds() { return rounds; }
    public int getBestOf() { return bestOf; }
    public int getEntry() { return entry; }
    public boolean hasTop8() { return top8; }
    /** Where the field comes from: {@link OpponentPool#PRECONS} or a folder under the bloc's opponents. */
    public String getPool() { return pool; }

    /** What the human earns for this many Swiss wins. The top 8 pays nothing more. */
    public Payout getPayout(int swissWins) { return payouts.get(swissWins); }

    @Override
    public String toString() { return name; }

    public static final class Payout {
        private final int boosters;
        private final int rating;

        public Payout(int boosters, int rating) {
            this.boosters = boosters;
            this.rating = rating;
        }

        public int getBoosters() { return boosters; }
        public int getRating() { return rating; }
    }
}
