package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.List;

/**
 * A kind of career event (FNM, PTQ, Pro Tour), read from res/career/events.txt so new tiers are a data line.
 */
public final class CareerEventTier {
    private final String name;
    private final int players;
    private final int rounds;
    private final int bestOf;
    private final boolean top8;
    private final String pool;
    private final int qualifyWins;

    private CareerEventTier(String name, int players, int rounds, int bestOf, boolean top8, String pool, int qualifyWins) {
        this.name = name;
        this.players = players;
        this.rounds = rounds;
        this.bestOf = bestOf;
        this.top8 = top8;
        this.pool = pool;
        this.qualifyWins = qualifyWins;
    }

    /** Parses lines of the form {@code Name|Players|Rounds|BestOf|Top8|Pool|Qualify}, lowest tier first. */
    public static List<CareerEventTier> parse(List<String> lines) {
        List<CareerEventTier> tiers = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] fields = trimmed.split("\\|");
            if (fields.length != 7) {
                throw new IllegalArgumentException("Career tier needs 7 fields: " + trimmed);
            }
            String name = fields[0].trim();
            int players = Integer.parseInt(fields[1].trim());
            int rounds = Integer.parseInt(fields[2].trim());
            // Every field is a power of two, so Swiss never needs a bye and the top 8 cut is always full
            if (players < 2 || players % 2 != 0) {
                throw new IllegalArgumentException(name + " needs an even field, not " + players);
            }
            String qualify = fields[6].trim();
            int qualifyWins = qualify.equals("-") ? -1 : Integer.parseInt(qualify);
            if (qualifyWins > rounds) {
                throw new IllegalArgumentException(name + " asks " + qualifyWins + " wins but plays " + rounds + " rounds");
            }
            tiers.add(new CareerEventTier(name, players, rounds, Integer.parseInt(fields[3].trim()),
                    Boolean.parseBoolean(fields[4].trim()), fields[5].trim(), qualifyWins));
        }
        for (int i = 0; i < tiers.size(); i++) {
            boolean last = i == tiers.size() - 1;
            if (last != (tiers.get(i).qualifyWins < 0)) {
                throw new IllegalArgumentException(tiers.get(i).name + (last ? " is the last tier and qualifies for nothing"
                        : " needs the wins that qualify for the next tier"));
            }
        }
        return tiers;
    }

    public String getName() { return name; }
    public int getPlayers() { return players; }
    public int getRounds() { return rounds; }
    public int getBestOf() { return bestOf; }
    public boolean hasTop8() { return top8; }
    /** Where the field comes from: {@link OpponentPool#PRECONS} or a folder under the bloc's opponents. */
    public String getPool() { return pool; }
    /** The Swiss wins that give the invitation to the next tier; -1 for the last tier. */
    public int getQualifyWins() { return qualifyWins; }

    @Override
    public String toString() { return name; }
}
