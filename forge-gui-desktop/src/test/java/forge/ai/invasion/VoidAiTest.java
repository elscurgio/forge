package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.PlayerControllerAi;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Void: choose the mana value that destroys the most opponent value over the AI's own; cast it only when that number
 * destroys at least two more opponent permanents than the AI's, or the opponent's best permanent.
 */
public class VoidAiTest extends AITest {

    @Test
    public void testSweepsTwoOpponentCreaturesOfTheSameManaValue() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCards("Grizzly Bears", 2, opponent);
        addCard("Hill Giant", ai);

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertEquals(2, chosenNumber(ai, sa));
    }

    @Test
    public void testCastsItOnItsTurnAndNamesTheRightNumber() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        setUp(game, ai);
        addCards("Grizzly Bears", 2, opponent);
        addCard("Hill Giant", ai);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);

        AssertJUnit.assertEquals(2, countCardsWithName(game, "Grizzly Bears", ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Hill Giant", ZoneType.Battlefield));
    }

    @Test
    public void testKillsTheOpponentsBestCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Shivan Dragon", opponent);
        addCard("Grizzly Bears", opponent);
        addCard("Grizzly Bears", ai);

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertEquals(6, chosenNumber(ai, sa));
    }

    @Test
    public void testDoesNotTradeEvenly() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Grizzly Bears", opponent);
        addCard("Hill Giant", opponent);
        addCard("Grizzly Bears", ai);
        addCard("Hill Giant", ai);

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    @Test
    public void testDoesNotCastOnAnEmptyBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sa = setUp(game, ai);

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card voidCard = addCardToZone("Void", ai, ZoneType.Hand);
        addCards("Swamp", 3, ai);
        addCards("Mountain", 2, ai);
        addCardToZone("Island", game.getPlayers().get(0), ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = voidCard.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private boolean willCast(Player ai, SpellAbility sa) {
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }

    private int chosenNumber(Player ai, SpellAbility sa) {
        return ((PlayerControllerAi) ai.getController()).getAi().chooseNumber(sa, "", 0, 99);
    }
}
