package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Quagmire Druid: sacrifice the least useful creature to destroy an opponent's enchantment; nothing without one. */
public class QuagmireDruidAiTest extends AITest {

    @Test
    public void testDestroysAnOpponentEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Collective Restraint", opponent);

        AssertJUnit.assertTrue(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    @Test
    public void testDoesNothingWithoutAnEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sa = setUp(game, ai);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card druid = addCard("Quagmire Druid", ai);
        druid.setSickness(false);
        addToken("g_1_1_saproling", ai);
        addCard("Forest", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = druid.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        sa.setActivatingPlayer(ai);
        return sa;
    }
}
