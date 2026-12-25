package forge.gamemodes.match.premodern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import forge.StaticData;
import forge.ai.premodern.DeckProfile;
import forge.ai.premodern.Registration;
import forge.ai.premodern.SideboardPlan;
import forge.card.CardEdition;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckFormat;
import forge.deck.DeckSection;
import forge.deck.io.DeckSerializer;
import forge.game.GameFormat;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Loads and validates the public v1 declarations after the Forge card database is initialized. */
public final class JsonPremodernCatalog implements PremodernCatalog {
    private static final String MWC = "mono-white-control";
    private static final String GOBLINS = "goblins";
    private static final Set<String> V1_REFERENCES = Set.of(MWC, GOBLINS, "stiflenought", "enchantress",
            "sligh", "landstill", "replenish", "terrageddon", "moneyball-black", "the-rock");
    private static final List<DeckSection> PLAY_SECTIONS = List.of(DeckSection.Main, DeckSection.Sideboard);
    private static final Pattern REFERENCE_CARD = Pattern.compile("([1-9][0-9]*) ([^|]+)\\|([A-Z0-9]+)");

    private final GameFormat format;
    private final Map<String, ProfileData> profiles;

    private JsonPremodernCatalog(GameFormat format, Map<String, ProfileData> profiles) {
        this.format = format;
        this.profiles = Map.copyOf(profiles);
    }

    public static JsonPremodernCatalog load() {
        return load(Path.of(ForgeConstants.RES_DIR, "career", "premodern", "strategy", "v1"));
    }

    /** Loads an independent catalog from a v1 resource directory. */
    public static JsonPremodernCatalog load(Path directory) {
        GameFormat format = FModel.getFormats().get("Premodern");
        require(format != null, "Premodern format is unavailable");
        Data index = Data.read(directory.resolve("index.json"));
        Data policy = Data.read(directory.resolve("policy.json"));
        require(index.number("schema") == 1 && policy.number("schema") == 1 && policy.number("version") == 1
                && index.text("format").equals("Premodern"), "Unsupported Premodern catalog schema or format");
        require(policy.strings("scope").equals(List.of("constructed-local", "ai-vs-ai")),
                "Premodern policy scope");
        List<String> pilots = policy.strings("pilotOrder");
        require(pilots.equals(List.of(MWC, GOBLINS)), "Premodern policy pilotOrder");

        int revision = index.number("revision");
        Map<String, Data> entries = index.object("decks").members();
        require(entries.keySet().containsAll(V1_REFERENCES), "Missing v1 Premodern references");
        Map<String, ProfileData> profiles = new LinkedHashMap<>();
        entries.forEach((id, entry) -> {
            require(id.matches("[a-z0-9-]+"), "Invalid Premodern profile id " + id);
            ProfileData profile = loadProfile(directory, format, entries.keySet(), id, entry,
                    revision, pilots.contains(id));
            profiles.put(id, profile);
        });
        return new JsonPremodernCatalog(format, profiles);
    }

    @Override
    public Deck referenceDeck(String profileId) {
        return new Deck(profile(profileId).reference);
    }

    @Override
    public Registration bind(String profileId, Deck submitted) {
        if (submitted == null) {
            throw new IllegalArgumentException("Premodern " + profileId + " requires a submitted deck");
        }
        ProfileData profile = profile(profileId);
        Deck snapshot = new Deck(submitted);
        CardLists lists = validateDeck(profileId, format, snapshot);
        for (DeckSection section : PLAY_SECTIONS) {
            for (String name : lists.in(section).keySet()) {
                require(profile.registrationLists.in(section).containsKey(name),
                        profileId + " has no variant coverage for " + name + " in " + section);
            }
        }
        validateBinding(profile.profile, profile.primer, lists);
        checkValid(profileId, snapshot);
        return lists.register(profile.profile);
    }

    private ProfileData profile(String id) {
        ProfileData result = id == null ? null : profiles.get(id);
        require(result != null, "Unknown Premodern profile " + id);
        return result;
    }

