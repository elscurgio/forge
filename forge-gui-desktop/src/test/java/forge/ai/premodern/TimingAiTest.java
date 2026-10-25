package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Spells that only work at one moment: skipping the opponent's combat, switching power and toughness. */
public class TimingAiTest extends PremodernAiTest {

    private Game board(String card, String land, boolean opponentsTurn) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards(land, 4, ai);
        addCardToZone(card, ai, ZoneType.Hand);
        addCard("Craw Wurm", opponent).setSickness(false);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, opponentsTurn ? opponent : ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    @Test
    public void testMomentOfSilenceNotOnItsOwnTurn() {
        Game game = board("Moment of Silence", "Plains", false);
        Round round = record(game, "Moment of Silence");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(0, round.cast);
    }

    @Test
    public void testMomentOfSilenceStopsTheAttack() {
        Game game = board("Moment of Silence", "Plains", true);
        Player ai = game.getPlayers().get(1);
        ai.setLife(5, null);
        Round round = record(game, "Moment of Silence");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(1, round.cast);
        AssertJUnit.assertEquals("no combat damage", 5, ai.getLife());
    }

    @Test
    public void testTransmutationSparesAZeroPowerBlocker() {
        for (int i = 0; i < 5; i++) {
            Game game = boardFor("Transmutation", false, Variant.DEFENSE);
            Round round = record(game, "Transmutation");
            playRound(game, game.getPlayers().get(0), 3000, () -> false);
            AssertJUnit.assertFalse("switched Wall of Stone: " + round.log,
                    round.log.stream().anyMatch(l -> l.contains("Wall of Stone")));
        }
    }
}
