package forge.deck;

import java.util.Set;

import forge.ai.AITest;
import forge.item.PaperCard;
import forge.model.FModel;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

/**
 * An Adventure plane (Dominaria) replaces the global Commander legality with its own pool and commanders.
 */
public class CommanderPoolOverrideTest extends AITest {
    private static final Set<String> POOL = Set.of("Black Lotus", "Squee, Goblin Nabob", "Kaysa", "Mountain");

    private PaperCard card(String name) {
        PaperCard pc = FModel.getMagicDb().getCommonCards().getCard(name);
        assertNotNull(pc, name);
        return pc;
    }

    @AfterMethod
    public void clearOverride() {
        DeckFormat.setCommanderPoolOverride(null, null);
    }

    @Test
    public void globalBanlistAppliesWithoutOverride() {
        assertFalse(DeckFormat.Commander.isLegalCard(card("Black Lotus")));
        assertTrue(DeckFormat.Commander.isLegalCommander(card("Kaysa").getRules()));
    }

    @Test
    public void overrideReplacesPoolAndCommanders() {
        DeckFormat.setCommanderPoolOverride(pc -> POOL.contains(pc.getName()), Set.of("Squee, Goblin Nabob"));

        assertTrue(DeckFormat.Commander.isLegalCard(card("Black Lotus")));
        assertFalse(DeckFormat.Commander.isLegalCard(card("Sol Ring")));
        assertTrue(DeckFormat.Commander.isLegalCommander(card("Squee, Goblin Nabob").getRules()));
        assertFalse(DeckFormat.Commander.isLegalCommander(card("Kaysa").getRules()), "legal but not supported");
    }

    @Test
    public void conformanceListsCardsOutsideThePool() {
        DeckFormat.setCommanderPoolOverride(pc -> POOL.contains(pc.getName()), Set.of("Squee, Goblin Nabob"));
        Deck deck = new Deck();
        deck.getOrCreate(DeckSection.Commander).add(card("Squee, Goblin Nabob"));
        deck.getMain().add(card("Black Lotus"));
        deck.getMain().add(card("Mountain"), 97);
        deck.getMain().add(card("Sol Ring"));

        String problem = DeckFormat.Commander.getDeckConformanceProblem(deck);
        assertNotNull(problem);
        assertTrue(problem.contains("Sol Ring"), problem);
        assertFalse(problem.contains("Black Lotus"), problem);

        deck.getMain().remove(card("Sol Ring"));
        deck.getMain().add(card("Mountain"));
        assertEquals(DeckFormat.Commander.getDeckConformanceProblem(deck), null);
    }
}
