package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Premodern lands the AI plays when it is the only land in hand, and keeps (the sacrifice lands, the depletion lands). */
public class LandsAiTest extends PremodernAiTest {

    @DataProvider(name = "lands")
    public static Object[][] lands() {
        return new Object[][] {
            {"Dwarven Ruins", "Mountain"}, {"Ebon Stronghold", "Swamp"}, {"Havenwood Battleground", "Forest"},
            {"Ruins of Trokair", "Plains"}, {"Svyelunite Temple", "Island"},
            {"Peat Bog", "Swamp"}, {"Sandstone Needle", "Mountain"}, {"Saprazzan Skerry", "Island"},
            {"Rhystic Cave", "Forest"}, {"Cabal Coffers", "Swamp"},
        };
    }

    /** The AI's main phase with three basics in play, {@code land} and a four-mana creature in hand. */
    private Game turnWith(String land, String basic) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(basic, 3, ai);
        addCardToZone(land, ai, ZoneType.Hand);
        addCardToZone("Hill Giant", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    @Test(dataProvider = "lands")
    public void testAiPlaysTheLandAndKeepsIt(String land, String basic) {
        Game game = turnWith(land, basic);
        Round round = record(game, land);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(land + " played", 1, round.played);
        AssertJUnit.assertEquals(land + " kept", 1, countCardsWithName(game, land, ZoneType.Battlefield));
    }
}
