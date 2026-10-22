package forge.gamemodes.career;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The printings of one bloc. Every card that enters a career (starter precon, opponents, boosters, trades) is put on
 * the bloc's first set that printed it, so an older reprint in Forge's precons or in a tournament export comes back to
 * its period printing. A card the bloc never printed is refused.
 */
public final class CareerEditions {
    private static final Pattern EDITION_CARD = Pattern.compile("^\\d+[a-z]?\\s+(\\S+)\\s+(.+?)(\\s+@.*)?$");
    private static final Pattern DECK_LINE = Pattern.compile("^(\\d+)\\s+(.+)$");

    private final String blocName;
    private final List<String> setCodes;
    private final Map<String, String> firstPrinting;
    private final Map<String, String> rarity;
    private final Set<String> banned;
    private final Map<String, Map<String, String>> setCards;

    private CareerEditions(String blocName, List<String> setCodes, Map<String, String> firstPrinting,
            Map<String, String> rarity, Set<String> banned, Map<String, Map<String, String>> setCards) {
        this.blocName = blocName;
        this.setCodes = Collections.unmodifiableList(setCodes);
        this.firstPrinting = firstPrinting;
        this.rarity = rarity;
        this.banned = Collections.unmodifiableSet(banned);
        this.setCards = setCards;
    }

    /** Reads the bloc's sets and banned cards from res/formats/Block and their cards from res/editions. */
    public static CareerEditions forBloc(Path resDir, String blocName) {
        Set<String> banned = new HashSet<>();
        List<String> codes = readBlocFormat(resDir.resolve("formats").resolve("Block"), blocName, banned);

        List<Edition> editions = new ArrayList<>();
        for (Path file : list(resDir.resolve("editions"), "*.txt")) {
            Edition edition = Edition.read(file);
            if (edition.code != null && codes.contains(edition.code)) {
                editions.add(edition);
            }
        }
        if (editions.size() != codes.size()) {
            throw new IllegalArgumentException(blocName + " lists " + codes + " but only some have an edition file");
        }
        editions.sort(Comparator.comparing(edition -> edition.date));

        List<String> ordered = new ArrayList<>();
        Map<String, String> firstPrinting = new HashMap<>();
        Map<String, String> rarity = new HashMap<>();
        Map<String, Map<String, String>> setCards = new HashMap<>();
        for (Edition edition : editions) {
            ordered.add(edition.code);
            setCards.put(edition.code, Collections.unmodifiableMap(edition.cards));
            for (Map.Entry<String, String> card : edition.cards.entrySet()) {
                if (firstPrinting.putIfAbsent(card.getKey(), edition.code) == null) {
                    rarity.put(card.getKey(), card.getValue());
                }
            }
        }
        return new CareerEditions(blocName, ordered, firstPrinting, rarity, banned, setCards);
    }

    private static List<String> readBlocFormat(Path blockDir, String blocName, Set<String> banned) {
        for (Path file : list(blockDir, "*.txt")) {
            String name = null;
            List<String> sets = new ArrayList<>();
            List<String> bannedHere = new ArrayList<>();
            for (String line : readLines(file)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("Name:")) {
                    name = trimmed.substring(5).trim();
                } else if (trimmed.startsWith("Sets:")) {
                    for (String code : trimmed.substring(5).split(",")) {
                        sets.add(code.trim());
                    }
                } else if (trimmed.startsWith("Banned:")) {
                    for (String card : trimmed.substring(7).split(";")) {
                        if (!card.trim().isEmpty()) {
                            bannedHere.add(card.trim());
                        }
                    }
                }
            }
            if (blocName.equals(name)) {
                banned.addAll(bannedHere);
                return sets;
            }
        }
        throw new IllegalArgumentException("No block format named " + blocName);
    }

    /**
     * Puts a deck line ({@code count Name|SET|art}, set and art optional) on the bloc's printing. The art index is
     * kept only when the line already named that printing, since another set's art numbers mean nothing there.
     */
    public String toBlockPrinting(String deckLine) {
        Matcher line = DECK_LINE.matcher(deckLine.trim());
        if (!line.matches()) {
            throw new IllegalArgumentException("Not a deck line: " + deckLine);
        }
        String[] parts = line.group(2).split("\\|");
        String name = parts[0].trim();
        String target = firstPrinting.get(name);
        if (target == null) {
            throw new IllegalArgumentException(name + " was never printed in " + blocName);
        }
        String set = parts.length > 1 ? parts[1].trim() : null;
        String art = parts.length > 2 && target.equals(set) ? "|" + parts[2].trim() : "";
        return line.group(1) + " " + name + "|" + target + art;
    }

    public boolean isPrinted(String cardName) { return firstPrinting.containsKey(cardName); }

    /** The set code of the card's bloc printing, or null when the bloc never printed it. */
    public String getPrintingSet(String cardName) { return firstPrinting.get(cardName); }

    /** The rarity letter (C, U, R, M, L for basic lands, S for special) of the card's bloc printing, or null. */
    public String getRarity(String cardName) { return rarity.get(cardName); }

    /** Banned in the bloc's constructed format: never in a career collection, booster or trade binder. */
    public boolean isBanned(String cardName) { return banned.contains(cardName); }

    /** One set's cards, name to rarity letter in that set, in collector order. */
    public Map<String, String> getSetCards(String setCode) {
        Map<String, String> cards = setCards.get(setCode);
        if (cards == null) {
            throw new IllegalArgumentException(setCode + " is not a set of " + blocName);
        }
        return cards;
    }

    /** Every card the bloc printed, in no particular order. */
    public Set<String> getCardNames() { return Collections.unmodifiableSet(firstPrinting.keySet()); }

    public String getBlocName() { return blocName; }

    /** The bloc's set codes, first released first. */
    public List<String> getSetCodes() { return setCodes; }

    /** Where the career keeps this bloc's own data: res/career/invasion for "Invasion Block". */
    public Path getDataDir(Path resDir) {
        return dataDir(resDir, blocName);
    }

    static Path dataDir(Path resDir, String blocName) {
        String slug = blocName.toLowerCase(Locale.ROOT).replaceAll(" block$", "").replaceAll("[^a-z0-9]+", "-");
        return resDir.resolve("career").resolve(slug);
    }

    static List<Path> list(Path dir, String glob) {
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return files;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, glob)) {
            stream.forEach(files::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Collections.sort(files);
        return files;
    }

    static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final class Edition {
        private String code;
        private String date = "";
        // Card name to rarity letter, first entry kept when a set prints several arts
        private final Map<String, String> cards = new LinkedHashMap<>();

        static Edition read(Path file) {
            Edition edition = new Edition();
            String section = "";
            for (String line : readLines(file)) {
                if (line.startsWith("[")) {
                    section = line.trim().toLowerCase(Locale.ROOT);
                } else if (section.equals("[metadata]") && line.startsWith("Code=")) {
                    edition.code = line.substring(5).trim();
                } else if (section.equals("[metadata]") && line.startsWith("Date=")) {
                    edition.date = line.substring(5).trim();
                } else if (section.equals("[cards]")) {
                    Matcher card = EDITION_CARD.matcher(line.trim());
                    if (card.matches()) {
                        edition.cards.putIfAbsent(card.group(2).trim(), card.group(1));
                    }
                }
            }
            return edition;
        }
    }
}