    private static ProfileData loadProfile(Path directory, GameFormat format, Set<String> ids, String id,
                                           Data entry, int catalogRevision, boolean pilot) {
        int revision = entry.number("revision");
        String digest = entry.text("sha256");
        require(revision <= catalogRevision, id + " revision exceeds the catalog revision");
        require(digest.matches("[0-9a-f]{64}"), id + " invalid reference SHA-256");
        Data primer = Data.read(directory.resolve("primers").resolve(id + ".json"));
        require(primer.text("id").equals(id) && primer.number("revision") == revision, id + " primer id or revision");
        DeckProfile.Status status;
        try {
            status = DeckProfile.Status.valueOf(entry.text("state").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(id + " invalid profile state", ex);
        }
        require(primer.text("role").equals(pilot ? "pilot" : "opponent")
                        && (pilot ? status == DeckProfile.Status.PILOT_CANDIDATE
                                  : status == DeckProfile.Status.OPPONENT_DRAFT),
                id + " primer role or profile state disagrees with the v1 pilot order");
        for (String key : List.of("scope", "keep", "opening", "finish", "weakness")) {
            primer.text(key);
        }
        if (pilot) {
            require(Set.of("PLAY", "DRAW").contains(primer.text("first")), id + " invalid first game preference");
            require(!primer.object("rules").textMap().isEmpty(), id + " primer rules are missing");
            Map<String, String> sources = primer.object("ruleSource").textMap();
            require(!sources.isEmpty() && sources.values().stream().allMatch(
                    Set.of("PRIMER", "PROJECT_POLICY", "FORGE", "ROLE_DERIVED")::contains),
                    id + " invalid rule sources");
        }
        if (!id.equals(MWC)) {
            Data mwc = primer.object("mwcPolicy");
            mwc.text("response");
            mwc.text("caveat");
            primer.text("versusMwc");
        }
        List<String> strategies = pilot ? primer.strings("strategies") : List.of();
        require(!pilot || !strategies.isEmpty(), id + " primer strategies are missing");
        Map<String, String> versus = primer.has("versus") ? primer.object("versus").textMap() : Map.of();
        require(ids.containsAll(versus.keySet()) && (!pilot || !versus.isEmpty()), id + " invalid versus entries");

        Map<String, SideboardPlan> plans = Map.of();
        if (id.equals(MWC)) {
            Map<String, String> goblinRules = primer.object(GOBLINS).textMap();
            require(goblinRules.containsKey("MWC-GOB-001") && "SURVIVE".equals(versus.get(GOBLINS)),
                    id + " missing Goblins mulligan role");
            plans = readPlans(directory, primer.object("binding").text("fixedPlanFile"), id, versus.keySet());
        }
        Map<String, List<String>> mainSignals = primer.object("mainSignals").groups();
        Map<String, List<String>> sideRisks = primer.object("sideRisks").groups();
        require(!mainSignals.isEmpty() && !sideRisks.isEmpty(), id + " missing mainSignals or sideRisks");
        String guide = entry.text("name") + " — " + entry.text("pilot") + "\n"
                + "Deck list: " + link(entry, "list") + "\n"
                + "Guide: " + link(entry, "guide") + "\n\n" + primer.display();
        DeckProfile profile = new DeckProfile(id, revision, status, digest, guide, strategies, versus,
                mainSignals, sideRisks, plans);

        Path listFile = directory.resolve("lists").resolve(id + ".dck");
        Map<DeckSection, Map<Printing, Integer>> requested = readPrintings(listFile);
        Deck deck = DeckSerializer.fromFile(listFile.toFile());
        require(deck != null, id + " missing deck metadata");
        CardLists lists = validateDeck(id, format, deck);
        for (DeckSection section : PLAY_SECTIONS) {
            Map<Printing, Integer> loaded = new HashMap<>();
            deck.get(section).forEach(card -> loaded.merge(
                    new Printing(card.getKey().getName(), card.getKey().getEdition()), card.getValue(), Integer::sum));
            require(loaded.equals(requested.get(section)), id + " changed requested printings in " + section);
        }
        validateBinding(profile, primer, lists);
        checkValid(id, deck);
        require(lists.fingerprint().equals(digest), id + " reference SHA-256 fingerprint mismatch");
        return new ProfileData(profile, primer, deck, lists);
    }

    private static Map<String, SideboardPlan> readPlans(Path directory, String file, String id, Set<String> opponents) {
        require(file.equals(id + ".sideboard.json"), id + " invalid sideboard plan file");
        Map<String, Data> entries = Data.read(directory.resolve(file)).members();
        require(entries.keySet().equals(opponents) && entries.keySet().containsAll(
                V1_REFERENCES.stream().filter(opponent -> !opponent.equals(id)).toList())
                && !entries.containsKey(id), id + " sideboard coverage disagrees with directed matchups");
        Map<String, SideboardPlan> plans = new LinkedHashMap<>();
        entries.forEach((opponent, data) -> {
            require(data.members().keySet().equals(Set.of("in", "out")), data.label + " expected sideboard in and out");
            try {
                plans.put(opponent, new SideboardPlan(data.object("in").quantities(), data.object("out").quantities()));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(id + " sideboard plan against " + opponent + ": " + ex.getMessage(), ex);
            }
        });
        return plans;
    }

    private static void validateBinding(DeckProfile profile, Data primer, CardLists lists) {
        String id = profile.id();
        if (profile.status() == DeckProfile.Status.PILOT_CANDIDATE) {
            Data binding = primer.object("binding");
            Map<String, Integer> minimum = binding.object("mainMin").quantities();
            List<String> signals = binding.strings("needSignals");
            require(!minimum.isEmpty(), id + " missing mainMin core");
            require(!signals.isEmpty() && profile.mainSignals().keySet().containsAll(signals),
                    id + " missing required main signal");
            requireQuantities(lists.main, minimum, id + " mainMin core");
            require(primer.has("boardTags"), id + " missing boardTags");
        }
        requireGroups(lists.main, profile.mainSignals(), id + " mainSignals");
        requireGroups(lists.side, profile.sideRisks(), id + " sideRisks");
        if (primer.has("boardTags")) {
            Data tags = primer.object("boardTags");
            requireGroups(lists.main, tags.object("main").groups(), id + " boardTags main");
            requireGroups(lists.side, tags.object("side").groups(), id + " boardTags side");
            tags.strings("context");
        }
        if (id.equals(GOBLINS)) {
            validateDerivedBoard(primer.object("derivedBoard"), lists);
        }
        profile.plans().forEach((opponent, plan) -> {
            String label = id + " sideboard plan against " + opponent;
            requireQuantities(lists.side, plan.in(), label + " in");
            requireQuantities(lists.main, plan.out(), label + " out");
        });
    }

    private static void validateDerivedBoard(Data board, CardLists lists) {
        require(board.text("source").equals("PROJECT_POLICY"), board.label + " invalid source");
        int minGoblins = board.number("minGoblinsMain");
        int maxSwaps = board.number("maxSwaps");
        require(maxSwaps <= 15, board.label + " maxSwaps exceeds the sideboard");
        for (String section : List.of("answers", "cuts")) {
            Map<String, Integer> pool = section.equals("answers") ? lists.side : lists.main;
            String tags = section.equals("answers") ? "covers" : "keepAgainst";
            Map<String, Integer> counts = new HashMap<>();
            for (Data entry : board.elements(section)) {
                String name = entry.text("card");
                require(counts.putIfAbsent(name, entry.number("limit")) == null && !entry.strings(tags).isEmpty(),
                        entry.label + " invalid role for " + name);
            }
            require(!counts.isEmpty(), board.label + " missing derivedBoard " + section);
            requireQuantities(pool, counts, board.label + " derivedBoard " + section);
        }
        List<String> preserve = board.strings("preserve");
        List<String> goblins = board.strings("goblinNames");
        require(!preserve.isEmpty() && goblins.containsAll(preserve), board.label + " invalid protected Goblins");
        requireGroups(lists.main, Map.of("preserve", preserve, "goblinNames", goblins), board.label);
        int count = goblins.stream().mapToInt(lists.main::get).sum();
        require(count >= minGoblins, board.label + " minimum Goblins in main requires " + minGoblins + ", found " + count);
    }

    private static void requireGroups(Map<String, Integer> counts, Map<String, List<String>> groups, String label) {
        groups.forEach((tag, names) -> names.forEach(name ->
                require(counts.containsKey(name), label + " " + tag + " requires " + name)));
    }

    private static void requireQuantities(Map<String, Integer> counts, Map<String, Integer> required, String label) {
        required.forEach((name, quantity) -> {
            int available = counts.getOrDefault(name, 0);
            require(available >= quantity, label + " requires " + name + " x" + quantity + ", found " + available);
        });
    }

    private static Map<DeckSection, Map<Printing, Integer>> readPrintings(Path path) {
        Map<DeckSection, Map<Printing, Integer>> sections = new EnumMap<>(DeckSection.class);
        try {
            // DeckSerializer can normalize unsupported sections and silently choose another edition.
            // Check the original v1 requests so those fallbacks cannot change a reference.
            List<String> headers = List.of("[metadata]", "[Main]", "[Sideboard]");
            int header = -1;
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                if (line.isBlank()) {
                    continue;
                }
                if (line.startsWith("[")) {
                    header++;
                    require(header < headers.size() && line.equals(headers.get(header)),
                            path + " unexpected deck section " + line);
                    if (header > 0) {
                        sections.put(PLAY_SECTIONS.get(header - 1), new HashMap<>());
                    }
                    continue;
                }
                require(header >= 0, path + " missing deck metadata");
                if (header == 0) {
                    continue;
                }
                Matcher match = REFERENCE_CARD.matcher(line);
                require(match.matches(), path + " invalid card quantity or printing " + line);
                int quantity = Integer.parseInt(match.group(1));
                require(quantity <= 60, path + " invalid card quantity " + line);
                String name = match.group(2);
                String edition = match.group(3);
                StaticData data = StaticData.instance();
                CardEdition set = data.getCardEdition(edition);
                PaperCard resolved = null;
                if (set != null) {
                    resolved = data.getCommonCards().getCardFromSet(name, set, 0, null, false);
                    if (resolved == null) {
                        data.attemptToLoadCard(name, edition);
                        resolved = data.getCommonCards().getCardFromSet(name, set, 0, null, false);
                    }
                }
                require(resolved != null && name.equals(resolved.getName()) && edition.equals(resolved.getEdition()),
                        path + " unknown card or printing " + name + "|" + edition);
                sections.get(PLAY_SECTIONS.get(header - 1)).merge(new Printing(name, edition), quantity, Math::addExact);
            }
            require(sections.keySet().containsAll(PLAY_SECTIONS), path + " missing Main or Sideboard");
            return sections;
        } catch (IOException | ArithmeticException | NumberFormatException ex) {
            throw new IllegalArgumentException("Premodern deck list " + path, ex);
        }
    }

