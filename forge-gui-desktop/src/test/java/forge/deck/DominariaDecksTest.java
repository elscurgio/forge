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

    private static Set<String> names(JsonArray array) {
        Set<String> out = new HashSet<>();
        for (JsonElement e : array)
            out.add(e.getAsString());
        return out;
    }
}
