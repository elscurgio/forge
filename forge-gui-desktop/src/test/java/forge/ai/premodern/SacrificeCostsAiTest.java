package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** For a minor effect the AI sacrifices only spare permanents (SAC_ONLY_SPARE_FOR_MINOR_EFFECTS). */
public class SacrificeCostsAiTest extends PremodernAiTest {

    /** The AI's main phase with the card on its battlefield, {@code lands} basics, Grizzly Bears and a Hill Giant in hand. */
    private Game board(String name, String land, int lands) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(land, lands, ai);
        addCard(name, ai).setSickness(false);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCardToZone("Hill Giant", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private int permanents(Game game) {
        return game.getPlayers().get(1).getCardsIn(ZoneType.Battlefield).size();
    }

    @Test
    public void testClawsOfGixKeepsCreaturesAndLands() {
        Game game = board("Claws of Gix", "Plains", 6);
        Round round = record(game, "Claws of Gix");

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);

        AssertJUnit.assertEquals(0, round.activated);
        AssertJUnit.assertEquals(8, permanents(game));
    }

    @Test
    public void testMireShadeKeepsItsSwamps() {
        Game game = board("Mire Shade", "Swamp", 6);
        Round round = record(game, "Mire Shade");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testMireShadeEatsSwampsWhenFlooded() {
        Game game = board("Mire Shade", "Swamp", 10);
        Round round = record(game, "Mire Shade");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("grows on spare Swamps", round.activated >= 1);
        AssertJUnit.assertTrue("keeps seven lands", game.getPlayers().get(1).getLandsInPlay().size() >= 7);
    }

    @Test
    public void testInfernalTributeKeepsItsLands() {
        Game game = board("Infernal Tribute", "Swamp", 6);
        Round round = record(game, "Infernal Tribute");

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);

        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testCoralReefKeepsItsIslands() {
        Game game = board("Coral Reef", "Island", 6);
        Round round = record(game, "Coral Reef");

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);

        AssertJUnit.assertEquals(0, round.activated);
    }
}