    private static CardLists validateDeck(String id, GameFormat format, Deck deck) {
        for (Map.Entry<DeckSection, CardPool> section : deck) {
            require(PLAY_SECTIONS.contains(section.getKey()) || section.getValue().isEmpty(),
                    id + " illegal deck section " + section.getKey());
        }
        Map<String, Integer> main = counts(id, deck.getMain());
        Map<String, Integer> side = counts(id, deck.get(DeckSection.Sideboard));
        require(main.values().stream().mapToLong(Integer::longValue).sum() == 60
                        && side.values().stream().mapToLong(Integer::longValue).sum() == 15,
                id + " requires exactly 60 Main and 15 Sideboard cards");
        String problem = DeckFormat.Constructed.getDeckConformanceProblem(deck);
        require(problem == null, id + " Constructed: " + problem);
        if (!format.isDeckLegal(deck)) {
            throw new IllegalArgumentException(id + " Premodern: " + format.getDeckConformanceProblem(deck));
        }
        return new CardLists(main, side);
    }

    private static Map<String, Integer> counts(String id, CardPool pool) {
        Map<String, Integer> counts = new TreeMap<>();
        if (pool == null) {
            return counts;
        }
        for (Map.Entry<PaperCard, Integer> entry : pool) {
            PaperCard card = entry.getKey();
            String name = card.getName();
            require(entry.getValue() > 0 && entry.getValue() <= 60, id + " invalid quantity for " + name);
            require(card.getRules() != null && !card.getRules().isUnsupported(), id + " unsupported card " + name);
            StaticData data = StaticData.instance();
            CardEdition edition = data.getCardEdition(card.getEdition());
            PaperCard known = data.getCommonCards().getCardFromSet(name, edition, card.getArtIndex(),
                    card.getCollectorNumber(), card.isFoil());
            require(known != null && known.getName().equals(name) && known.getEdition().equals(card.getEdition()),
                    id + " unknown card or printing " + name + "|" + card.getEdition());
            counts.merge(name, entry.getValue(), Integer::sum);
        }
        return counts;
    }

