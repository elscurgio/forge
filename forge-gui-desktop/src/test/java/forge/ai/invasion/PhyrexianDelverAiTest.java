package forge.ai.invasion;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Phyrexian Delver returns a creature card from the graveyard and its controller loses life equal to its mana value:
 * the AI brings back the best creature it can afford, and does not cast it when the only target would cost too
 * much life or when the graveyard holds no creature.
 */
public class PhyrexianDelverAiTest extends AITest {

    @Test
    public void testBringsBackACreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCardToZone("Hill Giant", ai, ZoneType.Graveyard);
        playTurnWith(game, ai);

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Phyrexian Delver", ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Hill Giant", ZoneType.Battlefield));
        AssertJUnit.assertEquals(16, ai.getLife());
    }

    @Test
    public void testDoesNotPayMoreLifeThanItHas() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        ai.setLife(5, null);
        addCardToZone("Shivan Dragon", ai, ZoneType.Graveyard);
        playTurnWith(game, ai);

        AssertJUnit.assertEquals("not cast", 1, countCardsWithName(game, "Phyrexian Delver", ZoneType.Hand));
        AssertJUnit.assertEquals(5, ai.getLife());
    }

    @Test
    public void testDoesNotCastWithAnEmptyGraveyard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        playTurnWith(game, ai);

        AssertJUnit.assertEquals("not cast", 1, countCardsWithName(game, "Phyrexian Delver", ZoneType.Hand));
    }

    private void playTurnWith(Game game, Player ai) {
        addCardToZone("Phyrexian Delver", ai, ZoneType.Hand);
        addCards("Swamp", 5, ai);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);
    }
}
