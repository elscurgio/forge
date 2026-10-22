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
 * Keldon Necropolis: late in the game, sacrifice a creature that is worth little (a token) for 2 damage, to kill a
 * creature or finish the opponent; never a good creature for 2 damage to a healthy opponent.
 */
public class KeldonNecropolisAiTest extends AITest {

    @Test
    public void testSacrificesATokenToKillACreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card necropolis = setUp(game, ai);
        addToken("g_1_1_saproling", ai);
        addCard("Blazing Specter", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);

        AssertJUnit.assertTrue(willActivate(ai, necropolis));
    }

    @Test
    public void testSacrificesForLethal() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card necropolis = setUp(game, ai);
        addToken("g_1_1_saproling", ai);
        opponent.setLife(2, null);

        AssertJUnit.assertTrue(willActivate(ai, necropolis));
    }

    @Test
    public void testKeepsAGoodCreatureAgainstAHealthyOpponent() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card necropolis = setUp(game, ai);
        addCard("Shivan Dragon", ai);

        AssertJUnit.assertFalse(willActivate(ai, necropolis));
    }

    private Card setUp(Game game, Player ai) {
        Card necropolis = addCard("Keldon Necropolis", ai);
        addCards("Mountain", 5, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        return necropolis;
    }

    private boolean willActivate(Player ai, Card source) {
        for (SpellAbility sa : source.getSpellAbilities()) {
            if (sa.getApi() == ApiType.DealDamage) {
                sa.setActivatingPlayer(ai);
                return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
            }
        }
        throw new AssertionError("No damage ability on " + source);
    }
}
