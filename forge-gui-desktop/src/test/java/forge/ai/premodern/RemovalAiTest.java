package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Removal and sweepers with a narrow target or a variable cost, on a board where they pay off. */
public class RemovalAiTest extends PremodernAiTest {

    /** The AI's main phase with eight basics of {@code land}, Grizzly Bears and {@code card} in hand. */
    private Game turn(String card, String land) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(land, 8, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCardToZone(card, ai, ZoneType.Hand);
        addCardToZone("Island", ai, ZoneType.Hand);
        addCardToZone("Island", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private Player opp(Game game) {
        return game.getPlayers().get(0);
    }

    private int cast(Game game, String card) {
        Round round = record(game, card);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);
        return round.cast;
    }

    @Test
    public void testRhysticLightning() {
        Game game = turn("Rhystic Lightning", "Mountain");
        addCard("Hill Giant", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Rhystic Lightning"));
    }

    @Test
    public void testMeltdown() {
        Game game = turn("Meltdown", "Mountain");
        addCard("Howling Mine", opp(game));
        addCard("Icy Manipulator", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Meltdown"));
    }

    @Test
    public void testSeedsOfInnocence() {
        Game game = turn("Seeds of Innocence", "Forest");
        addCard("Icy Manipulator", opp(game));
        addCard("Howling Mine", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Seeds of Innocence"));
    }

    @Test
    public void testTropicalStorm() {
        Game game = turn("Tropical Storm", "Forest");
        addCard("Serra Angel", opp(game));
        addCard("Air Elemental", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Tropical Storm"));
    }

    @Test
    public void testSickeningDreams() {
        Game game = turn("Sickening Dreams", "Swamp");
        addCards("Llanowar Elves", 3, opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Sickening Dreams"));
    }

    @Test
    public void testHauntingMisery() {
        Game game = turn("Haunting Misery", "Swamp");
        for (int i = 0; i < 4; i++) {
            addCardToZone("Hill Giant", game.getPlayers().get(1), ZoneType.Graveyard);
        }
        opp(game).setLife(4, null);
        AssertJUnit.assertEquals(1, cast(game, "Haunting Misery"));
    }

    @Test
    public void testRepentance() {
        Game game = turn("Repentance", "Plains");
        addCard("Craw Wurm", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Repentance"));
    }

    @Test
    public void testRepentanceNotOnASmallCreature() {
        Game game = turn("Repentance", "Plains");
        addCard("Wall of Stone", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Repentance"));
    }

    @Test
    public void testWaveOfReckoning() {
        Game game = turn("Wave of Reckoning", "Plains");
        addCard("Craw Wurm", opp(game));
        addCard("Hill Giant", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Wave of Reckoning"));
    }

    @Test
    public void testWaveOfReckoningNotAgainstWalls() {
        Game game = turn("Wave of Reckoning", "Plains");
        addCard("Wall of Stone", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Wave of Reckoning"));
    }

    @Test
    public void testReignOfTerror() {
        Game game = turn("Reign of Terror", "Swamp");
        addCard("Craw Wurm", opp(game));
        addCard("Llanowar Elves", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Reign of Terror"));
    }

    @Test
    public void testReignOfTerrorNotOnItsOwnGreenArmy() {
        Game game = turn("Reign of Terror", "Swamp");
        addCards("Craw Wurm", 2, game.getPlayers().get(1));
        addCard("Llanowar Elves", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Reign of Terror"));
        AssertJUnit.assertEquals(2, countCardsWithName(game, "Craw Wurm"));
    }

    @Test
    public void testCalmingVerse() {
        Game game = turn("Calming Verse", "Forest");
        addCard("Glorious Anthem", opp(game));
        addCard("Bad Moon", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Calming Verse"));
    }

    @Test
    public void testCalmingVerseKeepsItsOwnEnchantments() {
        Game game = turn("Calming Verse", "Forest");
        addCard("Glorious Anthem", opp(game));
        addCard("Glorious Anthem", game.getPlayers().get(1));
        addCard("Crusade", game.getPlayers().get(1));
        AssertJUnit.assertEquals(0, cast(game, "Calming Verse"));
    }

    @Test
    public void testDregsOfSorrow() {
        Game game = turn("Dregs of Sorrow", "Swamp");
        addCard("Serra Angel", opp(game));
        addCard("Hill Giant", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Dregs of Sorrow"));
        AssertJUnit.assertEquals("both destroyed", 0, countCardsWithName(game, "Serra Angel") + countCardsWithName(game, "Hill Giant"));
    }

    @Test
    public void testDominate() {
        Game game = turn("Dominate", "Island");
        addCard("Hill Giant", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Dominate"));
        AssertJUnit.assertEquals("the Giant is ours", 1, game.getPlayers().get(1).getCreaturesInPlay().filter(c -> c.getName().equals("Hill Giant")).size());
    }

    @Test
    public void testFireCovenant() {
        Game game = turn("Fire Covenant", "Swamp");
        addCards("Mountain", 2, game.getPlayers().get(1));
        addCard("Serra Angel", opp(game));
        String decision = decisionFor(game, "Fire Covenant");
        AssertJUnit.assertEquals(decision, 1, cast(game, "Fire Covenant"));
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Serra Angel"));
        AssertJUnit.assertEquals("pays just the Angel's toughness", 16, game.getPlayers().get(1).getLife());
    }

    @Test
    public void testFireCovenantNotAtLowLife() {
        Game game = turn("Fire Covenant", "Swamp");
        game.getPlayers().get(1).setLife(11, null);
        addCards("Mountain", 2, game.getPlayers().get(1));
        addCard("Serra Angel", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Fire Covenant"));
    }

    @Test
    public void testEndemicPlagueSacrificesTheirType() {
        Game game = turn("Endemic Plague", "Swamp");
        addCard("Llanowar Elves", game.getPlayers().get(1));
        addCards("Balduvian Bears", 3, opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Endemic Plague"));
        AssertJUnit.assertEquals("their Bears die", 0, countCardsWithName(game, "Balduvian Bears"));
        AssertJUnit.assertEquals("the Elves live", 1, countCardsWithName(game, "Llanowar Elves"));
    }

    @Test
    public void testEndemicPlagueNotAgainstItsOwnTribe() {
        Game game = turn("Endemic Plague", "Swamp");
        addCards("Runeclaw Bear", 2, game.getPlayers().get(1));
        addCard("Balduvian Bears", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Endemic Plague"));
    }

    @Test
    public void testLiquidFire() {
        Game game = turn("Liquid Fire", "Mountain");
        addCard("Hill Giant", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Liquid Fire"));
        AssertJUnit.assertEquals("just enough to kill the Giant", 0, countCardsWithName(game, "Hill Giant"));
        AssertJUnit.assertTrue("the rest goes to its controller", opp(game).getLife() <= 18);
    }

    @Test
    public void testFirestorm() {
        Game game = turn("Firestorm", "Mountain");
        addCard("Hill Giant", opp(game));
        addCard("Llanowar Elves", opp(game));
        AssertJUnit.assertEquals(1, cast(game, "Firestorm"));
        AssertJUnit.assertEquals("the Elves die", 0, countCardsWithName(game, "Llanowar Elves"));
    }

    @Test
    public void testFirestormNotWithoutCardsToDiscard() {
        Game game = turn("Firestorm", "Mountain");
        game.getPlayers().get(1).getZone(ZoneType.Hand).removeAllCards(true);
        addCardToZone("Firestorm", game.getPlayers().get(1), ZoneType.Hand);
        addCard("Hill Giant", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Firestorm"));
    }

    @Test
    public void testHailStormKillsTheAttackers() {
        Game game = turn("Hail Storm", "Forest");
        Player ai = game.getPlayers().get(1);
        addCard("Balduvian Bears", opp(game)).setSickness(false);
        addCard("Balduvian Bears", opp(game)).setSickness(false);
        ai.setLife(8, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opp(game));
        Round round = record(game, "Hail Storm");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(round.log.toString(), 1, round.cast);
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Balduvian Bears"));
    }

    @Test
    public void testHailStormNotOnItsOwnTurn() {
        Game game = turn("Hail Storm", "Forest");
        addCard("Balduvian Bears", opp(game));
        AssertJUnit.assertEquals(0, cast(game, "Hail Storm"));
    }
}