    private static void checkValid(String id, Deck snapshot) {
        require(snapshot.getValid().getRight().isEmpty(), id + " unsupported cards in deck");
    }

    private static String link(Data metadata, String key) {
        String value = metadata.text(key);
        URI uri = URI.create(value);
        require("https".equals(uri.getScheme()) && uri.getHost() != null, metadata.label + " invalid " + key + " URL");
        return value;
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }

    private record ProfileData(DeckProfile profile, Data primer, Deck reference, CardLists registrationLists) {}

    private record Printing(String name, String edition) {}

    private record CardLists(Map<String, Integer> main, Map<String, Integer> side) {
        Map<String, Integer> in(DeckSection section) {
            return section == DeckSection.Main ? main : side;
        }

        String fingerprint() {
            StringBuilder canonical = new StringBuilder();
            for (DeckSection section : PLAY_SECTIONS) {
                canonical.append('[').append(section).append("]\n");
                in(section).forEach((name, count) -> canonical.append(count).append(' ').append(name).append('\n'));
            }
            try {
                byte[] bytes = canonical.toString().getBytes(StandardCharsets.UTF_8);
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("SHA-256 is unavailable", ex);
            }
        }

        Registration register(DeckProfile profile) {
            return new Registration(profile, main, side, fingerprint());
        }
    }

