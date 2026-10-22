package forge.ai.invasion;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Kickers with a heavy price. Magma Burst (sacrifice two lands) is kicked only with lands to spare; Waterspout
 * Elemental (return every other creature, skip a turn) only when the opponent has clearly more creatures.
 */
public class KickerAiTest extends AITest {

    @Test
    public void testMagmaBurstKeepsItsLandsEarly() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        addCards("Hill Giant", 2, opponent);
        playTurnWith(game, ai, "Magma Burst");

        AssertJUnit.assertEquals("cast unkicked", 1, countCardsWithName(game, "Hill Giant", ZoneType.Graveyard));
        AssertJUnit.assertEquals("no land sacrificed", 4, ai.getLandsInPlay().size());
    }

    @Test
    public void testMagmaBurstKickedWithLandsToSpare() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 9, ai);
        addCards("Hill Giant", 2, opponent);
        playTurnWith(game, ai, "Magma Burst");

        AssertJUnit.assertEquals("kicked: both giants die", 2, countCardsWithName(game, "Hill Giant", ZoneType.Graveyard));
    }

    @Test
    public void testWaterspoutNotKickedAgainstAnEvenBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Island", 6, ai);
        addCard("Grizzly Bears", ai);
        addCard("Grizzly Bears", opponent);
        playTurnWith(game, ai, "Waterspout Elemental");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Waterspout Elemental", ZoneType.Battlefield));
        AssertJUnit.assertEquals("nothing bounced", 2, countCardsWithName(game, "Grizzly Bears", ZoneType.Battlefield));
    }

    @Test
    public void testWaterspoutKickedAgainstAWiderBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Island", 6, ai);
        addCards("Grizzly Bears", 3, opponent);
        playTurnWith(game, ai, "Waterspout Elemental");

        AssertJUnit.assertEquals("kicked: the opponent's creatures go back", 3,
                countCardsWithName(game, "Grizzly Bears", ZoneType.Hand));
    }

    private void playTurnWith(Game game, Player ai, String spell) {
        addCardToZone(spell, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);
    }
}
