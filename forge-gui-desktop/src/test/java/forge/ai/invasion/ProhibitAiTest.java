package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilAbility;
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
 * Prohibit counters a spell of mana value 2 or less, 4 or less when kicked: the AI targets only spells it can
 * actually counter, kicking when it must and can.
 */
public class ProhibitAiTest extends AITest {

    @Test
    public void testCountersACheapSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility prohibit = setUp(game, ai, 2, "Grizzly Bears");

        // CounterAi counters a cheap spell on a profile chance (phase 4 replaces it with a threat score)
        AssertJUnit.assertTrue(willCastSometimes(ai, prohibit));
    }

    @Test
    public void testDoesNotTargetASpellItCantCounter() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility prohibit = setUp(game, ai, 5, "Shivan Dragon");

        AssertJUnit.assertFalse(willCast(ai, prohibit));
    }

    @Test
    public void testKicksForAFourDrop() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility prohibit = setUp(game, ai, 4, "Hill Giant");

        AssertJUnit.assertTrue(willCastSometimes(ai, prohibit));
    }

    @Test
    public void testNeedsTheKickerManaForAFourDrop() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility prohibit = setUp(game, ai, 2, "Hill Giant");

        AssertJUnit.assertFalse(willCast(ai, prohibit));
    }

    /** The opponent's spell on the stack and Prohibit in the AI's hand, with this many Islands. */
    private SpellAbility setUp(Game game, Player ai, int islands, String opponentSpell) {
        Player opponent = game.getPlayers().get(0);
        Card prohibit = addCardToZone("Prohibit", ai, ZoneType.Hand);
        addCards("Island", islands, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);

        Card pending = addCardToZone(opponentSpell, opponent, ZoneType.Hand);
        SpellAbility spell = pending.getFirstSpellAbility();
        spell.setActivatingPlayer(opponent);
        game.getStackZone().add(pending);
        game.getStack().add(spell);

        SpellAbility sa = prohibit.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private boolean willCastSometimes(Player ai, SpellAbility sa) {
        for (int i = 0; i < 20; i++) {
            if (willCast(ai, sa)) {
                return true;
            }
        }
        return false;
    }

    /** As in a game: the AI first picks the optional costs it can pay (the kicker), then judges that version. */
    private boolean willCast(Player ai, SpellAbility sa) {
        for (SpellAbility version : ComputerUtilAbility.getOriginalAndAltCostAbilities(List.of(sa), ai)) {
            if (SpellApiToAi.Converter.get(version).canPlayWithSubs(ai, version).willingToPlay()) {
                return true;
            }
        }
        return false;
    }
}