    private record Data(JsonElement value, String label) {
        static Data read(Path path) {
            try (JsonReader reader = new JsonReader(Files.newBufferedReader(path, StandardCharsets.UTF_8))) {
                reader.setStrictness(Strictness.STRICT);
                JsonElement value = readValue(reader);
                require(reader.peek() == JsonToken.END_DOCUMENT && value.isJsonObject(), path + " expected one JSON object");
                return new Data(value, path.getFileName().toString());
            } catch (IOException | IllegalStateException | IllegalArgumentException ex) {
                throw new IllegalArgumentException("Premodern resource " + path + ": " + ex.getMessage(), ex);
            }
        }

        private static JsonElement readValue(JsonReader reader) throws IOException {
            return switch (reader.peek()) {
                case BEGIN_OBJECT -> {
                    JsonObject object = new JsonObject();
                    reader.beginObject();
                    while (reader.hasNext()) {
                        String key = reader.nextName();
                        require(!object.has(key), "duplicate JSON key " + reader.getPath());
                        object.add(key, readValue(reader));
                    }
                    reader.endObject();
                    yield object;
                }
                case BEGIN_ARRAY -> {
                    JsonArray array = new JsonArray();
                    reader.beginArray();
                    while (reader.hasNext()) {
                        array.add(readValue(reader));
                    }
                    reader.endArray();
                    yield array;
                }
                case STRING -> new JsonPrimitive(reader.nextString());
                case NUMBER -> new JsonPrimitive(new BigDecimal(reader.nextString()));
                case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
                case NULL -> {
                    reader.nextNull();
                    yield JsonNull.INSTANCE;
                }
                default -> throw new IllegalArgumentException("invalid JSON at " + reader.getPath());
            };
        }

