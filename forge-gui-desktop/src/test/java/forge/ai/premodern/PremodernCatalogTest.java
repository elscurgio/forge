package forge.ai.premodern;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import forge.StaticData;
import forge.ai.AITest;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.gamemodes.match.premodern.JsonPremodernCatalog;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class PremodernCatalogTest extends AITest {
    private static final String MWC = "mono-white-control";
    private static final String GOBLINS = "goblins";
    private JsonPremodernCatalog catalog;

    private JsonPremodernCatalog catalog() {
        if (catalog == null) {
            catalog = JsonPremodernCatalog.load();
        }
        return catalog;
    }

    @Test
    public void tenRealReferencesHaveTheirAuditedFingerprintsAndStatuses() {
        Map<String, String> digests = Map.of(
                MWC, "3276cd9788528fe10539d0ad4484398a532e4a254fdd6c28e376931e492e26fb",
                GOBLINS, "a17bdcc0a86fee38622ec20822dbb24f22a5e951142c74454cd03b132084ddca",
                "stiflenought", "815be413d60b6a8318c950cedc87c6727cf9e19ae4475a8905aa5ef8c7bfb95d",
                "enchantress", "a9676dd7d031fe305e75f16701633bdfbd2f6ff5839b9711b3a96af6f8cf33a9",
                "sligh", "206472efa8265d93b025a7939be962091809c3af2a0d967a1d6122d3c6bffda1",
                "landstill", "4cfdc7951ebe88452ecc787896a091d5b10f26b34fe04ff3ce385f595d81d2f0",
                "replenish", "068509dd7db31ec77b3db5d2c481cd488ce0062767f308f457eb4c2db671c4e2",
                "terrageddon", "d3bf7ffd246a0a0558001123256fb466ea333bf4f2f41760821431453bc07f27",
                "moneyball-black", "eafbd91b0a97bf1e3a71e9b47468ffff7378a1039e80f807630f0e3f27e765d2",
                "the-rock", "7db9a8406487c1cf623c9e4c432708286f0308f8225f404e0dc8c1e67c6fb7ad");
        digests.forEach((id, digest) -> {
            Registration registration = reference(id);
            DeckProfile profile = registration.profile();
            boolean candidate = id.equals(MWC) || id.equals(GOBLINS);
            assertEquals(profile.id(), id);
            assertEquals(profile.revision(), candidate ? 2 : 1, id);
            assertEquals(profile.status(), candidate ? DeckProfile.Status.PILOT_CANDIDATE
                    : DeckProfile.Status.OPPONENT_DRAFT, id);
            assertEquals(profile.referenceSha256(), digest, id);
            assertEquals(registration.sha256(), digest, id);
            assertEquals(registration.main().values().stream().mapToInt(Integer::intValue).sum(), 60, id);
            assertEquals(registration.sideboard().values().stream().mapToInt(Integer::intValue).sum(), 15, id);
            assertFalse(profile.mainSignals().isEmpty(), id);
            assertFalse(profile.sideRisks().isEmpty(), id);
        });
        assertEquals(reference(MWC).profile().plans().keySet(),
                Set.of(GOBLINS, "stiflenought", "enchantress", "sligh", "landstill", "replenish",
                        "terrageddon", "moneyball-black", "the-rock"));
        assertTrue(reference(GOBLINS).profile().plans().isEmpty(), "An opposite plan must never be inferred");
    }

    @Test
    public void g01DeclaredGoblinsSetsMwcRoleBeforeAnyObservationInBothOrders() throws IOException {
        Registration white = reference(MWC);
        Registration goblins = reference(GOBLINS);
        for (SeatContext.Seat seat : SeatContext.Seat.values()) {
            SeatContext whiteView = new SeatContext(seat, white, goblins, 1, List.of());
            assertEquals(whiteView.initialRole().orElseThrow(), "SURVIVE");
            assertTrue(whiteView.own().profile().strategies().contains("TAX"));
            assertTrue(whiteView.opponent().profile().mainSignals().get("CONNECT").contains("Goblin Lackey"));
            assertTrue(whiteView.opponent().profile().sideRisks().get("WHITE_SWEEP").contains("Anarchy"));
            SeatContext goblinsView = new SeatContext(seat, goblins, white, 1, List.of());
            assertEquals(goblinsView.initialRole().orElseThrow(), "PRESSURE_THEN_RELOAD");
        }
        assertEquals(white.profile().plans().get(GOBLINS).out().get("Armageddon"), Integer.valueOf(2));
        for (String id : List.of(MWC, GOBLINS, "sligh")) {
            JsonElement primer = JsonParser.parseString(Files.readString(resources().resolve("primers").resolve(id + ".json")));
            assertGuideContainsPrimer(reference(id).profile().primer(), primer);
        }
    }

    @Test
    public void c02AlternatePlainsPrintingKeepsFingerprintAndPhysicalCards() {
        Deck deck = catalog().referenceDeck(MWC);
        PaperCard alternate = card("Plains", "4ED");
        assertNotEquals(alternate, inMain(deck, "Plains"));
        replace(deck, "Plains", alternate, 1);

        Registration changed = catalog().bind(MWC, deck);
        assertEquals(changed.sha256(), reference(MWC).sha256());
        assertEquals(changed.main(), reference(MWC).main());
        assertEquals(deck.getMain().count(alternate), 1);
        assertEquals(catalog().referenceDeck(MWC).getMain().count(alternate), 0);
        assertEquals(catalog().referenceDeck(MWC).getMain().count(card("Plains", "ONS")), 11);
    }

    @Test
    public void c02CoveredVariantPublishesTheSubmittedListAndFreezesIt() {
        Deck deck = catalog().referenceDeck(MWC);
        // PremodernSmokeTest already exercises the City of Traitors play.
        PaperCard city = inMain(deck, "City of Traitors");
        replace(deck, "Plains", city, 1);
        Registration changed = catalog().bind(MWC, deck);
        assertNotEquals(changed.sha256(), changed.profile().referenceSha256());
        assertEquals(changed.profile().referenceSha256(), reference(MWC).sha256());
        assertEquals(changed.main().get("Plains"), Integer.valueOf(10));
        assertEquals(changed.main().get("City of Traitors"), Integer.valueOf(3));
        assertEquals(changed.sideboard(), reference(MWC).sideboard());
        assertEquals(catalog().bind(MWC, new Deck(deck)).sha256(), changed.sha256());
        assertTrue(deck.getMain().remove(city));
        assertEquals(changed.main().get("City of Traitors"), Integer.valueOf(3));
        assertThrows(UnsupportedOperationException.class, () -> changed.main().put("Plains", 11));
    }

    @Test
    public void c03MissingArmageddonFailsCoreAndOneCopyFailsDirectedSwap() {
        Deck noArmageddon = catalog().referenceDeck(MWC);
        replace(noArmageddon, "Armageddon", inMain(noArmageddon, "Plains"), 3);
        assertRejected(noArmageddon, "mainMin", "Armageddon x1", "found 0");

        Deck oneArmageddon = catalog().referenceDeck(MWC);
        replace(oneArmageddon, "Armageddon", inMain(oneArmageddon, "Plains"), 2);
        assertRejected(oneArmageddon, "goblins", "out", "Armageddon x2", "found 1");
        assertEquals(oneArmageddon.getMain().countByName("Armageddon"), 1);
        assertEquals(reference(MWC).main().get("Armageddon"), Integer.valueOf(3));
    }

    @Test
    public void rejectsIllegalOrUncoveredSubmissionsBeforePublishing() {
        Deck deck = catalog().referenceDeck(MWC);
        replace(deck, "Plains", card("Armageddon", "6ED"), 2);
        assertRejected(deck, "Constructed", "copies", "Armageddon");

        Deck banned = catalog().referenceDeck(MWC);
        replace(banned, "Plains", card("Land Tax", "4ED"), 1);
        assertRejected(banned, "Premodern", "Land Tax");

        Deck untested = catalog().referenceDeck(MWC);
        replace(untested, "Plains", card("Disenchant", "4ED"), 1);
        assertTrue(FModel.getFormats().get("Premodern").isDeckLegal(untested));
        assertRejected(untested, "variant coverage", "Disenchant");

        Deck noSignal = catalog().referenceDeck(MWC);
        replace(noSignal, "Cursed Scroll", inMain(noSignal, "Plains"), 3);
        assertRejected(noSignal, "mainSignals", "Cursed Scroll");

        Deck unsupported = catalog().referenceDeck(MWC);
        PaperCard notInForge = StaticData.instance().getCommonCards().createUnsupportedCard("Premodern Test Missing Card");
        replace(unsupported, "Plains", notInForge, 1);
        assertRejected(unsupported, "unsupported card", "Premodern Test Missing Card");
        assertEquals(unsupported.getMain().count(notInForge), 1);

        Deck shortSide = catalog().referenceDeck(MWC);
        shortSide.putSection(DeckSection.Sideboard, new CardPool());
        assertRejected(shortSide, "60 Main", "15 Sideboard");
    }

    @DataProvider
    public Object[][] badResources() {
        return new Object[][] {
                {"primers/mono-white-control.json", null, null, "mono-white-control.json"},
                {"index.json", "3276cd9788528fe1", "4276cd9788528fe1", "reference SHA-256 fingerprint mismatch"},
                {"primers/mono-white-control.json", "\"revision\": 2", "\"revision\": 1", "primer id or revision"},
                {"index.json", "\"state\": \"opponent_draft\"", "\"state\": \"validated\"", "pilot order"},
                {"primers/mono-white-control.json", "\"keep\": \"", "\"keep\": \"\", \"keep\": \"", "duplicate JSON key"},
                {"primers/goblins.json", "\"Goblin Piledriver\"", "\"Hill Giant\"", "mainSignals"},
                {"mono-white-control.sideboard.json", "\"Armageddon\": 2", "\"Armageddon\": 2.5", "positive integer"},
                {"mono-white-control.sideboard.json", "\"Armageddon\": 2", "\"Armageddon\": 4", "sideboard plan against goblins"},
                {"lists/mono-white-control.dck", "Plains|ONS", "Plains|BAD", "unknown card or printing"},
                {"policy.json", "\"schema\": 1", "\"schema\": 1,", "policy.json"}
        };
    }

    @Test(dataProvider = "badResources")
    public void c05MalformedResourcesFailAtCatalogLoad(String file, String oldValue, String newValue, String diagnostic)
            throws IOException {
        Path directory = Files.createTempDirectory("premodern-catalog-");
        try {
            Path source = resources();
            try (var paths = Files.walk(source)) {
                for (Path path : paths.toList()) {
                    Path target = directory.resolve(source.relativize(path));
                    if (Files.isDirectory(path)) {
                        Files.createDirectories(target);
                    } else {
                        Files.copy(path, target);
                    }
                }
            }
            Path target = directory.resolve(file);
            if (oldValue == null) {
                Files.delete(target);
            } else {
                String original = Files.readString(target);
                assertTrue(original.contains(oldValue), file);
                Files.writeString(target, original.replace(oldValue, newValue));
            }
            IllegalArgumentException failure = expectThrows(IllegalArgumentException.class,
                    () -> JsonPremodernCatalog.load(directory));
            assertTrue(failure.getMessage().contains(diagnostic), failure.getMessage());
        } finally {
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private Registration reference(String id) {
        return catalog().bind(id, catalog().referenceDeck(id));
    }

    private void assertRejected(Deck deck, String... messages) {
        IllegalArgumentException failure = expectThrows(IllegalArgumentException.class, () -> catalog().bind(MWC, deck));
        for (String message : messages) {
            assertTrue(failure.getMessage().contains(message), failure.getMessage());
        }
    }

    private static void assertGuideContainsPrimer(String guide, JsonElement data) {
        if (data.isJsonObject()) {
            data.getAsJsonObject().entrySet().forEach(entry -> {
                assertTrue(guide.contains(entry.getKey()), entry.getKey());
                assertGuideContainsPrimer(guide, entry.getValue());
            });
        } else if (data.isJsonArray()) {
            data.getAsJsonArray().forEach(element -> assertGuideContainsPrimer(guide, element));
        } else {
            assertTrue(guide.contains(data.getAsString()), data.getAsString());
        }
    }

    private static void replace(Deck deck, String removed, PaperCard added, int amount) {
        PaperCard outgoing = inMain(deck, removed);
        assertTrue(deck.getMain().count(outgoing) >= amount);
        assertTrue(deck.getMain().remove(outgoing, amount));
        deck.getMain().add(added, amount);
    }

    private static PaperCard inMain(Deck deck, String name) {
        return deck.getMain().toFlatList().stream().filter(card -> name.equals(card.getName())).findFirst().orElseThrow();
    }

    private static PaperCard card(String name, String edition) {
        PaperCard card = StaticData.instance().getCommonCards().getCard(name, edition);
        assertNotNull(card, name);
        assertEquals(card.getEdition(), edition, name);
        return card;
    }

    private static Path resources() {
        return Path.of(ForgeConstants.RES_DIR, "career", "premodern", "strategy", "v1");
    }
}
