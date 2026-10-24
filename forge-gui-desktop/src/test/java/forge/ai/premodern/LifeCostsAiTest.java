package forge.ai.premodern;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** A repeatable ability that pays life stops before it drains the AI (MIN_LIFE_FOR_REPEATABLE_LIFE_COSTS). */
public class LifeCostsAiTest extends PremodernAiTest {

    /** The AI's main phase with the card on its battlefield, lands, Grizzly Bears, two creature cards in its graveyard. */
    private Game quietBoard(String name, int life, String land) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(land, 6, ai);
        addCard(name, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCardToZone("Hill Giant", ai, ZoneType.Graveyard);
        addCardToZone("Craw Wurm", ai, ZoneType.Graveyard);
        addCard("Hill Giant", game.getPlayers().get(0));
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        ai.setLife(life, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    @Test
    public void testPhyrexianReclamationStopsAtTenLife() {
        Game game = quietBoard("Phyrexian Reclamation", 16, "Swamp");
        Player ai = game.getPlayers().get(1);
        Round round = record(game, "Phyrexian Reclamation");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("returns a creature card", round.activated >= 1);
        AssertJUnit.assertTrue("keeps ten life, has " + ai.getLife(), ai.getLife() >= 10);
    }

    @Test
    public void testPhyrexianReclamationNotBelowTenLife() {
        Game game = quietBoard("Phyrexian Reclamation", 11, "Swamp");
        Round round = record(game, "Phyrexian Reclamation");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testUnfulfilledDesiresStopsAtTenLife() {
        Game game = quietBoard("Unfulfilled Desires", 13, "Island");
        Player ai = game.getPlayers().get(1);
        addCardToZone("Island", ai, ZoneType.Hand);

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);

        AssertJUnit.assertTrue("keeps ten life, has " + ai.getLife(), ai.getLife() >= 10);
    }

    @Test
    public void testMurderousBetrayalPaysHalfItsLifeOnce() {
        Game game = quietBoard("Murderous Betrayal", 20, "Swamp");
        Player ai = game.getPlayers().get(1);
        addCard("Craw Wurm", game.getPlayers().get(0));
        Round round = record(game, "Murderous Betrayal");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("one creature destroyed", 1, round.activated);
        AssertJUnit.assertEquals(10, ai.getLife());
    }

    @Test
    public void testPhyrexianColossusUntapsWithLifeToSpare() {
        Game game = quietBoard("Phyrexian Colossus", 20, "Swamp");
        Player ai = game.getPlayers().get(1);
        Card colossus = findCardWithName(game, "Phyrexian Colossus");
        colossus.setSickness(false);
        colossus.tap(true, null, null);
        Round round = record(game, "Phyrexian Colossus");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("keeps ten life, has " + ai.getLife(), ai.getLife() >= 10);
        AssertJUnit.assertTrue(round.activated <= 1);
    }
}
