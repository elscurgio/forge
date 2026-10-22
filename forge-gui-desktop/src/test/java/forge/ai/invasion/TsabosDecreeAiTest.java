package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtil;
import forge.ai.SpellApiToAi;
import forge.card.CardType;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Tsabo's Decree: name the creature type worth the most among the opponent's creatures; cast it on the opponent's
 * turn when that type takes at least two creatures or the opponent's best one.
 */
public class TsabosDecreeAiTest extends AITest {

    @Test
    public void testNamesTheTypeOfTwoOpponentCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCards("Grizzly Bears", 2, opponent);
        addCard("Hill Giant", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertEquals("Bear", chosenType(ai, sa));
    }

    @Test
    public void testNamesTheTypeOfTheBestCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Grizzly Bears", opponent);
        addCard("Shivan Dragon", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertEquals("Dragon", chosenType(ai, sa));
    }

    @Test
    public void testWaitsForTheOpponentsTurn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCards("Grizzly Bears", 2, opponent);

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    @Test
    public void testDoesNotCastWithoutCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sa = setUp(game, ai);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card decree = addCardToZone("Tsabo's Decree", ai, ZoneType.Hand);
        addCards("Swamp", 6, ai);
        addCardToZone("Island", game.getPlayers().get(0), ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = decree.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private boolean willCast(Player ai, SpellAbility sa) {
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }

    private String chosenType(Player ai, SpellAbility sa) {
        List<String> creatureTypes = List.copyOf(CardType.getAllCreatureTypes());
        return ComputerUtil.chooseSomeType(ai, "Creature", sa, creatureTypes);
    }
}
