package forge.ai.premodern;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** The "lace" color changers use AILogic$ ColorTrick: they save a creature from a spell that targets by color. */
public class ColorChangeAiTest extends PremodernAiTest {

    @DataProvider(name = "laces")
    public static Object[][] laces() {
        return new Object[][] {{"Purelace", "Plains"}, {"Thoughtlace", "Island"}, {"Deathlace", "Swamp"},
            {"Chaoslace", "Mountain"}, {"Prismatic Lace", "Island"}};
    }

    @Test(dataProvider = "laces")
    public void testSavesTheBearsFromSlay(String lace, String land) {
        assertSaves(lace, land, "Grizzly Bears", "Slay");
    }

    @Test
    public void testLifelaceSavesAFlyerFromWallop() {
        assertSaves("Lifelace", "Forest", "Wind Drake", "Wallop");
    }

    private void assertSaves(String lace, String land, String creature, String removal) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards(land, 3, ai);
        addCardToZone(lace, ai, ZoneType.Hand);
        Card bears = addCard(creature, ai);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        Card slay = addCardToZone(removal, opponent, ZoneType.Hand);
        SpellAbility sa = slay.getFirstSpellAbility();
        sa.setActivatingPlayer(opponent);
        sa.getTargets().add(bears);
        game.getStackZone().add(slay);
        game.getStack().add(sa);
        Round round = record(game, lace);

        playUntilStackClear(game);

        AssertJUnit.assertEquals(lace + " cast", 1, round.cast);
        AssertJUnit.assertEquals(creature + " lives", 1, countCardsWithName(game, creature));
    }

    @Test
    public void testNotCastWithoutAThreat() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Plains", 3, ai);
        addCardToZone("Purelace", ai, ZoneType.Hand);
        addCard("Grizzly Bears", ai);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        Round round = record(game, "Purelace");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.cast);
    }
}