        boolean has(String key) {
            require(value.isJsonObject(), label + " expected an object");
            return value.getAsJsonObject().has(key);
        }

        Data field(String key) {
            require(has(key), label + " missing " + key);
            return new Data(value.getAsJsonObject().get(key), label + "." + key);
        }

        Data object(String key) {
            Data field = field(key);
            require(field.value.isJsonObject(), field.label + " expected an object");
            return field;
        }

        Map<String, Data> members() {
            require(value.isJsonObject(), label + " expected an object");
            Map<String, Data> fields = new LinkedHashMap<>();
            value.getAsJsonObject().keySet().forEach(key -> fields.put(key, field(key)));
            return fields;
        }

        String text(String key) {
            return field(key).text();
        }

        String text() {
            require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && !value.getAsString().isBlank(),
                    label + " expected nonempty text");
            return value.getAsString();
        }

        int number(String key) {
            return field(key).number();
        }

        int number() {
            require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), label + " expected a positive integer");
            try {
                int number = value.getAsBigDecimal().intValueExact();
                require(number > 0, label + " expected a positive integer");
                return number;
            } catch (ArithmeticException ex) {
                throw new IllegalArgumentException(label + " expected a positive integer", ex);
            }
        }

        List<Data> elements(String key) {
            return field(key).elements();
        }

        List<Data> elements() {
            require(value.isJsonArray(), label + " expected an array");
            List<Data> elements = new ArrayList<>();
            for (JsonElement element : value.getAsJsonArray()) {
                elements.add(new Data(element, label + "[" + elements.size() + "]"));
            }
            return elements;
        }

        List<String> strings(String key) {
            return field(key).strings();
        }

        List<String> strings() {
            List<String> strings = elements().stream().map(Data::text).toList();
            require(strings.stream().distinct().count() == strings.size(), label + " repeated value");
            return strings;
        }

        Map<String, String> textMap() {
            Map<String, String> texts = new LinkedHashMap<>();
            members().forEach((key, data) -> texts.put(key, data.text()));
            return texts;
        }

        Map<String, Integer> quantities() {
            Map<String, Integer> quantities = new LinkedHashMap<>();
            members().forEach((key, data) -> quantities.put(key, data.number()));
            return quantities;
        }

        Map<String, List<String>> groups() {
            Map<String, List<String>> groups = new LinkedHashMap<>();
            members().forEach((key, data) -> {
                List<String> names = data.strings();
                require(!key.isBlank() && !names.isEmpty(), data.label + " empty signal or role");
                groups.put(key, names);
            });
            return groups;
        }

        String display() {
            StringBuilder guide = new StringBuilder();
            display(guide, value, "");
            return guide.toString();
        }

        private static void display(StringBuilder guide, JsonElement value, String indent) {
            if (value.isJsonObject()) {
                value.getAsJsonObject().entrySet().forEach(entry -> {
                    guide.append(indent).append(entry.getKey());
                    if (entry.getValue().isJsonPrimitive()) {
                        guide.append(" — ").append(entry.getValue().getAsString()).append('\n');
                    } else {
                        guide.append('\n');
                        display(guide, entry.getValue(), indent + "  ");
                    }
                });
            } else if (value.isJsonArray()) {
                value.getAsJsonArray().forEach(element -> display(guide, element, indent));
            } else {
                guide.append(indent).append(value.isJsonNull() ? "null" : value.getAsString()).append('\n');
            }
        }
    }
}
