package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilAbility;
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

/** More Invasion bloc cards outside the Career AI decks, each on a board where it is (or is not) worth playing. */
public class BlocCards2AiTest extends AITest {

    @Test
    public void testDesolationGiantKickedAgainstAWideBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        addCards("Plains", 2, ai);
        addCards("Grizzly Bears", 3, opponent);
        playTurnWith(game, ai, "Desolation Giant");

        AssertJUnit.assertEquals("kicked: the opponent's creatures die", 3, countCardsWithName(game, "Grizzly Bears", ZoneType.Graveyard));
    }

    @Test
    public void testDesolationGiantSparesTheAisCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Mountain", 2, ai);
        addCards("Plains", 2, ai);
        addCards("Grizzly Bears", 2, ai);
        playTurnWith(game, ai, "Desolation Giant");

        AssertJUnit.assertEquals("not cast over its own creatures", 2, countCardsWithName(game, "Grizzly Bears", ZoneType.Battlefield));
    }

    @Test
    public void testDesolationGiantAsABodyOnAnEmptyBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Mountain", 4, ai);
        playTurnWith(game, ai, "Desolation Giant");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Desolation Giant", ZoneType.Battlefield));
    }

    @Test
    public void testSearingRaysHitsTheOpponentsColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 3, ai);
        addCard("Hill Giant", ai);
        addCards("Grizzly Bears", 3, opponent);
        playTurnWith(game, ai, "Searing Rays");

        AssertJUnit.assertEquals("3 green creatures: 3 damage", 17, opponent.getLife());
        AssertJUnit.assertEquals(20, ai.getLife());
    }

    @Test
    public void testSearingRaysNotForAnEvenCount() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Mountain", 3, ai);
        addCard("Grizzly Bears", ai);
        addCard("Grizzly Bears", opponent);
        playTurnWith(game, ai, "Searing Rays");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Searing Rays", ZoneType.Hand));
    }

    @Test
    public void testDeathBombTradesATokenForTheirBestCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Swamp", 4, ai);
        addToken("g_1_1_saproling", ai);
        addCard("Serra Angel", opponent);
        playTurnWith(game, ai, "Death Bomb");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Serra Angel", ZoneType.Graveyard));
    }

    @Test
    public void testWinnowNeedsADuplicate() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card winnow = addCardToZone("Winnow", ai, ZoneType.Hand);
        addCards("Plains", 2, ai);
        addCard("Serra Angel", opponent);
        addCard("Grizzly Bears", opponent);
        SpellAbility sa = mainPhase(game, ai, winnow);

        AssertJUnit.assertFalse("no permanent shares a name: Winnow would only draw", willCast(ai, sa));
    }

    @Test
    public void testWinnowTakesADuplicate() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Plains", 2, ai);
        addCards("Serra Angel", 2, opponent);
        playTurnWith(game, ai, "Winnow");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Serra Angel", ZoneType.Graveyard));
    }

    @Test
    public void testTeferisCareTradesItselfForTheirEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card care = addCard("Teferi's Care", ai);
        addCard("Plains", ai);
        addCard("Collective Restraint", opponent);
        SpellAbility sa = care.getSpellAbilities().stream().filter(s -> s.isActivatedAbility() && s.getPayCosts().hasSpecificCostType(forge.game.cost.CostSacrifice.class)).findFirst().get();
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertTrue(willCast(ai, sa));
    }

    @Test
    public void testRecklessAssaultKillsAnElf() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card assault = addCard("Reckless Assault", ai);
        addCard("Mountain", ai);
        addCard("Llanowar Elves", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);

        AssertJUnit.assertTrue(willCast(ai, activated(assault)));
    }

    @Test
    public void testRecklessAssaultKeepsItsLifeWhenLow() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card assault = addCard("Reckless Assault", ai);
        addCard("Mountain", ai);
        addCard("Llanowar Elves", opponent);
        ai.setLife(3, null);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);

        AssertJUnit.assertFalse(willCast(ai, activated(assault)));
    }

    @Test
    public void testSurpriseDeploymentAddsABlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card deployment = addCardToZone("Surprise Deployment", ai, ZoneType.Hand);
        addCardToZone("Hill Giant", ai, ZoneType.Hand);
        addCards("Plains", 4, ai);
        Card bears = addCard("Grizzly Bears", opponent);
        bears.setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, opponent);
        game.getAction().checkStateEffects(true);
        Combat combat = new Combat(opponent);
        combat.addAttacker(bears, ai);
        game.getPhaseHandler().setCombat(combat);

        AssertJUnit.assertTrue(willCast(ai, deployment.getFirstSpellAbility()));
    }

    @Test
    public void testHeroicDefianceOnACreatureOfAMinorColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card bears = addCard("Grizzly Bears", ai);
        addCards("Plains", 2, ai);
        addCards("Benalish Trapper", 3, opponent);
        playTurnWith(game, ai, "Heroic Defiance");

        AssertJUnit.assertTrue(bears.isEnchantedBy("Heroic Defiance"));
        AssertJUnit.assertEquals(5, bears.getNetPower());
    }

    private SpellAbility activated(Card card) {
        return card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
    }

    private SpellAbility mainPhase(Game game, Player ai, Card card) {
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return card.getFirstSpellAbility();
    }

    private boolean willCast(Player ai, SpellAbility sa) {
        sa.setActivatingPlayer(ai);
        for (SpellAbility version : ComputerUtilAbility.getOriginalAndAltCostAbilities(List.of(sa), ai)) {
            if (SpellApiToAi.Converter.get(version).canPlayWithSubs(ai, version).willingToPlay()) {
                return true;
            }
        }
        return false;
    }

    private void playTurnWith(Game game, Player ai, String spell) {
        addCardToZone(spell, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);
    }
}
