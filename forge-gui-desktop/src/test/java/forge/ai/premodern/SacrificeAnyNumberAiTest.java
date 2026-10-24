package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * "Sacrifice any number" (Renounce, Reprocess, Landslide): the AI sacrifices only what it can spare, or just enough
 * permanents for lethal damage.
 */
public class SacrificeAnyNumberAiTest extends PremodernAiTest {

    private Game board(String name, String land, int lands) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(land, lands, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCard("Hill Giant", ai).setSickness(false);
        addCardToZone(name, ai, ZoneType.Hand);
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
    public void testRenounceKeepsTheBoard() {
        Game game = board("Renounce", "Plains", 6);
        Round round = record(game, "Renounce");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("six lands and two creatures", 8, permanents(game));
        AssertJUnit.assertEquals("not cast for nothing", 0, round.cast);
    }

    @Test
    public void testRenounceSacrificesSpareLands() {
        Game game = board("Renounce", "Plains", 10);
        Player ai = game.getPlayers().get(1);
        Round round = record(game, "Renounce");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(1, round.cast);
        AssertJUnit.assertEquals("keeps both creatures", 2, ai.getCreaturesInPlay().size());
        AssertJUnit.assertTrue("keeps seven lands", ai.getLandsInPlay().size() >= 7);
        AssertJUnit.assertTrue("gains life", ai.getLife() > 20);
    }

    @Test
    public void testReprocessOnlySpareLands() {
        Game game = board("Reprocess", "Swamp", 10);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertEquals("keeps both creatures", 2, ai.getCreaturesInPlay().size());
        AssertJUnit.assertTrue("keeps seven lands", ai.getLandsInPlay().size() >= 7);
        AssertJUnit.assertTrue("draws for the spare lands", ai.getCardsIn(ZoneType.Hand).size() >= 2);
    }

    @Test
    public void testLandslideForLethal() {
        Game game = board("Landslide", "Mountain", 8);
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        opponent.setLife(5, null);
        Round round = record(game, "Landslide");

        playUntilPhase(game, PhaseType.COMBAT_BEGIN);

        AssertJUnit.assertEquals(1, round.cast);
        AssertJUnit.assertTrue("lethal", opponent.getLife() <= 0 || game.isGameOver());
        AssertJUnit.assertEquals("five Mountains for five damage", 3, ai.getLandsInPlay().size());
    }

    @Test
    public void testLandslideKeepsItsMountains() {
        Game game = board("Landslide", "Mountain", 7);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(7, game.getPlayers().get(1).getLandsInPlay().size());
    }

    @Test
    public void testCopperLeafAngelEatsOnlySpareLands() {
        Game game = board("Hill Giant", "Plains", 10);
        Player ai = game.getPlayers().get(1);
        addCard("Copper-Leaf Angel", ai).setSickness(false);
        Round round = record(game, "Copper-Leaf Angel");
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("keeps seven lands", ai.getLandsInPlay().size() >= 7);
        AssertJUnit.assertTrue("grows " + round.log, round.activated >= 1);
    }

    @Test
    public void testCopperLeafAngelKeepsSevenLands() {
        Game game = board("Hill Giant", "Plains", 7);
        Player ai = game.getPlayers().get(1);
        addCard("Copper-Leaf Angel", ai).setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(7, ai.getLandsInPlay().size());
    }
}
