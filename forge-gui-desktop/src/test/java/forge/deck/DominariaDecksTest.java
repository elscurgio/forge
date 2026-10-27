package forge.deck;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import forge.ai.AITest;
import forge.card.ColorSet;
import forge.deck.io.DeckSerializer;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;
import forge.util.FileUtil;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Every deck of the Dominaria adventure plane (enemies and starters) is a legal
 * Alpha–Scourge Commander deck according to Forge itself.
 */
public class DominariaDecksTest extends AITest {
    @Test
    public void allPlaneDecksAreLegal() {
        final String plane = ForgeConstants.ADVENTURE_DIR + "Dominaria/";
        JsonObject config = JsonParser.parseString(FileUtil.readFileToString(plane + "config.json")).getAsJsonObject();
        Set<String> editions = names(config.getAsJsonArray("allowedEditions"));
        Set<String> restricted = names(config.getAsJsonArray("restrictedCards"));
        Set<String> commanders = names(config.getAsJsonArray("supportedCommanders"));

        List<File> files = new ArrayList<>();
        for (String dir : new String[]{"decks/enemies", "decks/starter/commanderprecon"})
            files.addAll(Arrays.asList(new File(plane + dir).listFiles((d, n) -> n.endsWith(".dck"))));
        assertEquals(files.size(), 161);

        List<String> problems = new ArrayList<>();
        for (File file : files) {
            Deck deck = DeckSerializer.fromFile(file);
            CardPool cmd = deck.get(DeckSection.Commander);
            if (cmd == null || cmd.countAll() != 1) {
                problems.add(file.getName() + ": no single commander");
                continue;
            }
            PaperCard commander = cmd.get(0);
            if (!commanders.contains(commander.getName()))
                problems.add(file.getName() + ": unsupported commander " + commander.getName());
            ColorSet identity = commander.getRules().getColorIdentity();
            int total = 0;
            for (Map.Entry<PaperCard, Integer> e : deck.getAllCardsInASinglePool()) {
                PaperCard pc = e.getKey();
                total += e.getValue();
                if (!editions.contains(pc.getEdition()))
                    problems.add(file.getName() + ": " + pc.getName() + " printed in " + pc.getEdition());
                if (restricted.contains(pc.getName()))
                    problems.add(file.getName() + ": restricted " + pc.getName());
                if (!identity.containsAllColorsFrom(pc.getRules().getColorIdentity().getColor()))
                    problems.add(file.getName() + ": " + pc.getName() + " outside the color identity");
                if (e.getValue() > 1 && !pc.getRules().getType().isBasicLand())
                    problems.add(file.getName() + ": " + e.getValue() + " copies of " + pc.getName());
            }
            if (total != 100)
                problems.add(file.getName() + ": " + total + " cards");
        }
        assertTrue(problems.isEmpty(), problems.size() + " problems:\n" + String.join("\n", problems));
    }

    /** Every enemy plays an existing plane deck, and beating it always gives that deck's commander. */
    @Test
    public void enemiesPlayPlaneDecksAndGiveTheirCommander() {
        final String plane = ForgeConstants.ADVENTURE_DIR + "Dominaria/";
        JsonArray enemies = JsonParser.parseString(FileUtil.readFileToString(plane + "world/enemies.json")).getAsJsonArray();
        List<String> problems = new ArrayList<>();
        for (JsonElement el : enemies) {
            JsonObject enemy = el.getAsJsonObject();
            String name = enemy.get("name").getAsString();
            if (enemy.has("copyPlayerDeck") && enemy.get("copyPlayerDeck").getAsBoolean())
                continue;
            String path = enemy.getAsJsonArray("deck").get(0).getAsString();
            if (!path.startsWith("decks/enemies/") || !new File(plane + path).exists()) {
                problems.add(name + ": deck " + path);
                continue;
            }
            String commander = DeckSerializer.fromFile(new File(plane + path)).get(DeckSection.Commander).get(0).getName();
            boolean givesCommander = false;
            for (JsonElement r : enemy.getAsJsonArray("rewards")) {
                JsonObject reward = r.getAsJsonObject();
                givesCommander |= "card".equals(reward.get("type").getAsString()) && reward.has("cardName")
                        && commander.equals(reward.get("cardName").getAsString()) && !reward.has("probability");
            }
            if (!givesCommander)
                problems.add(name + ": no guaranteed " + commander + " reward");
        }
        assertTrue(problems.isEmpty(), problems.size() + " problems:\n" + String.join("\n", problems));
    }

    /** Start items and enemy item rewards name existing items; no shop is left without rewards. */
    @Test
    public void itemsExistAndShopsAreStocked() {
        final String plane = ForgeConstants.ADVENTURE_DIR + "Dominaria/";
        Set<String> items = new HashSet<>();
        for (JsonElement el : JsonParser.parseString(FileUtil.readFileToString(plane + "world/items.json")).getAsJsonArray())
            items.add(el.getAsJsonObject().get("name").getAsString());
        List<String> problems = new ArrayList<>();
        JsonObject config = JsonParser.parseString(FileUtil.readFileToString(plane + "config.json")).getAsJsonObject();
        for (JsonElement d : config.getAsJsonArray("difficulties"))
            for (String item : names(d.getAsJsonObject().getAsJsonArray("startItems")))
                if (!items.contains(item))
                    problems.add("start item " + item);
        for (JsonElement el : JsonParser.parseString(FileUtil.readFileToString(plane + "world/enemies.json")).getAsJsonArray())
            for (JsonElement r : el.getAsJsonObject().getAsJsonArray("rewards")) {
                JsonObject reward = r.getAsJsonObject();
                if (reward.has("itemName") && !items.contains(reward.get("itemName").getAsString()))
                    problems.add(el.getAsJsonObject().get("name").getAsString() + ": item " + reward.get("itemName").getAsString());
            }
        for (JsonElement el : JsonParser.parseString(FileUtil.readFileToString(plane + "world/shops.json")).getAsJsonArray())
            if (el.getAsJsonObject().getAsJsonArray("rewards").isEmpty())
                problems.add("empty shop " + el.getAsJsonObject().get("name").getAsString());
        assertTrue(problems.isEmpty(), problems.size() + " problems:\n" + String.join("\n", problems));
    }

    private static Set<String> names(JsonArray array) {
        Set<String> out = new HashSet<>();
        for (JsonElement e : array)
            out.add(e.getAsString());
        return out;
    }
}
