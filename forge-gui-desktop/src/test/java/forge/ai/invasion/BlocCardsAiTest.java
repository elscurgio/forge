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

/** Invasion bloc cards outside the Career AI decks: each test gives the AI a board where the card is worth playing. */
public class BlocCardsAiTest extends AITest {

    @Test
    public void testLightningDartKillsAWhiteCreature() {
        Game game = initAndCreateGame();
        Player opponent = game.getPlayers().get(0);
        Card angel = addCard("Serra Angel", opponent);
        SpellAbility dart = dartOnTheOpponentsEndStep(game);

        AssertJUnit.assertTrue(willCast(game.getPlayers().get(1), dart));
        AssertJUnit.assertTrue(dart.getTargets().contains(angel));
    }

    @Test
    public void testLightningDartAgainstWhiteKeepsItsBonusTarget() {
        Game game = initAndCreateGame();
        Player opponent = game.getPlayers().get(0);
        Card trapper = addCard("Benalish Trapper", opponent);
        addCard("Llanowar Elves", opponent);
        SpellAbility dart = dartOnTheOpponentsEndStep(game);

        AssertJUnit.assertTrue(willCast(game.getPlayers().get(1), dart));
        AssertJUnit.assertTrue("4 damage to the white creature, not 1 to the Elves", dart.getTargets().contains(trapper));
    }

    @Test
    public void testLightningDartAgainstWhiteWaitsForAWhiteCreature() {
        Game game = initAndCreateGame();
        Player opponent = game.getPlayers().get(0);
        addCard("Divine Presence", opponent);
        addCard("Llanowar Elves", opponent);
        SpellAbility dart = dartOnTheOpponentsEndStep(game);

        AssertJUnit.assertFalse("a white deck: save it for a white or blue creature", willCast(game.getPlayers().get(1), dart));
    }

    @Test
    public void testLightningDartKillsAOneToughnessCreatureOfAnotherDeck() {
        Game game = initAndCreateGame();
        Player opponent = game.getPlayers().get(0);
        Card elves = addCard("Llanowar Elves", opponent);
        SpellAbility dart = dartOnTheOpponentsEndStep(game);

        AssertJUnit.assertTrue(willCast(game.getPlayers().get(1), dart));
        AssertJUnit.assertTrue(dart.getTargets().contains(elves));
    }

    @Test
    public void testLightningDartDoesNotPingWhatItCantKill() {
        Game game = initAndCreateGame();
        addCard("Grizzly Bears", game.getPlayers().get(0));
        SpellAbility dart = dartOnTheOpponentsEndStep(game);

        AssertJUnit.assertFalse(willCast(game.getPlayers().get(1), dart));
    }

    private SpellAbility dartOnTheOpponentsEndStep(Game game) {
        Player ai = game.getPlayers().get(1);
        Card dart = addCardToZone("Lightning Dart", ai, ZoneType.Hand);
        addCards("Mountain", 2, ai);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));
        game.getAction().checkStateEffects(true);
        return dart.getFirstSpellAbility();
    }

    @Test
    public void testHullBreachTakesAnArtifactAndAnEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCard("Phyrexian Altar", opponent);
        addCard("Collective Restraint", opponent);
        addCard("Mountain", ai);
        addCard("Forest", ai);
        playTurnWith(game, ai, "Hull Breach");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Phyrexian Altar", ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Collective Restraint", ZoneType.Graveyard));
    }

    @Test
    public void testMorgueToadIsNotSacrificedForAnyMana() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Morgue Toad", ai);
        addCard("Forest", ai);
        playTurnWith(game, ai, "Grizzly Bears");

        AssertJUnit.assertEquals("the Toad is not mana for a Bears", 1, countCardsWithName(game, "Morgue Toad", ZoneType.Battlefield));
    }

    @Test
    public void testPlaneswalkersFuryHitsAHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card fury = addCard("Planeswalker's Fury", ai);
        addCards("Mountain", 4, ai);
        addCardToZone("Shivan Dragon", opponent, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = fury.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();

        AssertJUnit.assertTrue(willCast(ai, sa));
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
