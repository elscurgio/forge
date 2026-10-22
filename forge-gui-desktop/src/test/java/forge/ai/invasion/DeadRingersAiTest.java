package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Dead Ringers: target two opponent creatures of exactly the same colors; with no such pair, don't cast it. */
public class DeadRingersAiTest extends AITest {

    @Test
    public void testTargetsTwoCreaturesOfTheSameColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        Card bears = addCard("Grizzly Bears", opponent);
        Card elves = addCard("Llanowar Elves", opponent);
        addCard("Shivan Dragon", opponent);

        AssertJUnit.assertTrue(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
        AssertJUnit.assertTrue(sa.getTargets().contains(bears));
        AssertJUnit.assertTrue(sa.getTargets().contains(elves));
    }

    @Test
    public void testDoesNotCastWithoutAMatchingPair() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Grizzly Bears", opponent);
        addCard("Shivan Dragon", opponent);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card ringers = addCardToZone("Dead Ringers", ai, ZoneType.Hand);
        addCards("Swamp", 5, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = ringers.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }
}
