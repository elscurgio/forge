package forge.ai.invasion;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Invasion cards that need the right board: each test gives the AI a board where the card is worth playing. */
public class SituationalCardsAiTest extends AITest {

    @Test
    public void testMourningShrinksTheOpponentsAttacker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card giant = addCard("Hill Giant", opponent);
        addCards("Swamp", 2, ai);
        playTurnWith(game, ai, "Mourning");

        AssertJUnit.assertTrue("Mourning on the Hill Giant", giant.isEnchantedBy("Mourning"));
    }

    @Test
    public void testSisaysIngenuityCyclesOnTheAisCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Grizzly Bears", ai);
        addCard("Island", ai);
        playTurnWith(game, ai, "Sisay's Ingenuity");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Sisay's Ingenuity", ZoneType.Battlefield));
    }

    @Test
    public void testTrevasCharmDestroysAnEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCard("Collective Restraint", opponent);
        addCard("Forest", ai);
        addCard("Plains", ai);
        addCard("Island", ai);
        playTurnWith(game, ai, "Treva's Charm");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Collective Restraint", ZoneType.Graveyard));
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
