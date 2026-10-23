package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Everything a career save holds. Plain fields and collections only, so the save can write it as it is; cards are
 * kept by name because the bloc fixes their printing (see {@link CareerEditions}).
 */
public class CareerData {
    private String name;
    private final String blocName;
    private final String starterDeck;
    private final long seed;
    private int draws = 0;
    private final CareerProgress progress = new CareerProgress();
    private final Map<String, Integer> collection = new TreeMap<>();
    private final List<String> deckMain = new ArrayList<>();
    private final List<String> deckSideboard = new ArrayList<>();
    private final List<String> binderCards = new ArrayList<>();
    private final List<String> rareChoice = new ArrayList<>();
    private CurrentEvent currentEvent;
    private final List<EventRecord> history = new ArrayList<>();

    CareerData(String name, String blocName, String starterDeck, long seed) {
        this.name = name;
        this.blocName = blocName;
        this.starterDeck = starterDeck;
        this.seed = seed;
    }

    /** A fresh seed for the next event, rare choice or binder, so a reloaded career carries on the same way. */
    long nextSeed() {
        return new Random(seed ^ (0x9E3779B97F4A7C15L * ++draws)).nextLong();
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBlocName() { return blocName; }
    public String getStarterDeck() { return starterDeck; }
    public CareerProgress getProgress() { return progress; }
    /** Card name to copies owned: a playset of every card the career holds. */
    public Map<String, Integer> getCollection() { return collection; }
    /** The deck being played, as deck lines on bloc printings; editable at any time within the collection. */
    public List<String> getDeckMain() { return deckMain; }
    public List<String> getDeckSideboard() { return deckSideboard; }
    public List<String> getBinderCards() { return binderCards; }
    /** The rares offered after a match win, one of which the player takes; empty when no choice is waiting. */
    public List<String> getRareChoice() { return rareChoice; }
    /** The event under way, or null between events. */
    public CurrentEvent getCurrentEvent() { return currentEvent; }
    void setCurrentEvent(CurrentEvent currentEvent) { this.currentEvent = currentEvent; }
    public List<EventRecord> getHistory() { return history; }

    public static class CurrentEvent {
        private final String tierName;
        private final CareerEvent event;
        private boolean matchInProgress = false;

        CurrentEvent(String tierName, CareerEvent event) {
            this.tierName = tierName;
            this.event = event;
        }

        public String getTierName() { return tierName; }
        public CareerEvent getEvent() { return event; }
        /** Set while the human plays, saved, so a match quit or crashed counts as lost on the next load. */
        public boolean isMatchInProgress() { return matchInProgress; }
        void setMatchInProgress(boolean matchInProgress) { this.matchInProgress = matchInProgress; }
    }

    public static class EventRecord {
        private final String tierName;
        private final int swissWins;
        private final int swissLosses;
        private final boolean champion;

        EventRecord(String tierName, int swissWins, int swissLosses, boolean champion) {
            this.tierName = tierName;
            this.swissWins = swissWins;
            this.swissLosses = swissLosses;
            this.champion = champion;
        }

        public String getTierName() { return tierName; }
        public int getSwissWins() { return swissWins; }
        public int getSwissLosses() { return swissLosses; }
        public boolean isChampion() { return champion; }
    }
}
