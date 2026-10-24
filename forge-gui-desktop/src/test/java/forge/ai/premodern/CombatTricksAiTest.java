package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** A mass pump or a toughness pump in hand is a combat trick: it waits for blocks (HOLD_PUMP_TRICKS_FOR_BLOCKS). */
public class CombatTricksAiTest extends PremodernAiTest {

    private Game attackingTurn(String trick) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Plains", 4, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCard("Serra Angel", ai).setSickness(false);
        addCard("Hill Giant", opponent);
        addCard("Llanowar Elves", opponent);
        addCards("Island", 2, opponent);
        addCardToZone(trick, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    /** Over ten tries (the AI's pump decisions are partly random), the trick is never cast before attacks. */
    private void assertWaitsForBlocks(String trick) {
        for (int i = 0; i < 10; i++) {
            Game game = attackingTurn(trick);
            Round round = record(game, trick);

            playUntilPhase(game, PhaseType.COMBAT_DECLARE_ATTACKERS);

            AssertJUnit.assertEquals("not cast before attacks: " + round.log, 0, round.cast);
        }
    }

    @Test
    public void testShieldWallWaitsForBlocks() {
        assertWaitsForBlocks("Shield Wall");
    }

    @Test
    public void testRamosianRallyWaitsForBlocks() {
        assertWaitsForBlocks("Ramosian Rally");
    }

    @Test
    public void testSolidarityWaitsForBlocks() {
        assertWaitsForBlocks("Solidarity");
    }
}
