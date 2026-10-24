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

/** Removal skips a creature its controller can protect in response (Crimson Acolyte: protection from red for {W}). */
public class ProtectableTargetsAiTest extends AITest {

    @Test
    public void testNoUrzasRageIntoAnOpenAcolyte() {
        AssertJUnit.assertEquals("the bears would gain protection from red", 0, timesBearsTargeted(true));
    }

    @Test
    public void testUrzasRageTargetsTheBearsWhenTheAcolyteHasNoMana() {
        AssertJUnit.assertTrue(timesBearsTargeted(false) > 0);
    }

    private int timesBearsTargeted(boolean whiteOpen) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 3, ai);
        Card rage = addCardToZone("Urza's Rage", ai, ZoneType.Hand);
        Card bears = addCard("Grizzly Bears", opponent);
        addCard("Crimson Acolyte", opponent);
        addCard("Plains", opponent).setTapped(!whiteOpen);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        int targeted = 0;
        for (int i = 0; i < 10; i++) {
            SpellAbility sa = rage.getFirstSpellAbility();
            sa.setActivatingPlayer(ai);
            sa.resetTargets();
            if (SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay() && sa.getTargets().contains(bears)) {
                targeted++;
            }
        }
        return targeted;
    }
}
