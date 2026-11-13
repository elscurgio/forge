package forge.deck;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import forge.ai.AITest;
import forge.deck.io.DeckSerializer;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

/**
 * The three strategy-guide decks (Faeries 2008, Dragonstorm 2006, Scryb & Force 2007) load with every card
 * resolved and with the sizes of the historical lists.
 */
public class StrategyDecksLoadTest extends AITest {
    /** Not a constant: ForgeConstants needs the test GUI interface that AITest sets up first. */
    private static String dir() {
        return ForgeConstants.RES_DIR + "career/standard-2006-2008/decks/";
    }

    private static Deck load(String file) {
        Deck deck = DeckSerializer.fromFile(new File(dir() + file));
        assertNotNull(deck, file);
        return deck;
    }

    private static void check(String file, int main, int side) {
        Deck deck = load(file);
        assertEquals(deck.getMain().countAll(), main, file + " main");
        assertEquals(deck.get(DeckSection.Sideboard).countAll(), side, file + " sideboard");
        List<String> problems = new ArrayList<>();
        for (Map.Entry<PaperCard, Integer> e : deck.getAllCardsInASinglePool()) {
            PaperCard pc = e.getKey();
            if (pc.getRules() == null)
                problems.add(pc.getName());
            if (e.getValue() > 4 && !pc.getRules().getType().isBasicLand())
                problems.add(e.getValue() + " copies of " + pc.getName());
        }
        assertTrue(problems.isEmpty(), file + ": " + problems);
    }

    @Test
    public void faeries2008() {
        check("Faeries_PV_Hollywood_2008.dck", 60, 15);
    }

    @Test
    public void dragonstorm2006() {
        check("Dragonstorm_Mihara_Worlds_2006.dck", 60, 15);
    }

    /** The guide's list has 61 main-deck cards and keeps them as they are. */
    @Test
    public void scrybAndForce2007() {
        check("Scryb_and_Force_Oberbek_GP_Krakow_2007.dck", 61, 15);
    }
}
