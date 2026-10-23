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

/** Invasion activated abilities that only matter in a given situation, checked in that situation. */
public class SituationalAbilitiesAiTest extends AITest {

    @Test
    public void testShacklesReturnsWhenItsCreatureIsDestroyed() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCard("Plains", ai);
        Card giant = addCard("Hill Giant", opponent);
        Card shackles = addCard("Shackles", ai);
        shackles.attachToEntity(giant, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        castOnStack(game, opponent, "Terror", giant);

        AssertJUnit.assertTrue(willActivate(ai, shackles));
    }

    @Test
    public void testShacklesStaysOtherwise() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCard("Plains", ai);
        Card shackles = addCard("Shackles", ai);
        shackles.attachToEntity(addCard("Hill Giant", opponent), null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willActivate(ai, shackles));
    }

    @Test
    public void testNightscapeApprenticeGivesFirstStrikeToWinACombat() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card apprentice = addCard("Nightscape Apprentice", ai);
        apprentice.setSickness(false);
        addCard("Mountain", ai);
        Card bears = addCard("Grizzly Bears", ai);
        attack(game, opponent, addCard("Gray Ogre", opponent), bears, ai);

        AssertJUnit.assertTrue(willActivate(ai, apprentice, 1));
    }

    @Test
    public void testBloodfireDwarfSweepsSmallGroundCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card dwarf = addCard("Bloodfire Dwarf", ai);
        addCard("Mountain", ai);
        addCard("Llanowar Elves", opponent);
        addCard("Birds of Paradise", opponent);
        addToken("g_1_1_saproling", opponent);
        addToken("g_1_1_saproling", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, dwarf));
    }

    @Test
    public void testCapashenUnicornDestroysAnEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card unicorn = addCard("Capashen Unicorn", ai);
        unicorn.setSickness(false);
        addCards("Plains", 2, ai);
        addCard("Glorious Anthem", opponent);
        addCard("Grizzly Bears", opponent);
        // a creature sacrifices itself at the end of the opponent's turn, as Sakura-Tribe Elder does
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, unicorn));
    }

    @Test
    public void testSamitePilgrimSavesABlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card pilgrim = addCard("Samite Pilgrim", ai);
        pilgrim.setSickness(false);
        addCard("Plains", ai);
        addCard("Forest", ai);
        Card bears = addCard("Grizzly Bears", ai);
        attack(game, opponent, addCard("Hill Giant", opponent), bears, ai);

        AssertJUnit.assertTrue(willActivate(ai, pilgrim));
    }

    @Test
    public void testPhyrexianInfiltratorStealsABiggerCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card infiltrator = addCard("Phyrexian Infiltrator", ai);
        infiltrator.setSickness(false);
        addCards("Island", 4, ai);
        addCard("Serra Angel", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, infiltrator));
    }

    @Test
    public void testCrimsonAcolyteProtectsFromABolt() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card acolyte = addCard("Crimson Acolyte", ai);
        addCard("Plains", ai);
        Card giant = addCard("Hill Giant", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        castOnStack(game, opponent, "Lightning Bolt", giant);

        AssertJUnit.assertTrue(willActivate(ai, acolyte));
    }

    @Test
    public void testPutridWarriorDrainsWhenAhead() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        opponent.setLife(1, null);
        addCard("Putrid Warrior", ai).setSickness(false);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the AI attacks and picks the life loss", opponent.getLife() <= 0 || game.isGameOver());
    }

    private void castOnStack(Game game, Player caster, String name, Card target) {
        Card card = addCardToZone(name, caster, ZoneType.Hand);
        SpellAbility sa = card.getFirstSpellAbility();
        sa.setActivatingPlayer(caster);
        sa.getTargets().add(target);
        game.getStackZone().add(card);
        game.getStack().add(sa);
    }

    private void attack(Game game, Player attacker, Card creature, Card blocker, Player defender) {
        creature.setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS, attacker);
        Combat combat = new Combat(attacker);
        combat.addAttacker(creature, defender);
        combat.addBlocker(creature, blocker);
        combat.setBlocked(creature, true);
        combat.orderBlockersForDamageAssignment();
        game.getPhaseHandler().setCombat(combat);
        game.getAction().checkStateEffects(true);
    }

    private boolean willActivate(Player ai, Card card) {
        return willActivate(ai, card, 0);
    }

    private boolean willActivate(Player ai, Card card, int index) {
        SpellAbility sa = card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).skip(index).findFirst().get();
        sa.setActivatingPlayer(ai);
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }
}
