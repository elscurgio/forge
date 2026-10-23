package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Blocks account for the targeted pumps the attacking player can activate on the battlefield (Ana Disciple). */
public class VisibleCombatTricksAiTest extends AITest {

    @Test
    public void testNoTradeIntoAnaDisciplesShrink() {
        // Glade Gnarr 4/4 attacks into Marsh Crocodile 4/4; Ana Disciple and Urborg Elf can make the crocodile 2/4
        for (int i = 0; i < 10; i++) {
            AssertJUnit.assertEquals("the crocodile would die for nothing", 0, blocksAgainst("Glade Gnarr", "Marsh Crocodile", true));
        }
    }

    @Test
    public void testStillBlocksWhatTheShrinkDoesNotSave() {
        // a 2/4 crocodile still kills Grizzly Bears and survives
        AssertJUnit.assertEquals(1, blocksAgainst("Grizzly Bears", "Marsh Crocodile", true));
    }

    private int blocksAgainst(String attackerName, String blockerName, boolean disciple) {
        Game game = initAndCreateGame();
        Player attacker = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        Card threat = addCard(attackerName, attacker);
        threat.setSickness(false);
        if (disciple) {
            addCard("Ana Disciple", attacker).setSickness(false);
            addCard("Urborg Elf", attacker).setSickness(false);
        }
        addCard(blockerName, ai);
        // as many creatures on each side, so the AI is willing to trade
        addCard("Llanowar Elves", ai);
        addCard("Llanowar Elves", ai);

        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, attacker);
        game.getAction().checkStateEffects(true);
        Combat combat = new Combat(attacker);
        combat.addAttacker(threat, ai);
        game.getPhaseHandler().setCombat(combat);
        ((PlayerControllerAi) ai.getController()).getAi().declareBlockersFor(ai, combat);
        return combat.getBlockers(threat).size();
    }
}
