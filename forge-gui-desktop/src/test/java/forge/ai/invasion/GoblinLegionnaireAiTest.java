package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Goblin Legionnaire: sacrifice it to finish the opponent at any time, or to kill a creature with toughness 2 or
 * less; never for 2 damage to a healthy opponent, and no prevention when nothing threatens.
 */
public class GoblinLegionnaireAiTest extends AITest {

    @Test
    public void testFinishesTheOpponent() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card legionnaire = setUp(game, ai);
        opponent.setLife(2, null);

        AssertJUnit.assertTrue(willActivate(ai, legionnaire, ApiType.DealDamage));
    }

    @Test
    public void testKillsACreatureWithToughnessTwoAtTheEndOfTheOpponentsTurn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card legionnaire = setUp(game, ai);
        addCard("Blazing Specter", opponent);
        // like Mogg Fanatic, it keeps its body until the last moment before its controller's turn
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);

        AssertJUnit.assertTrue(willActivate(ai, legionnaire, ApiType.DealDamage));
    }

    @Test
    public void testDoesNotThrowItselfAtAHealthyOpponent() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card legionnaire = setUp(game, ai);

        AssertJUnit.assertFalse(willActivate(ai, legionnaire, ApiType.DealDamage));
    }

    @Test
    public void testDoesNotPreventDamageWithNothingToPrevent() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card legionnaire = setUp(game, ai);

        AssertJUnit.assertFalse(willActivate(ai, legionnaire, ApiType.PreventDamage));
    }

    private Card setUp(Game game, Player ai) {
        Card legionnaire = addCard("Goblin Legionnaire", ai);
        addCard("Mountain", ai);
        addCard("Plains", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        return legionnaire;
    }

    private boolean willActivate(Player ai, Card source, ApiType api) {
        for (SpellAbility sa : source.getSpellAbilities()) {
            if (sa.getApi() == api) {
                sa.setActivatingPlayer(ai);
                return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
            }
        }
        throw new AssertionError("No " + api + " ability on " + source);
    }
}
