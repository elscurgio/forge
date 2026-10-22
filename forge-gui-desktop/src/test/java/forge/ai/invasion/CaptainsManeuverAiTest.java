package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Captain's Maneuver: in response to an opponent's burn spell aimed at the AI's creature, send the damage to the
 * opponent's best creature it kills, or else to the opponent. Never without such a spell.
 */
public class CaptainsManeuverAiTest extends AITest {

    @Test
    public void testRedirectsABoltOntoACreatureItKills() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility maneuver = setUp(game, ai);
        Card bears = addCard("Grizzly Bears", ai);
        Card giant = addCard("Hill Giant", opponent);
        boltAt(game, opponent, bears);

        AssertJUnit.assertTrue(willCast(ai, maneuver));
        AssertJUnit.assertTrue("protects the Bears", maneuver.getTargets().contains(bears));
        AssertJUnit.assertTrue("into the Hill Giant", maneuver.findSubAbilityByType(ApiType.Effect).getTargets().contains(giant));
        AssertJUnit.assertEquals(3, maneuver.getXManaCostPaid().intValue());
    }

    @Test
    public void testRedirectsToTheOpponentWithoutAKillableCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        SpellAbility maneuver = setUp(game, ai);
        Card bears = addCard("Grizzly Bears", ai);
        addCard("Shivan Dragon", opponent);
        boltAt(game, opponent, bears);

        AssertJUnit.assertTrue(willCast(ai, maneuver));
        AssertJUnit.assertTrue(maneuver.findSubAbilityByType(ApiType.Effect).getTargets().contains(opponent));
    }

    @Test
    public void testNotWithoutADamageSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility maneuver = setUp(game, ai);
        addCard("Grizzly Bears", ai);
        addCard("Hill Giant", game.getPlayers().get(0));

        AssertJUnit.assertFalse(willCast(ai, maneuver));
    }

    private SpellAbility setUp(Game game, Player ai) {
        Card maneuver = addCardToZone("Captain's Maneuver", ai, ZoneType.Hand);
        addCard("Mountain", ai);
        addCard("Plains", ai);
        addCards("Island", 3, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getAction().checkStateEffects(true);
        SpellAbility sa = maneuver.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private void boltAt(Game game, Player opponent, Card target) {
        Card bolt = addCardToZone("Lightning Bolt", opponent, ZoneType.Hand);
        SpellAbility spell = bolt.getFirstSpellAbility();
        spell.setActivatingPlayer(opponent);
        spell.getTargets().add(target);
        game.getStackZone().add(bolt);
        game.getStack().add(spell);
    }

    private boolean willCast(Player ai, SpellAbility sa) {
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }
}
