package forge.ai.invasion;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Smoke tests for Invasion bloc cards: with the card in hand and mana of every color, the AI plays it on its turn.
 * A card the AI never casts (AI:RemoveDeck:All) fails here.
 */
public class InvasionSmokeTest extends AITest {
    private static final String[] BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest"};

    @DataProvider(name = "permanents")
    public static Object[][] permanents() {
        return names(
                // control: a vanilla creature the AI always casts
                "Grizzly Bears",
                // mana
                "Fertile Ground", "Nomadic Elf", "Helionaut", "Ceta Disciple", "Bog Initiate",
                "Crosis's Attendant", "Darigaaz's Attendant", "Dromar's Attendant", "Rith's Attendant", "Treva's Attendant",
                // colors and land types
                "Tidal Visionary", "Rainbow Crow", "Metathran Transport", "Aurora Griffin", "Blind Seer", "Vodalian Mystic",
                "Root Greevil", "Dream Thrush", "Sea Snidd", "Reef Shaman", "Slimy Kavu", "Kavu Recluse", "Tundra Kavu",
                // other creatures whose ability alone is the problem
                "Putrid Warrior", "Radiant Kavu", "Mirrorwood Treefolk",
                // cards with rule tests of their own
                "Goblin Legionnaire", "Mana Cylix", "Chromatic Sphere",
                // creatures whose ability is checked by the bench
                "Alpha Kavu", "Quagmire Druid", "Nightscape Apprentice", "Guard Dogs",
                // bloc cards outside the Career AI decks
                "Sunscape Apprentice", "Atalya, Samite Master", "Samite Elder", "Ertai, the Corrupted",
                "Nemata, Grove Guardian", "Morgue Toad", "Planeswalker's Fury");
    }

    @DataProvider(name = "sacrificeLands")
    public static Object[][] sacrificeLands() {
        return names("Ancient Spring", "Geothermal Crevice", "Irrigation Ditch", "Sulfur Vent", "Tinder Farm", "Keldon Necropolis",
                "Forsaken City", "Meteor Crater");
    }

    private static Object[][] names(String... names) {
        Object[][] rows = new Object[names.length][];
        for (int i = 0; i < names.length; i++) {
            rows[i] = new Object[] {names[i]};
        }
        return rows;
    }

    @Test(dataProvider = "permanents")
    public void testAiCastsIt(String name) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        setUpTurn(game, ai, name);

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);

        // a card is a new object in each zone, so look it up by name
        AssertJUnit.assertEquals(name + " should be cast", 1, countCardsWithName(game, name, ZoneType.Battlefield));
    }

    @Test(dataProvider = "sacrificeLands")
    public void testAiPlaysTheLandAndKeepsIt(String name) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        setUpTurn(game, ai, name);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(name + " should be played and not sacrificed", 1,
                countCardsWithName(game, name, ZoneType.Battlefield));
    }

    /** The AI's first main phase, the card in hand, two untapped basics of each type and a library to draw from. */
    private void setUpTurn(Game game, Player ai, String name) {
        for (String basic : BASICS) {
            addCards(basic, 2, ai);
        }
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        addCardToZone(name, ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
    }
}
