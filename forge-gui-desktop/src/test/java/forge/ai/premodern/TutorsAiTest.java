package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Tutors and card-named searches: cast when the library holds what they look for. */
public class TutorsAiTest extends PremodernAiTest {

    /** The AI's main phase: six basics of {@code land}, {@code card} in hand, {@code library} on top of ten Runeclaw Bears. */
    private Game turn(String card, String land, String... library) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards(land, 6, ai);
        addCardToZone(card, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        for (String c : library) {
            addCardToZone(c, ai, ZoneType.Library);
        }
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private Round play(Game game, String card) {
        Round round = record(game, card);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        return round;
    }

    @Test
    public void testMerchantScrollFindsABlueInstant() {
        Game game = turn("Merchant Scroll", "Island", "Counterspell");
        AssertJUnit.assertEquals(1, play(game, "Merchant Scroll").cast);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Counterspell", ZoneType.Hand));
    }

    @Test
    public void testMerchantScrollNotWithoutTarget() {
        Game game = turn("Merchant Scroll", "Island");
        AssertJUnit.assertEquals(0, play(game, "Merchant Scroll").cast);
    }

    @Test
    public void testGoblinRecruiterStacksGoblins() {
        Game game = turn("Goblin Recruiter", "Mountain", "Raging Goblin", "Raging Goblin");
        AssertJUnit.assertEquals(1, play(game, "Goblin Recruiter").cast);
        AssertJUnit.assertEquals("Raging Goblin", game.getPlayers().get(1).getCardsIn(ZoneType.Library).getFirst().getName());
    }

    @Test
    public void testDwarvenRecruiterStacksDwarves() {
        Game game = turn("Dwarven Recruiter", "Mountain", "Dwarven Warriors");
        AssertJUnit.assertEquals(1, play(game, "Dwarven Recruiter").cast);
    }

    @Test
    public void testBifurcateFindsACopy() {
        Game game = turn("Bifurcate", "Forest", "Craw Wurm");
        addCard("Craw Wurm", game.getPlayers().get(1));
        AssertJUnit.assertEquals(1, play(game, "Bifurcate").cast);
        AssertJUnit.assertEquals(2, countCardsWithName(game, "Craw Wurm"));
    }

    @Test
    public void testPackHuntFindsCopies() {
        Game game = turn("Pack Hunt", "Forest", "Craw Wurm", "Craw Wurm");
        addCard("Craw Wurm", game.getPlayers().get(1));
        AssertJUnit.assertEquals(1, play(game, "Pack Hunt").cast);
        AssertJUnit.assertEquals(2, countCardsWithName(game, "Craw Wurm", ZoneType.Hand));
    }

    @Test
    public void testCabalTherapyNotAgainstAnEmptyHand() {
        Game game = turn("Cabal Therapy", "Swamp");
        AssertJUnit.assertEquals(0, play(game, "Cabal Therapy").cast);
    }

    @Test
    public void testCabalTherapyIsCast() {
        Game game = turn("Cabal Therapy", "Swamp");
        addCardToZone("Lightning Bolt", game.getPlayers().get(0), ZoneType.Hand);
        addCardToZone("Shock", game.getPlayers().get(0), ZoneType.Hand);
        AssertJUnit.assertEquals(1, play(game, "Cabal Therapy").cast);
    }

    @Test
    public void testDemonicConsultationIsCast() {
        Game game = turn("Demonic Consultation", "Swamp", "Craw Wurm");
        AssertJUnit.assertEquals(1, play(game, "Demonic Consultation").cast);
    }
}
