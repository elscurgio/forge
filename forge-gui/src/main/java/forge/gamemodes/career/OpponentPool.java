package forge.gamemodes.career;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The decks a tier draws its field from. {@link #PRECONS} reads the bloc's precons from res/quest/precons; any other
 * source is a folder of historical lists under res/career/&lt;bloc&gt;/opponents, optionally kept to the places those
 * decks finished in: {@code tournament:5-} is every deck placed 5th or lower, {@code tournament:1-8} the top 8s.
 * Cards are put on bloc printings as they are read, so the shared Quest precons stay untouched.
 */
public final class OpponentPool {
    public static final String PRECONS = "precons";

    private final List<OpponentDeck> decks;

    private OpponentPool(List<OpponentDeck> decks) {
        this.decks = Collections.unmodifiableList(decks);
    }

    public static OpponentPool load(Path resDir, CareerEditions editions, String source) {
        List<OpponentDeck> decks = new ArrayList<>();
        if (PRECONS.equals(source)) {
            for (Path file : CareerEditions.list(resDir.resolve("quest").resolve("precons"), "*.dck")) {
                DeckFile deck = DeckFile.read(file);
                if (editions.getSetCodes().contains(deck.metadata("Set"))) {
                    decks.add(deck.toOpponent(file, editions));
                }
            }
        } else {
            Path dir = editions.getDataDir(resDir).resolve("opponents").resolve(folderOf(source));
            int[] places = placesOf(source);
            for (Path file : CareerEditions.list(dir, "*.dck")) {
                OpponentDeck deck = DeckFile.read(file).toOpponent(file, editions);
                if (deck.getPlace() >= places[0] && deck.getPlace() <= places[1]) {
                    decks.add(deck);
                }
            }
        }
        if (decks.isEmpty()) {
            throw new IllegalArgumentException("No " + source + " decks for " + editions.getBlocName());
        }
        return new OpponentPool(decks);
    }

    /** The folder under the bloc's opponents that a historical source reads. */
    public static String folderOf(String source) {
        int colon = source.indexOf(':');
        return colon < 0 ? source : source.substring(0, colon);
    }

    // The places kept, both ends included; a missing end is open
    private static int[] placesOf(String source) {
        int colon = source.indexOf(':');
        if (colon < 0) {
            return new int[] {Integer.MIN_VALUE, Integer.MAX_VALUE};
        }
        String[] range = source.substring(colon + 1).split("-", -1);
        if (range.length != 2) {
            throw new IllegalArgumentException("Places must read min-max: " + source);
        }
        return new int[] {
                range[0].trim().isEmpty() ? Integer.MIN_VALUE : Integer.parseInt(range[0].trim()),
                range[1].trim().isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(range[1].trim())};
    }

    public List<OpponentDeck> getDecks() { return decks; }

    /** The deck with this name, as an event's seats record it. */
    public OpponentDeck find(String name) {
        for (OpponentDeck deck : decks) {
            if (deck.getName().equals(name)) {
                return deck;
            }
        }
        throw new IllegalArgumentException("No deck named " + name);
    }

    /** A field of opponents: every deck once in a seeded order before any deck sits at a second seat. */
    public List<OpponentDeck> drawField(int count, long seed) {
        Random rng = new Random(seed);
        List<OpponentDeck> field = new ArrayList<>();
        while (field.size() < count) {
            List<OpponentDeck> pass = new ArrayList<>(decks);
            Collections.shuffle(pass, rng);
            field.addAll(pass.subList(0, Math.min(pass.size(), count - field.size())));
        }
        return field;
    }

    private static final class DeckFile {
        private final List<String> metadata = new ArrayList<>();
        private final List<String> main = new ArrayList<>();
        private final List<String> sideboard = new ArrayList<>();

        static DeckFile read(Path file) {
            DeckFile deck = new DeckFile();
            String section = "";
            for (String raw : CareerEditions.readLines(file)) {
                String line = raw.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.startsWith("[")) {
                    section = line.toLowerCase(Locale.ROOT);
                } else if (section.equals("[metadata]")) {
                    deck.metadata.add(line);
                } else if (section.equals("[main]") || section.equals("[sideboard]")) {
                    (section.equals("[main]") ? deck.main : deck.sideboard).add(line);
                }
            }
            return deck;
        }

        String metadata(String key) {
            for (String line : metadata) {
                if (line.startsWith(key + "=")) {
                    return line.substring(key.length() + 1).trim();
                }
            }
            return null;
        }

        OpponentDeck toOpponent(Path file, CareerEditions editions) {
            String place = metadata("Place");
            return new OpponentDeck(metadata("Name"), metadata("Set"), metadata("Event"), place == null ? 0 : Integer.parseInt(place),
                    toBlockPrintings(main, file, editions), toBlockPrintings(sideboard, file, editions));
        }

        private static List<String> toBlockPrintings(List<String> lines, Path file, CareerEditions editions) {
            List<String> cards = new ArrayList<>();
            for (String line : lines) {
                try {
                    cards.add(editions.toBlockPrinting(line));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage(), e);
                }
            }
            return cards;
        }
    }
}
