package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * One career event: Swiss rounds, then a top 8 for tiers that have one. The human (seat 0) plays every match of
 * theirs and reports it; every other table is a coin flip drawn from the event's seed, so a saved event replays the
 * same way. The top 8 cut is on points, then opponents' match-win percentage, then a seeded draw.
 * <p>
 * Kept as plain fields so the career save can write it as it is.
 */
public class CareerEvent {
    public static final int HUMAN = 0;
    private static final double MIN_MATCH_WIN_PERCENTAGE = 1.0 / 3;
    // Seeds 1v8, 4v5, 2v7, 3v6 so the top two seeds can only meet in the final
    private static final int[] BRACKET_ORDER = {0, 7, 3, 4, 1, 6, 2, 5};

    public enum Phase { SWISS, TOP8, OVER }

    private final int swissRounds;
    private final boolean hasTop8;
    private final List<String> decks = new ArrayList<>();
    private final long seed;
    private int draws = 0;
    private final int[] tiebreak;

    private Phase phase = Phase.SWISS;
    private final List<Match> matches = new ArrayList<>();
    private final List<Match> currentRound = new ArrayList<>();
    private final List<Integer> top8 = new ArrayList<>();
    private final List<Integer> bracketAlive = new ArrayList<>();
    private int champion = -1;

    /**
     * @param opponentDecks one deck name per AI seat, seat 1 onwards; the same list may sit at several seats
     */
    public CareerEvent(int swissRounds, boolean hasTop8, List<String> opponentDecks, long seed) {
        if ((opponentDecks.size() + 1) % 2 != 0) {
            throw new IllegalArgumentException("Swiss without byes needs an even field, not " + (opponentDecks.size() + 1));
        }
        if (hasTop8 && opponentDecks.size() + 1 < 8) {
            throw new IllegalArgumentException("A top 8 needs at least 8 players");
        }
        this.swissRounds = swissRounds;
        this.hasTop8 = hasTop8;
        this.seed = seed;
        decks.add(null);
        decks.addAll(opponentDecks);
        tiebreak = new int[decks.size()];
        Random rng = nextRandom();
        for (int seat = 0; seat < tiebreak.length; seat++) {
            tiebreak[seat] = rng.nextInt();
        }
        pairSwissRound();
    }

    /** Records the human's current match, resolves every other table, and moves on to the next round. */
    public void reportHumanMatch(boolean humanWon) {
        Match humanMatch = getHumanMatch();
        if (humanMatch == null) {
            throw new IllegalStateException("The human has no match to report");
        }
        humanMatch.winner = humanWon ? HUMAN : humanMatch.opponentOf(HUMAN);
        finishRound();
        // A human out of the top 8 has nothing left to play: the bracket runs to its champion on its own
        while (phase != Phase.OVER && getHumanMatch() == null) {
            finishRound();
        }
    }

    /** The human's match in the current round, or null once they have nothing left to play. */
    public Match getHumanMatch() {
        for (Match match : currentRound) {
            if (match.involves(HUMAN)) {
                return match;
            }
        }
        return null;
    }

    private void finishRound() {
        Random rng = nextRandom();
        for (Match match : currentRound) {
            if (match.winner < 0) {
                match.winner = rng.nextBoolean() ? match.seatA : match.seatB;
            }
        }
        matches.addAll(currentRound);
        List<Integer> winners = new ArrayList<>();
        for (Match match : currentRound) {
            winners.add(match.winner);
        }
        currentRound.clear();

        if (phase == Phase.SWISS) {
            if (getSwissRoundsPlayed() < swissRounds) {
                pairSwissRound();
            } else if (hasTop8) {
                List<Integer> standings = getStandings();
                for (int position : BRACKET_ORDER) {
                    top8.add(standings.get(position));
                }
                bracketAlive.addAll(top8);
                phase = Phase.TOP8;
                pairBracketRound();
            } else {
                phase = Phase.OVER;
            }
        } else {
            // Winners come back in bracket order because the round was paired in that order
            bracketAlive.clear();
            bracketAlive.addAll(winners);
            if (bracketAlive.size() == 1) {
                champion = bracketAlive.get(0);
                phase = Phase.OVER;
            } else {
                pairBracketRound();
            }
        }
    }

    private void pairBracketRound() {
        int round = swissRounds + 1 + (int) matches.stream().filter(m -> m.top8).map(m -> m.round).distinct().count();
        for (int i = 0; i < bracketAlive.size(); i += 2) {
            currentRound.add(new Match(round, bracketAlive.get(i), bracketAlive.get(i + 1), true));
        }
    }

