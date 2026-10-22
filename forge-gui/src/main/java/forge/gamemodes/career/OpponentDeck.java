package forge.gamemodes.career;

import java.util.Collections;
import java.util.List;

/** An AI opponent's deck: a bloc precon, or a historical list with the event and place it came from. */
public final class OpponentDeck {
    private final String name;
    private final String setCode;
    private final String event;
    private final int place;
    private final List<String> main;
    private final List<String> sideboard;

    OpponentDeck(String name, String setCode, String event, int place, List<String> main, List<String> sideboard) {
        this.name = name;
        this.setCode = setCode;
        this.event = event;
        this.place = place;
        this.main = Collections.unmodifiableList(main);
        this.sideboard = Collections.unmodifiableList(sideboard);
    }

    public String getName() { return name; }
    /** The set the deck file names (a precon's own set); null when the file names none. */
    public String getSetCode() { return setCode; }
    /** The event the list placed in; null for a precon. */
    public String getEvent() { return event; }
    /** The list's final place; 0 for a precon. */
    public int getPlace() { return place; }
    /** Deck lines ({@code count Name|SET}) on bloc printings. */
    public List<String> getMain() { return main; }
    public List<String> getSideboard() { return sideboard; }

    public int countMain() { return count(main); }
    public int countSideboard() { return count(sideboard); }

    private static int count(List<String> lines) {
        int total = 0;
        for (String line : lines) {
            total += Integer.parseInt(line.substring(0, line.indexOf(' ')));
        }
        return total;
    }

    @Override
    public String toString() { return name; }
}
