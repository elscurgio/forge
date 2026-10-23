package forge.ai.invasion;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Ghitu Fire: the {2} for flash is paid only when a sorcery couldn't be cast. */
public class GhituFireAiTest extends AITest {

    @Test
    public void testNoFlashCostInItsOwnMainPhase() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        opponent.setLife(3, null);
        addCardToZone("Ghitu Fire", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("X = 3 with four lands, not 1", opponent.getLife() <= 0 || game.isGameOver());
    }

    @Test
    public void testFlashCostOnTheOpponentsTurn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        opponent.setLife(1, null);
        addCardToZone("Ghitu Fire", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, opponent);
        game.getAction().checkStateEffects(true);
        playUntilNextTurn(game);

        AssertJUnit.assertTrue("cast with flash before its own turn", opponent.getLife() <= 0 || game.isGameOver());
    }
}
