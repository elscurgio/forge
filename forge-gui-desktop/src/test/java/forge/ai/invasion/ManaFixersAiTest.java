package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.AiController;
import forge.ai.AiPlayDecision;
import forge.ai.ComputerUtilMana;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Color fixers ({1}, {T}: add one mana of any color, and the like): the AI pays a missing color with them, and only
 * when no plain land pays it.
 */
public class ManaFixersAiTest extends AITest {

    @Test
    public void testManaCylixPaysAMissingColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Mana Cylix", ai);
        addCards("Forest", 2, ai);

        AssertJUnit.assertTrue(canPay(game, ai, "Merfolk of the Pearl Trident"));
    }

    @Test
    public void testHelionautPaysAMissingColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Helionaut", ai).setSickness(false);
        addCards("Forest", 2, ai);

        AssertJUnit.assertTrue(canPay(game, ai, "Merfolk of the Pearl Trident"));
    }

    @Test
    public void testChromaticSphereCyclesAtTheEndOfTheOpponentsTurn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sphere = sphereAbility(game, ai);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));

        AssertJUnit.assertEquals(AiPlayDecision.WillPlay, aiFor(ai).canPlaySa(sphere));
    }

    @Test
    public void testChromaticSphereWaitsOnItsOwnTurn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sphere = sphereAbility(game, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertNotSame(AiPlayDecision.WillPlay, aiFor(ai).canPlaySa(sphere));
    }

    @Test
    public void testBogInitiateTurnsGenericManaIntoBlack() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Bog Initiate", ai).setSickness(false);
        addCards("Forest", 3, ai);

        AssertJUnit.assertTrue(canPay(game, ai, "Ravenous Rats"));
    }

    @Test
    public void testCrosissAttendantPaysForItsDragon() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Crosis's Attendant", ai);
        addCards("Forest", 4, ai);

        AssertJUnit.assertTrue(canPay(game, ai, "Crosis, the Purger"));
    }

    @Test
    public void testAttendantIsKeptWhenTheLandsPay() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Crosis's Attendant", ai);
        addCards("Forest", 6, ai);
        castOnItsTurn(game, ai, "Kavu Howler");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Kavu Howler", ZoneType.Battlefield));
        AssertJUnit.assertEquals("six Forests pay a 6-drop", 1, countCardsWithName(game, "Crosis's Attendant", ZoneType.Battlefield));
    }

    @Test
    public void testCrosissAttendantIsKeptForASmallerSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Crosis's Attendant", ai);
        addCard("Forest", ai);

        AssertJUnit.assertFalse("a 5-drop is not sacrificed for a 3-drop", canPay(game, ai, "Recoil"));
    }

    @Test
    public void testKeepsTheCylixWhenALandPays() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card cylix = addCard("Mana Cylix", ai);
        addCard("Island", ai);
        addCard("Forest", ai);
        castOnItsTurn(game, ai, "Merfolk of the Pearl Trident");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Merfolk of the Pearl Trident", ZoneType.Battlefield));
        AssertJUnit.assertTrue("the Island pays, not the Cylix", cylix.isUntapped());
    }

    @Test
    public void testKeepsTheAttendantWhenLandsPay() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Crosis's Attendant", ai);
        addCards("Forest", 2, ai);
        castOnItsTurn(game, ai, "Grizzly Bears");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Grizzly Bears", ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Crosis's Attendant", ZoneType.Battlefield));
    }

    @Test
    public void testCastsASpellThroughTheCylix() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Mana Cylix", ai);
        addCards("Forest", 2, ai);
        castOnItsTurn(game, ai, "Merfolk of the Pearl Trident");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Merfolk of the Pearl Trident", ZoneType.Battlefield));
    }

    /** Chromatic Sphere draws a card, so it is not a mana ability (CR 605.1a): it is activated on its own, not to pay. */
    private SpellAbility sphereAbility(Game game, Player ai) {
        Card sphere = addCard("Chromatic Sphere", ai);
        addCard("Forest", ai);
        fillLibrary(ai, 10);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = sphere.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private AiController aiFor(Player ai) {
        return ((PlayerControllerAi) ai.getController()).getAi();
    }

    private boolean canPay(Game game, Player ai, String spell) {
        Card card = addCardToZone(spell, ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = card.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return ComputerUtilMana.canPayManaCost(sa, ai, 0, false);
    }

    private void castOnItsTurn(Game game, Player ai, String spell) {
        addCardToZone(spell, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);
    }
}
