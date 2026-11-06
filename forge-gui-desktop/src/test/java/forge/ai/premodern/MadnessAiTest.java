package forge.ai.premodern;

import forge.ai.ComputerUtil;
import forge.game.Game;
import forge.game.ability.AbilityKey;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * UG Madness (Odyssey Standard), taught from the games the user played with it against the AI's GW Rare Wennie:
 * discard outlets turn madness cards into free or cheap spells.
 */
public class MadnessAiTest extends PremodernAiTest {

    /** The Madness player's main phase with {@code forests} Forests, a Wild Mongrel and {@code hand}. */
    private Game madnessTurn(int forests, String... hand) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Forest", forests, ai);
        addCard("Wild Mongrel", ai).setSickness(false);
        for (String card : hand) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private String discardFor(Game game) {
        Player ai = game.getPlayers().get(1);
        Card mongrel = findCardWithName(game, "Wild Mongrel");
        Card pick = ComputerUtil.getCardPreference(ai, mongrel, "DiscardCost", new CardCollection(ai.getCardsIn(ZoneType.Hand)));
        return pick == null ? null : pick.getName();
    }

    /** Arrogant Wurm's madness costs {2}{G}: with three lands it is the card to discard. */
    @Test
    public void testMadnessCardIsTheDiscard() {
        AssertJUnit.assertEquals("Arrogant Wurm", discardFor(madnessTurn(3, "Arrogant Wurm", "Careful Study")));
    }

    /** With two lands the Wurm can't be cast for its madness cost, so it is not thrown away. */
    @Test
    public void testMadnessCardKeptWhenUnaffordable() {
        AssertJUnit.assertFalse("Arrogant Wurm".equals(discardFor(madnessTurn(2, "Arrogant Wurm", "Careful Study"))));
    }

    /** Madness is now or never: a creature discarded at the opponent's end step is cast right away. */
    @Test
    public void testMadnessCreaturesCastAtTheEndStep() {
        Game game = madnessTurn(3, "Basking Rootwalla", "Arrogant Wurm");
        Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));
        for (String name : new String[] {"Basking Rootwalla", "Arrogant Wurm"}) {
            Card card = ai.getCardsIn(ZoneType.Hand).stream().filter(c -> c.getName().equals(name)).findFirst().get();
            ai.discard(card, null, false, AbilityKey.newMap());
        }
        playUntilPhase(game, PhaseType.CLEANUP);
        AssertJUnit.assertEquals(gameStateToString(game), 1, countCardsWithName(game, "Basking Rootwalla", ZoneType.Battlefield));
        AssertJUnit.assertEquals(gameStateToString(game), 1, countCardsWithName(game, "Arrogant Wurm", ZoneType.Battlefield));
    }

    /**
     * Log 124757, turn 2: one Island and Careful Study, Basking Rootwalla, Deep Analysis in hand, and the AI did nothing.
     * Careful Study pitches Rootwalla (cast for free) and Deep Analysis (flashback later).
     */
    @Test
    public void testCarefulStudyFeedsMadness() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Island", ai);
        for (String card : new String[] {"Wild Mongrel", "Careful Study", "Forest", "Deep Analysis", "Deep Analysis", "Forest", "Basking Rootwalla"}) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        ai.addLandPlayedThisTurn(); // the Island was this turn's land
        Round study = record(game, "Careful Study");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Careful Study should be cast " + gameStateToString(game), 1, study.cast);
        AssertJUnit.assertEquals("Rootwalla discarded and cast " + gameStateToString(game), 1,
                countCardsWithName(game, "Basking Rootwalla", ZoneType.Battlefield));
    }

    /** User's game 1, turn 6: Wild Mongrel attacks unblocked, then pitches Basking Rootwalla and Arrogant Wurm to madness. */
    @Test
    public void testMongrelPitchesMadnessCreaturesInCombat() {
        Game game = madnessTurn(3, "Basking Rootwalla", "Arrogant Wurm");
        Player opp = game.getPlayers().get(0);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(gameStateToString(game), 1, countCardsWithName(game, "Basking Rootwalla", ZoneType.Battlefield));
        AssertJUnit.assertEquals(gameStateToString(game), 1, countCardsWithName(game, "Arrogant Wurm", ZoneType.Battlefield));
        AssertJUnit.assertTrue("the pumped Mongrel hit: " + opp.getLife(), opp.getLife() <= 16);
    }

    /** With mana left at the opponent's end step, an outlet turns a madness creature into a free body. */
    @Test
    public void testAquamoebaPitchesAtTheEndStep() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Forest", 2, ai);
        addCard("Aquamoeba", ai).setSickness(false);
        addCardToZone("Basking Rootwalla", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.CLEANUP);
        AssertJUnit.assertEquals(gameStateToString(game), 1, countCardsWithName(game, "Basking Rootwalla", ZoneType.Battlefield));
    }

    /** User's game 1, turn 9: Intuition at the opponent's end step for Roar of the Wurm, Roar, Deep Analysis, all flashback. */
    @Test
    public void testIntuitionForFlashback() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Island", 2, ai);
        addCards("Forest", 2, ai);
        addCardToZone("Intuition", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        for (String card : new String[] {"Roar of the Wurm", "Roar of the Wurm", "Deep Analysis", "Wild Mongrel", "Aquamoeba"}) {
            addCardToZone(card, ai, ZoneType.Library);
        }
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("Intuition cast " + gameStateToString(game), 1, countCardsWithName(game, "Intuition", ZoneType.Graveyard));
        int flashback = countCardsWithName(game, "Roar of the Wurm", ZoneType.Graveyard) + countCardsWithName(game, "Deep Analysis", ZoneType.Graveyard);
        AssertJUnit.assertEquals("two flashback cards in the graveyard " + gameStateToString(game), 2, flashback);
    }

    /** Log 101054, comment 2: with four lands the discard outlet comes down before Wonder. */
    @Test
    public void testOutletBeforeWonder() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Island", 2, ai);
        addCards("Forest", 2, ai);
        addCardToZone("Wonder", ai, ZoneType.Hand);
        addCardToZone("Wild Mongrel", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        ai.addLandPlayedThisTurn();
        Round mongrel = record(game, "Wild Mongrel");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(gameStateToString(game), 1, mongrel.cast);
    }

    /** Log 101054, turn 11: seven lands, Wonder and Careful Study in hand, Wild Mongrel on top of the library. Study first. */
    @Test
    public void testStudyDigsForTheOutletBeforeWonder() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Island", 4, ai);
        addCards("Forest", 3, ai);
        addCardToZone("Wonder", ai, ZoneType.Hand);
        addCardToZone("Careful Study", ai, ZoneType.Hand);
        addCardToZone("Circular Logic", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        Card mongrel = createCard("Wild Mongrel", ai);
        mongrel.setGameTimestamp(game.getNextTimestamp());
        ai.getZone(ZoneType.Library).add(mongrel, 0);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        ai.addLandPlayedThisTurn();
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(gameStateToString(game), 1, countCardsWithName(game, "Wild Mongrel", ZoneType.Battlefield));
    }
}
