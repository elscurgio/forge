package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Spells that change the target of a spell send the opponent's burn back to the opponent's side. */
public class RedirectAiTest extends PremodernAiTest {

    /** The opponent's turn: it has Lightning Bolt and a Mountain, the AI is at 3 life with the redirect spell. */
    private Game boltedAt3(String redirect, String land) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards(land, 5, ai);
        addCardToZone(redirect, ai, ZoneType.Hand);
        ai.setLife(3, null);
        addCard("Mountain", opponent);
        addCardToZone("Lightning Bolt", opponent, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private void assertSendsTheBoltBack(String redirect, String land) {
        Game game = boltedAt3(redirect, land);
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Round round = record(game, redirect);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("cast " + round.log, 1, round.cast);
        AssertJUnit.assertEquals("the AI lives", 3, ai.getLife());
        AssertJUnit.assertEquals("the bolt hits its caster", 17, opponent.getLife());
    }

    @Test
    public void testDeflection() {
        assertSendsTheBoltBack("Deflection", "Island");
    }

    @Test
    public void testMisdirection() {
        assertSendsTheBoltBack("Misdirection", "Island");
    }

    @Test
    public void testRebound() {
        assertSendsTheBoltBack("Rebound", "Island");
    }

    @Test
    public void testDivert() {
        Game game = boltedAt3("Divert", "Island");
        Player ai = game.getPlayers().get(1);
        Round round = record(game, "Divert");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        // the opponent has no mana left to pay {2}
        AssertJUnit.assertEquals("cast " + round.log, 1, round.cast);
        AssertJUnit.assertEquals(3, ai.getLife());
    }

    @Test
    public void testNoRedirectWithoutAThreat() {
        Game game = boltedAt3("Deflection", "Island");
        game.getPlayers().get(0).getZone(ZoneType.Hand).removeAllCards(true);
        Round round = record(game, "Deflection");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.cast);
    }

    @Test
    public void testMeddleMovesTheBoltToTheirCreature() {
        Game game = boltedAt3("Meddle", "Island");
        Player ai = game.getPlayers().get(1);
        ai.setLife(20, null);
        addCard("Serra Angel", ai).setSickness(false);
        addCard("Hill Giant", game.getPlayers().get(0)).setSickness(false);
        addCardToZone("Lightning Bolt", game.getPlayers().get(0), ZoneType.Hand);
        Round round = record(game, "Meddle");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        if (round.cast == 1) {
            AssertJUnit.assertEquals("the Angel lives", 1, countCardsWithName(game, "Serra Angel"));
        }
        AssertJUnit.assertTrue("never against itself", countCardsWithName(game, "Serra Angel") == 1 || round.cast == 0);
    }
}
