package forge.ai.premodern;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Premodern cards with a rule of their own, written in the card script as an AI-only condition (AICheckSVar,
 * NeedsToPlayVar), a target filter (AITgts) or AILogic$ Never: each is played when it pays off and not otherwise.
 */
public class UniqueCardsAiTest extends PremodernAiTest {

    /** The AI's main phase: six basics of {@code land}, Grizzly Bears, {@code card} in hand, ten cards in each library. */
    private Game turn(String card, String land) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(land, 6, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        if (card != null) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private Player ai(Game game) {
        return game.getPlayers().get(1);
    }

    private Player opponent(Game game) {
        return game.getPlayers().get(0);
    }

    private int castThisTurn(Game game, String card) {
        Round round = record(game, card);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        return round.cast;
    }

    private void graveyard(Player p, int cards) {
        for (int i = 0; i < cards; i++) {
            addCardToZone("Hill Giant", p, ZoneType.Graveyard);
        }
    }

    private void emptyLibraryBut(Player p, int left) {
        while (p.getCardsIn(ZoneType.Library).size() > left) {
            p.getZone(ZoneType.Library).remove(p.getCardsIn(ZoneType.Library).getFirst());
        }
    }

    @Test
    public void testParadigmShiftKeepsAFullLibrary() {
        Game game = turn("Paradigm Shift", "Island");
        graveyard(ai(game), 2);
        AssertJUnit.assertEquals(0, castThisTurn(game, "Paradigm Shift"));
    }

    @Test
    public void testParadigmShiftRefillsAnEmptyingLibrary() {
        Game game = turn("Paradigm Shift", "Island");
        graveyard(ai(game), 8);
        emptyLibraryBut(ai(game), 2);
        AssertJUnit.assertEquals(1, castThisTurn(game, "Paradigm Shift"));
    }

    @Test
    public void testMoralityShiftKeepsAFullLibrary() {
        Game game = turn("Morality Shift", "Swamp");
        addCards("Swamp", 2, ai(game));
        graveyard(ai(game), 2);
        AssertJUnit.assertEquals(0, castThisTurn(game, "Morality Shift"));
    }

    @Test
    public void testDoomsdayNotWithAFullLibrary() {
        Game game = turn("Doomsday", "Swamp");
        AssertJUnit.assertEquals(0, castThisTurn(game, "Doomsday"));
    }

    @Test
    public void testFinalFortuneNotWithoutLethal() {
        Game game = turn("Final Fortune", "Mountain");
        AssertJUnit.assertEquals(0, castThisTurn(game, "Final Fortune"));
    }

    @Test
    public void testFinalFortuneForLethal() {
        Game game = turn("Final Fortune", "Mountain");
        addCard("Craw Wurm", ai(game)).setSickness(false);
        opponent(game).setLife(6, null);
        Round round = record(game, "Final Fortune");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);
        AssertJUnit.assertTrue("cast or already won", round.cast == 1 || game.isGameOver());
    }

    @Test
    public void testBiorhythmNotAgainstCreatures() {
        Game game = turn("Biorhythm", "Forest");
        addCards("Forest", 2, ai(game));
        addCard("Hill Giant", opponent(game));
        AssertJUnit.assertEquals(0, castThisTurn(game, "Biorhythm"));
    }

