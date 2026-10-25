package forge.ai.premodern;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** A mass pump or a toughness pump in hand is a combat trick: it waits for blocks (HOLD_PUMP_TRICKS_FOR_BLOCKS). */
public class CombatTricksAiTest extends PremodernAiTest {

    private Game attackingTurn(String trick) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Plains", 4, ai);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCard("Serra Angel", ai).setSickness(false);
        addCard("Hill Giant", opponent);
        addCard("Llanowar Elves", opponent);
        addCards("Island", 2, opponent);
        addCardToZone(trick, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    /** Over ten tries (the AI's pump decisions are partly random), the trick is never cast before attacks. */
    private void assertWaitsForBlocks(String trick) {
        for (int i = 0; i < 10; i++) {
            Game game = attackingTurn(trick);
            Round round = record(game, trick);

            playUntilPhase(game, PhaseType.COMBAT_DECLARE_ATTACKERS);

            AssertJUnit.assertEquals("not cast before attacks: " + round.log, 0, round.cast);
        }
    }

    @Test
    public void testShieldWallWaitsForBlocks() {
        assertWaitsForBlocks("Shield Wall");
    }

    @Test
    public void testRamosianRallyWaitsForBlocks() {
        assertWaitsForBlocks("Ramosian Rally");
    }

    @Test
    public void testSolidarityWaitsForBlocks() {
        assertWaitsForBlocks("Solidarity");
    }

    /** The opponent's Craw Wurm attacks; the AI, at five life, has Hill Giant to block and the trick in hand. */
    private Game blockingTurn(String trick) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Plains", 4, ai);
        addCard("Hill Giant", ai);
        ai.setLife(5, null);
        addCard("Craw Wurm", opponent).setSickness(false);
        addCardToZone(trick, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);
        return game;
    }

    @Test
    public void testRighteousnessKillsTheAttacker() {
        Game game = blockingTurn("Righteousness");
        Round round = record(game, "Righteousness");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 1, round.cast);
        AssertJUnit.assertEquals("the Wurm dies", 0, countCardsWithName(game, "Craw Wurm"));
        AssertJUnit.assertEquals("the Giant lives", 1, countCardsWithName(game, "Hill Giant"));
    }

    @Test
    public void testPietySavesTheBlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Plains", 4, ai);
        addCard("Grizzly Bears", ai);
        ai.setLife(3, null);
        addCard("Hill Giant", opponent).setSickness(false);
        addCardToZone("Piety", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);
        Round round = record(game, "Piety");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 1, round.cast);
        AssertJUnit.assertEquals("the Bears live", 1, countCardsWithName(game, "Grizzly Bears"));
    }

    @Test
    public void testUndergrowthStopsALethalAttack() {
        Game game = blockingTurn("Undergrowth");
        Player ai = game.getPlayers().get(1);
        ai.getZone(ZoneType.Battlefield).remove(findCardWithName(game, "Hill Giant"));
        addCards("Forest", 2, ai);
        Round round = record(game, "Undergrowth");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 1, round.cast);
        AssertJUnit.assertEquals("no damage", 5, ai.getLife());
    }

    @Test
    public void testVengefulDreamsExilesTheAttacker() {
        Game game = blockingTurn("Vengeful Dreams");
        Player ai = game.getPlayers().get(1);
        ai.getZone(ZoneType.Battlefield).remove(findCardWithName(game, "Hill Giant"));
        addCardToZone("Plains", ai, ZoneType.Hand);
        Round round = record(game, "Vengeful Dreams");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 1, round.cast);
        AssertJUnit.assertEquals("the Wurm is exiled", 1, countCardsWithName(game, "Craw Wurm", ZoneType.Exile));
    }

    /** At 3 life the AI must block both attackers; the Elves would die for nothing, so they pay for the trick. */
    @Test
    public void testWickedRewardSacrificesADoomedBlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Swamp", 2, ai);
        addCard("Grizzly Bears", ai);
        addCard("Llanowar Elves", ai);
        ai.setLife(3, null);
        addCard("Hill Giant", opponent).setSickness(false);
        addCard("Balduvian Bears", opponent).setSickness(false);
        addCardToZone("Wicked Reward", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);
        Round round = record(game, "Wicked Reward");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 1, round.cast);
        AssertJUnit.assertEquals("the AI lives", 3, ai.getLife());
        AssertJUnit.assertEquals("the Elves paid", 0, countCardsWithName(game, "Llanowar Elves"));
        AssertJUnit.assertEquals("a block won", 1, countCardsWithName(game, "Hill Giant") + countCardsWithName(game, "Balduvian Bears"));
    }

    /** Sacrificing a healthy creature to pump a chump blocker that dies anyway is refused. */
    @Test
    public void testWickedRewardNotForAChumpBlock() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Swamp", 2, ai);
        addCard("Grizzly Bears", ai);
        addCard("Llanowar Elves", ai);
        ai.setLife(3, null);
        addCard("Craw Wurm", opponent).setSickness(false);
        addCardToZone("Wicked Reward", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);
        Round round = record(game, "Wicked Reward");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 0, round.cast);
    }
}
