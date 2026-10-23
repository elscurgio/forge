package forge.ai.invasion;

import forge.ai.AITest;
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

/** The Invasion Weavers: {2}, a small pump for a creature of the two enemy colors. */
public class WeaversAiTest extends AITest {

    @Test
    public void testHateWeaverPumpsAnUnblockedAttacker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Hate Weaver", "Swamp");
        attack(game, ai, addCard("Gray Ogre", ai), null);

        AssertJUnit.assertTrue(willActivate(ai, weaver));
    }

    @Test
    public void testHateWeaverIgnoresAnotherColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Hate Weaver", "Swamp");
        attack(game, ai, addCard("Grizzly Bears", ai), null);

        AssertJUnit.assertFalse(willActivate(ai, weaver));
    }

    @Test
    public void testHateWeaverKeepsTheManaForASpellInHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Hate Weaver", "Swamp");
        addCardToZone("Grizzly Bears", ai, ZoneType.Hand);
        attack(game, ai, addCard("Gray Ogre", ai), null);

        // without spare mana only the small random chance (+1 damage out of 20 life) remains
        int activations = 0;
        for (int i = 0; i < 20; i++) {
            activations += willActivate(ai, weaver) ? 1 : 0;
        }
        AssertJUnit.assertTrue("activated " + activations + " times out of 20", activations <= 5);
    }

    @Test
    public void testSpiritWeaverSavesABlockedCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Spirit Weaver", "Plains");
        attack(game, ai, addCard("Grizzly Bears", ai), addCard("Gray Ogre", game.getPlayers().get(0)));

        AssertJUnit.assertTrue(willActivate(ai, weaver));
    }

    @Test
    public void testMightWeaverGivesTrampleOverAChumpBlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Might Weaver", "Forest");
        attack(game, ai, addCard("Hill Giant", ai), addCard("Llanowar Elves", game.getPlayers().get(0)));

        AssertJUnit.assertTrue(willActivate(ai, weaver));
    }

    @Test
    public void testRageWeaverHastesANewCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Rage Weaver", "Mountain");
        addCard("Grizzly Bears", ai).setSickness(true);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_BEGIN, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, weaver));
    }

    @Test
    public void testSkyWeaverFliesOverAGroundBlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card weaver = weaverWithMana(game, ai, "Sky Weaver", "Island");
        addCard("Pearled Unicorn", ai).setSickness(false);
        addCard("Grizzly Bears", game.getPlayers().get(0));
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_BEGIN, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, weaver));
    }

    private Card weaverWithMana(Game game, Player ai, String name, String land) {
        Card weaver = addCard(name, ai);
        weaver.setSickness(false);
        addCards(land, 2, ai);
        return weaver;
    }

    private void attack(Game game, Player ai, Card attacker, Card blocker) {
        attacker.setSickness(false);
        Player opponent = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS, ai);
        Combat combat = new Combat(ai);
        combat.addAttacker(attacker, opponent);
        if (blocker != null) {
            combat.addBlocker(attacker, blocker);
            combat.setBlocked(attacker, true);
        }
        combat.orderBlockersForDamageAssignment();
        game.getPhaseHandler().setCombat(combat);
        game.getAction().checkStateEffects(true);
    }

    private boolean willActivate(Player ai, Card card) {
        SpellAbility sa = card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        sa.setActivatingPlayer(ai);
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }
}
