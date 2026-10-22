package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilCard;
import forge.ai.SpellApiToAi;
import forge.card.MagicColor;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.Trigger;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Dromar, the Banisher: after its combat damage, pay {2}{U} and name the color that sends back the most opponent value
 * over the AI's own, Dromar itself included; don't pay when no color comes out ahead.
 */
public class DromarAiTest extends AITest {

    @Test
    public void testBouncesTheOpponentsGreenCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCards("Grizzly Bears", 2, opponent);

        AssertJUnit.assertTrue(SpellApiToAi.Converter.get(sa).doTrigger(ai, sa, false));
        AssertJUnit.assertEquals(List.of(MagicColor.Constant.GREEN),
                ComputerUtilCard.chooseColor(sa, 1, 1, MagicColor.Constant.ONLY_COLORS));
    }

    @Test
    public void testDoesNotBounceItself() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Benalish Trapper", opponent);

        AssertJUnit.assertFalse("white would send Dromar back too", SpellApiToAi.Converter.get(sa).doTrigger(ai, sa, false));
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card dromar = addCard("Dromar, the Banisher", ai);
        addCards("Island", 3, ai);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE, ai);
        game.getAction().checkStateEffects(true);
        for (Trigger t : dromar.getTriggers()) {
            SpellAbility ability = t.ensureAbility();
            if (ability != null && ability.getApi() == ApiType.ChooseColor) {
                ability.setActivatingPlayer(ai);
                return ability;
            }
        }
        throw new AssertionError("no color trigger on Dromar");
    }
}
