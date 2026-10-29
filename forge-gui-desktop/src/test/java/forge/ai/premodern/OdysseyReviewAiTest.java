package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Mistakes spotted in the AI review games (Odyssey Standard: GW Rare Wennie vs Mono-black Control),
 * each rebuilt from the review log.
 */
public class OdysseyReviewAiTest extends PremodernAiTest {

    /** MBC's main phase: {@code swamps} Swamps, {@code hand} in hand; the opponent has a Forest and a Plains. */
    private Game mbcTurn(int swamps, String... hand) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opp = game.getPlayers().get(0);
        addCards("Swamp", swamps, ai);
        for (String card : hand) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        addCard("Forest", opp);
        addCard("Plains", opp);
        fillLibrary(ai, 10);
        fillLibrary(opp, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private Player opp(Game game) {
        return game.getPlayers().get(0);
    }

    /** Game 1, turn 6: Smother handles the Safekeeper, so Chainer's Edict is kept for the pro-black creatures. */
    @Test
    public void testSmotherBeforeEdict() {
        Game game = mbcTurn(3, "Smother", "Chainer's Edict");
        addCard("Sylvan Safekeeper", opp(game)).setSickness(false);
        Round smother = record(game, "Smother");
        Round edict = record(game, "Chainer's Edict");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Smother should deal with the Safekeeper " + smother.log + edict.log, 1, smother.cast);
        AssertJUnit.assertEquals("Chainer's Edict should be kept " + edict.log, 0, edict.cast);
    }

    /** Smother can't touch a pro-black Mystic Enforcer: the Edict is the right answer. */
    @Test
    public void testEdictWhenSmotherCantTarget() {
        Game game = mbcTurn(3, "Smother", "Chainer's Edict");
        addCard("Mystic Enforcer", opp(game)).setSickness(false);
        Round edict = record(game, "Chainer's Edict");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Chainer's Edict should hit the Enforcer " + edict.log, 1, edict.cast);
    }
}
