package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Wax (+2/+2 instant, split with Wane) is a combat trick: cast after blocks, not to make a creature attack. */
public class WaxWaneAiTest extends AITest {

    @Test
    public void testNeverCastBeforeAttacks() {
        for (int i = 0; i < 10; i++) {
            Game game = attackTurn(false);
            AssertJUnit.assertEquals("Wax stays in hand until blocks", 1, countCardsWithName(game, "Wax // Wane", ZoneType.Hand));
        }
    }

    @Test
    public void testAttacksATappedOutOpponentHoldingTheTrick() {
        for (int i = 0; i < 10; i++) {
            Game game = attackTurn(true);
            AssertJUnit.assertEquals(1, countCardsWithName(game, "Wax // Wane", ZoneType.Hand));
            AssertJUnit.assertTrue("the 1/1 attacks into the 1/1", game.getCombat() != null && !game.getCombat().getAttackers().isEmpty());
        }
    }

    @Test
    public void testCastAfterTheBlock() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card mine = addToken("g_1_1_saproling", ai);
        mine.setSickness(false);
        addCard("Forest", ai);
        Card wax = addCardToZone("Wax // Wane", ai, ZoneType.Hand);
        Card blocker = addToken("g_1_1_saproling", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS, ai);
        Combat combat = new Combat(ai);
        combat.addAttacker(mine, opponent);
        combat.addBlocker(mine, blocker);
        combat.setBlocked(mine, true);
        combat.orderBlockersForDamageAssignment();
        game.getPhaseHandler().setCombat(combat);
        game.getAction().checkStateEffects(true);

        SpellAbility sa = wax.getAllPossibleAbilities(ai, true).stream()
                .filter(s -> s.getApi() == forge.game.ability.ApiType.Pump).findFirst().get();
        AssertJUnit.assertTrue(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    private Game attackTurn(boolean opponentTappedOut) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ((LobbyPlayerAi) ai.getLobbyPlayer()).setAiProfile("Default");
        addToken("g_1_1_saproling", ai).setSickness(false);
        addCard("Forest", ai);
        addCard("Plains", ai);
        addToken("g_1_1_saproling", opponent);
        addCard("Forest", opponent).setTapped(opponentTappedOut);
        addCardToZone("Wax // Wane", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.COMBAT_DECLARE_ATTACKERS);
        return game;
    }
}