    private void pairSwissRound() {
        int round = getSwissRoundsPlayed() + 1;
        Set<Long> played = new HashSet<>();
        Set<String> humanFaced = new HashSet<>();
        for (Match match : matches) {
            played.add(pairKey(match.seatA, match.seatB));
            if (match.involves(HUMAN)) {
                humanFaced.add(decks.get(match.opponentOf(HUMAN)));
            }
        }

        // Shuffle first so equal records meet in a seeded random order, then group by record
        List<Integer> order = new ArrayList<>();
        for (int seat = 0; seat < decks.size(); seat++) {
            order.add(seat);
        }
        Collections.shuffle(order, nextRandom());
        order.sort(Comparator.comparingInt(seat -> -getSwissWins(seat)));

        // Pair the human first so their opponent can be a deck list they have not met at the same record
        order.remove(Integer.valueOf(HUMAN));
        int humanWins = getSwissWins(HUMAN);
        List<Integer> humanCandidates = new ArrayList<>(order);
        humanCandidates.sort(Comparator
                .comparingInt((Integer seat) -> Math.abs(getSwissWins(seat) - humanWins))
                .thenComparingInt(seat -> humanFaced.contains(decks.get(seat)) ? 1 : 0));
        for (int opponent : humanCandidates) {
            if (played.contains(pairKey(HUMAN, opponent))) {
                continue;
            }
            List<Integer> rest = new ArrayList<>(order);
            rest.remove(Integer.valueOf(opponent));
            List<Match> others = pairRest(rest, played, round);
            if (others != null) {
                currentRound.add(new Match(round, HUMAN, opponent, false));
                currentRound.addAll(others);
                return;
            }
        }
        throw new IllegalStateException("No Swiss pairing without a rematch in round " + round);
    }

    // Backtracks so a late group of players who already met each other cannot leave the round unpaired
    private static List<Match> pairRest(List<Integer> remaining, Set<Long> played, int round) {
        if (remaining.isEmpty()) {
            return new ArrayList<>();
        }
        int first = remaining.get(0);
        for (int i = 1; i < remaining.size(); i++) {
            int other = remaining.get(i);
            if (played.contains(pairKey(first, other))) {
                continue;
            }
            List<Integer> rest = new ArrayList<>(remaining);
            rest.remove(i);
            rest.remove(0);
            List<Match> paired = pairRest(rest, played, round);
            if (paired != null) {
                paired.add(0, new Match(round, first, other, false));
                return paired;
            }
        }
        return null;
    }

    private static long pairKey(int a, int b) {
        return ((long) Math.min(a, b) << 32) | Math.max(a, b);
    }

    private Random nextRandom() {
        return new Random(seed ^ (0x9E3779B97F4A7C15L * ++draws));
    }

    private int getSwissRoundsPlayed() {
        return (int) matches.stream().filter(m -> !m.top8).map(m -> m.round).distinct().count();
    }

    public int getSwissWins(int seat) {
        return (int) matches.stream().filter(m -> !m.top8 && m.winner == seat).count();
    }

    public int getSwissLosses(int seat) {
        return (int) matches.stream().filter(m -> !m.top8 && m.involves(seat) && m.winner != seat).count();
    }

    /** The average of each Swiss opponent's match-win percentage, each floored at one third. */
    public double getOpponentsMatchWinPercentage(int seat) {
        double total = 0;
        int opponents = 0;
        for (Match match : matches) {
            if (match.top8 || !match.involves(seat)) {
                continue;
            }
            int opponent = match.opponentOf(seat);
            int played = getSwissWins(opponent) + getSwissLosses(opponent);
            total += Math.max(MIN_MATCH_WIN_PERCENTAGE, (double) getSwissWins(opponent) / played);
            opponents++;
        }
        return opponents == 0 ? 0 : total / opponents;
    }

    /** Every seat after the Swiss rounds played so far: points, then opponents' match-win percentage, then a seeded draw. */
    public List<Integer> getStandings() {
        List<Integer> standings = new ArrayList<>();
        for (int seat = 0; seat < decks.size(); seat++) {
            standings.add(seat);
        }
        standings.sort(Comparator
                .comparingInt((Integer seat) -> -getSwissWins(seat))
                .thenComparingDouble(seat -> -getOpponentsMatchWinPercentage(seat))
                .thenComparingInt(seat -> tiebreak[seat]));
        return standings;
    }

    public Phase getPhase() { return phase; }
    public boolean isOver() { return phase == Phase.OVER; }
    public List<Match> getMatches() { return Collections.unmodifiableList(matches); }
    /** The top 8 in bracket order, empty before the cut or for tiers without one. */
    public List<Integer> getTop8() { return Collections.unmodifiableList(top8); }
    /** The seat that won the top 8, or null for tiers without one or before the final. */
    public Integer getChampion() { return champion < 0 ? null : champion; }
    /** The deck list at an AI seat; null for the human. */
    public String getDeck(int seat) { return decks.get(seat); }
    public int getSeats() { return decks.size(); }

    public static class Match {
        private final int round;
        private final int seatA;
        private final int seatB;
        private final boolean top8;
        private int winner = -1;

        Match(int round, int seatA, int seatB, boolean top8) {
            this.round = round;
            this.seatA = seatA;
            this.seatB = seatB;
            this.top8 = top8;
        }

        public int getRound() { return round; }
        public int getSeatA() { return seatA; }
        public int getSeatB() { return seatB; }
        public boolean isTop8() { return top8; }
        public int getWinner() { return winner; }

        public boolean involves(int seat) { return seatA == seat || seatB == seat; }
        public int opponentOf(int seat) { return seatA == seat ? seatB : seatA; }
    }
}