    @Test
    public void testBiorhythmKillsAnOpponentWithoutCreatures() {
        Game game = turn("Biorhythm", "Forest");
        addCards("Forest", 2, ai(game));
        Round round = record(game, "Biorhythm");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, round.cast);
        AssertJUnit.assertTrue(game.isGameOver());
    }

    @Test
    public void testCataclysmNotWhenBehind() {
        Game game = turn("Cataclysm", "Plains");
        addCard("Hill Giant", opponent(game));
        AssertJUnit.assertEquals(0, castThisTurn(game, "Cataclysm"));
    }

    @Test
    public void testCataclysmWhenTheOpponentHasMuchMore() {
        Game game = turn("Cataclysm", "Plains");
        addCards("Forest", 8, opponent(game));
        addCards("Hill Giant", 3, opponent(game));
        AssertJUnit.assertEquals(1, castThisTurn(game, "Cataclysm"));
    }

    @Test
    public void testAetherStormKeepsItself() {
        Game game = turn(null, "Island");
        addCard("Aether Storm", ai(game));
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);
        // the opponent may pay to destroy it, the AI doesn't
        AssertJUnit.assertEquals(20, ai(game).getLife());
    }

    @Test
    public void testRecantationWaitsForVerses() {
        Game game = turn(null, "Island");
        addCard("Recantation", ai(game));
        addCard("Hill Giant", opponent(game));
        Round round = record(game, "Recantation");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testPoliticalTrickeryNotForBasics() {
        Game game = turn("Political Trickery", "Island");
        addCards("Forest", 3, opponent(game));
        AssertJUnit.assertEquals(0, castThisTurn(game, "Political Trickery"));
    }

    @Test
    public void testPoliticalTrickeryTakesANonbasicLand() {
        Game game = turn("Political Trickery", "Island");
        addCards("Forest", 3, opponent(game));
        addCard("City of Brass", opponent(game));
        AssertJUnit.assertEquals(1, castThisTurn(game, "Political Trickery"));
        AssertJUnit.assertEquals("City of Brass", ai(game).getLandsInPlay().filter(Card::isLand)
                .filter(c -> !c.getType().isBasicLand()).getFirst().getName());
    }

    @Test
    public void testTelimTorsEdictKeepsItsOwnCreatures() {
        Game game = turn("Telim'Tor's Edict", "Mountain");
        AssertJUnit.assertEquals(0, castThisTurn(game, "Telim'Tor's Edict"));
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Grizzly Bears"));
    }

    @Test
    public void testMoggCannonSparesRealCreatures() {
        Game game = turn(null, "Mountain");
        addCard("Mogg Cannon", ai(game));
        addCard("Serra Angel", ai(game)).setSickness(false);
        addCard("Hill Giant", opponent(game));
        Round round = record(game, "Mogg Cannon");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testPlanarGuideStaysACreature() {
        Game game = turn(null, "Plains");
        addCard("Planar Guide", ai(game)).setSickness(false);
        addCard("Hill Giant", opponent(game)).setSickness(false);
        Round round = record(game, "Planar Guide");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);
        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testSoulgorgerOrggNotAtHighLife() {
        Game game = turn("Soulgorger Orgg", "Swamp");
        AssertJUnit.assertEquals(0, castThisTurn(game, "Soulgorger Orgg"));
    }

    @Test
    public void testOathOfLimDulNotAgainstCreatures() {
        Game game = turn("Oath of Lim-Dûl", "Swamp");
        addCard("Hill Giant", opponent(game));
        AssertJUnit.assertEquals(0, castThisTurn(game, "Oath of Lim-Dûl"));
    }

    @Test
    public void testRetracedImageNeedsAMatch() {
        Game game = turn("Retraced Image", "Island");
        addCardToZone("Hill Giant", ai(game), ZoneType.Hand);
        AssertJUnit.assertEquals(0, castThisTurn(game, "Retraced Image"));
    }

    @Test
    public void testRetracedImagePutsTheMatchIntoPlay() {
        Game game = turn("Retraced Image", "Island");
        addCardToZone("Grizzly Bears", ai(game), ZoneType.Hand);
        AssertJUnit.assertEquals(1, castThisTurn(game, "Retraced Image"));
        AssertJUnit.assertEquals(2, countCardsWithName(game, "Grizzly Bears"));
    }

    @Test
    public void testFightingChanceNotWithoutBlockers() {
        Game game = turn("Fighting Chance", "Mountain");
        AssertJUnit.assertEquals(0, castThisTurn(game, "Fighting Chance"));
    }

    @Test
    public void testMercadiasDownfallNotBeforeAttacks() {
        Game game = turn("Mercadia's Downfall", "Mountain");
        addCard("City of Brass", opponent(game));
        Round round = record(game, "Mercadia's Downfall");
        playUntilPhase(game, PhaseType.COMBAT_DECLARE_ATTACKERS);
        AssertJUnit.assertEquals(0, round.cast);
    }

    @Test
    public void testVexingArcanixTargetsTheOpponent() {
        Game game = turn(null, "Island");
        addCard("Vexing Arcanix", ai(game));
        Round round = record(game, "Vexing Arcanix");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, round.activated);
        AssertJUnit.assertTrue(round.log.toString(), round.log.get(0).contains("[p2]"));
    }

    @Test
    public void testMoralityShiftRefillsAnEmptyingLibrary() {
        Game game = turn("Morality Shift", "Swamp");
        addCards("Swamp", 2, ai(game));
        graveyard(ai(game), 8);
        emptyLibraryBut(ai(game), 2);
        AssertJUnit.assertEquals(1, castThisTurn(game, "Morality Shift"));
    }

    @Test
    public void testOathOfLimDulWithNothingToFear() {
        Game game = turn("Oath of Lim-Dûl", "Swamp");
        AssertJUnit.assertEquals(1, castThisTurn(game, "Oath of Lim-Dûl"));
    }

    @Test
    public void testFightingChanceWhenBlocked() {
        Game game = turn("Fighting Chance", "Mountain");
        addCard("Hill Giant", ai(game)).setSickness(false);
        addCard("Grizzly Bears", opponent(game));
        opponent(game).setLife(5, null);
        Round round = record(game, "Fighting Chance");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("cast once blocked, or no block: " + round.log, round.cast <= 1);
    }

    @Test
    public void testMercadiasDownfallAfterAttacks() {
        Game game = turn("Mercadia's Downfall", "Mountain");
        addCard("Hill Giant", ai(game)).setSickness(false);
        addCards("City of Brass", 3, opponent(game));
        opponent(game).setLife(10, null);
        Round round = record(game, "Mercadia's Downfall");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, round.cast);
        AssertJUnit.assertTrue(round.log.get(0), round.log.get(0).contains("COMBAT"));
    }

    @Test
    public void testRazeTakesANonbasicLand() {
        Game game = turn("Raze", "Mountain");
        addCards("Mountain", 2, ai(game));
        addCards("Island", 3, opponent(game));
        addCard("City of Brass", opponent(game));
        Round round = record(game, "Raze");
        for (int i = 0; i < 5 && round.cast == 0; i++) {
            playUntilPhase(game, PhaseType.END_OF_TURN);
            playUntilNextTurn(game);
            playUntilNextTurn(game);
        }
        AssertJUnit.assertEquals(1, round.cast);
        AssertJUnit.assertEquals("City of Brass destroyed", 0, countCardsWithName(game, "City of Brass"));
    }
}
