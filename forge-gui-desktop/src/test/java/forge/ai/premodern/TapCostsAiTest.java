package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Costs that tap the AI's own creatures keep its blockers untapped (KEEP_BLOCKERS_FOR_TAP_COSTS). */
public class TapCostsAiTest extends PremodernAiTest {

    /** The AI's second main phase with {@code card}, six Forests, two Grizzly Bears; the opponent has Hill Giant or nothing. */
    private Game board(String card, boolean opponentCreature) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Forest", 6, ai);
        addCard(card, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCardToZone("Grizzly Bears", ai, ZoneType.Hand);
        if (opponentCreature) {
            addCard("Hill Giant", game.getPlayers().get(0)).setSickness(false);
        }
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private int untappedCreatures(Player p) {
        return p.getCreaturesInPlay().filter(c -> c.isUntapped()).size();
    }

    @Test
    public void testEarthcraftKeepsBlockers() {
        Game game = board("Earthcraft", true);
        Player ai = game.getPlayers().get(1);
        Round round = record(game, "Earthcraft");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.activated);
        AssertJUnit.assertTrue("blockers untapped", untappedCreatures(ai) >= 2);
    }

    @Test
    public void testVolrathsGardensKeepsBlockers() {
        Game game = board("Volrath's Gardens", true);
        Round round = record(game, "Volrath's Gardens");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testVolrathsGardensWithNothingToBlock() {
        Game game = board("Volrath's Gardens", false);
        Player ai = game.getPlayers().get(1);
        ai.setLife(10, null);
        Round round = record(game, "Volrath's Gardens");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("gains life " + round.log, round.activated >= 1);
    }

    @Test
    public void testCrypticGatewayKeepsBlockers() {
        Game game = board("Cryptic Gateway", true);
        Round round = record(game, "Cryptic Gateway");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.activated);
    }

    @Test
    public void testOppositionStillTapsAnAttacker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Island", 4, ai);
        addCard("Opposition", ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCard("Craw Wurm", opponent).setSickness(false);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        Round round = record(game, "Opposition");
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("taps the Wurm " + round.log, round.activated >= 1);
        AssertJUnit.assertEquals("took no damage", 20, ai.getLife());
    }
}
