package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.ColorTricks;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Invasion cards the AI never cast in the bench although they had no marker (class B). */
public class ClassBAiTest extends AITest {

    @Test
    public void testMeddlingMageNamesASpellTheOpponentPlayed() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCard("Plains", ai);
        addCard("Island", ai);
        addCardToZone("Lightning Bolt", opponent, ZoneType.Graveyard);
        playTurnWith(game, ai, "Meddling Mage");

        Card mage = game.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Meddling Mage")).findFirst().orElse(null);
        AssertJUnit.assertNotNull("Meddling Mage is cast", mage);
        AssertJUnit.assertTrue(mage.getNamedCards().contains("Lightning Bolt"));
    }

    @Test
    public void testAlliedStrategiesDrawsForItsDomain() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        for (String basic : new String[] {"Plains", "Island", "Swamp", "Mountain", "Forest"}) {
            addCard(basic, ai);
        }
        playTurnWith(game, ai, "Allied Strategies");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Allied Strategies", ZoneType.Graveyard));
        AssertJUnit.assertEquals("five cards for five basic types", 5, ai.getCardsIn(ZoneType.Hand).size());
    }

    @Test
    public void testDesolationAngelKickedAgainstMoreLands() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Swamp", 5, ai);
        addCards("Plains", 2, ai);
        addCards("Forest", 8, opponent);
        playTurnWith(game, ai, "Desolation Angel");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Desolation Angel", ZoneType.Battlefield));
        AssertJUnit.assertEquals("kicked: every land goes", 0, opponent.getLandsInPlay().size());
    }

    @Test
    public void testDesolationAngelNotUnkicked() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Swamp", 6, ai);
        playTurnWith(game, ai, "Desolation Angel");

        AssertJUnit.assertEquals("unkicked it would destroy only the AI's lands", 1, countCardsWithName(game, "Desolation Angel", ZoneType.Hand));
    }

    @Test
    public void testHonorableScoutGainsLifeFromRedCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCard("Plains", ai);
        addCard("Raging Kavu", opponent);
        playTurnWith(game, ai, "Honorable Scout");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Honorable Scout", ZoneType.Battlefield));
        AssertJUnit.assertEquals(22, ai.getLife());
    }

    @Test
    public void testBloodfireKavuSweepsThreeBears() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card kavu = addCard("Bloodfire Kavu", ai);
        addCard("Mountain", ai);
        addCards("Grizzly Bears", 3, opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, kavu));
    }

    @Test
    public void testBloodfireKavuSparesAnEvenBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card kavu = addCard("Bloodfire Kavu", ai);
        addCard("Mountain", ai);
        addCards("Grizzly Bears", 2, ai);
        addCards("Grizzly Bears", 2, opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willActivate(ai, kavu));
    }

    @Test
    public void testRootGreevilDestroysAWorthyEnchantment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card greevil = addCard("Root Greevil", ai);
        greevil.setSickness(false);
        addCards("Forest", 3, ai);
        Card cloak = addCard("Armadillo Cloak", opponent);
        cloak.attachToEntity(addCard("Grizzly Bears", opponent), null);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willActivate(ai, greevil));
        String color = ColorTricks.takePlanned(greevil).toLowerCase();
        AssertJUnit.assertTrue("a color of the Cloak: " + color, color.equals("green") || color.equals("white"));
    }

    @Test
    public void testRootGreevilKeepsItselfForAFertileGround() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card greevil = addCard("Root Greevil", ai);
        greevil.setSickness(false);
        addCards("Forest", 3, ai);
        addCard("Fertile Ground", opponent).attachToEntity(addCard("Forest", opponent), null);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willActivate(ai, greevil));
    }

    private boolean willActivate(Player ai, Card card) {
        SpellAbility sa = card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        sa.setActivatingPlayer(ai);
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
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
