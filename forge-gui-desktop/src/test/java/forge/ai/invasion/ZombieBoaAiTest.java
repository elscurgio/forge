package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilCard;
import forge.ai.SpellApiToAi;
import forge.card.MagicColor;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Zombie Boa: before attacking, when the opponent has a creature that can block it, name the color of the best one
 * (that blocker dies if it blocks). Not without blockers.
 */
public class ZombieBoaAiTest extends AITest {

    @Test
    public void testNamesTheColorOfTheBestBlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Grizzly Bears", opponent);
        addCard("Shivan Dragon", opponent);

        AssertJUnit.assertTrue(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
        AssertJUnit.assertEquals(List.of(MagicColor.Constant.RED),
                ComputerUtilCard.chooseColor(sa, 1, 1, MagicColor.Constant.ONLY_COLORS));
    }

    @Test
    public void testDoesNotActivateWithoutBlockers() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sa = setUp(game, ai);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    @Test
    public void testDoesNotActivateAfterCombat() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility sa = setUp(game, ai);
        addCard("Grizzly Bears", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card boa = addCard("Zombie Boa", ai);
        boa.setSickness(false);
        addCards("Swamp", 2, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = boa.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        sa.setActivatingPlayer(ai);
        return sa;
    }
}
