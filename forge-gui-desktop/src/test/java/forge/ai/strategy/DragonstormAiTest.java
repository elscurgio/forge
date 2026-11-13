package forge.ai.strategy;

import forge.ai.premodern.PremodernAiTest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Dragonstorm 2006 (Mihara): the AI builds the storm count with rituals and casts Dragonstorm when the copies are
 * enough to win. The AI is player 1, the opponent player 0.
 */
public class DragonstormAiTest extends PremodernAiTest {

    /** Library: {@code hellkites} Bogardan Hellkites on top of the rest, then filler. */
    private void stack(Player ai, int hellkites) {
        fillLibrary(ai, 15);
        for (int i = 0; i < hellkites; i++) {
            addCardToZone("Bogardan Hellkite", ai, ZoneType.Library);
        }
        addCardToZone("Hunted Dragon", ai, ZoneType.Library);
    }

    private Game comboTurn(int opponentLife, int hellkites, int lands) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", lands, ai);
        addCard("Lotus Bloom", ai);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Dragonstorm", ai, ZoneType.Hand);
        stack(ai, hellkites);
        fillLibrary(opponent, 10);
        opponent.setLife(opponentLife, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    /** Lotus Bloom, Rite of Flame and Seething Song make ten mana: three Dragonstorms, 15 damage. */
    @Test
    public void testAiRunsTheComboWhenItKills() {
        Game game = comboTurn(15, 4, 4);
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead: " + round.log, game.isGameOver());
        AssertJUnit.assertEquals("the AI wins", "p1", game.getOutcome().getWinningLobbyPlayer().getName());
    }

    /** Three copies deal 15: against 20 life the AI keeps Dragonstorm and its rituals rather than waste them. */
    @Test
    public void testAiHoldsTheComboWhenItDoesNotKill() {
        Game game = comboTurn(20, 4, 4);
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("Dragonstorm not cast: " + round.log, 0, round.cast);
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertEquals("Rite of Flame kept", 1, countCardsWithName(game, "Rite of Flame", ZoneType.Hand));
        AssertJUnit.assertEquals("Seething Song kept", 1, countCardsWithName(game, "Seething Song", ZoneType.Hand));
        AssertJUnit.assertEquals(20, game.getPlayers().get(0).getLife());
        AssertJUnit.assertTrue(ai.getCardsIn(ZoneType.Battlefield).size() >= 5);
    }

    /**
     * A cantrip in hand does not get in the way: the AI casts it only in its second main phase, so the chain does not
     * count it and the rituals and Dragonstorm go off first.
     */
    @Test
    public void testACantripInHandDoesNotBreakTheCombo() {
        Game game = comboTurn(15, 4, 4);
        Player ai = game.getPlayers().get(1);
        addCard("Island", ai);
        addCardToZone("Sleight of Hand", ai, ZoneType.Hand);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead; hand " + ai.getCardsIn(ZoneType.Hand) + " gy "
                + ai.getCardsIn(ZoneType.Graveyard) + " bf " + ai.getCardsIn(ZoneType.Battlefield) + " life "
                + game.getPlayers().get(0).getLife(), game.isGameOver());
    }

    /** An opponent Island left untapped may be a counterspell: the AI waits and keeps its rituals. */
    @Test
    public void testAiWaitsForOpenBlueMana() {
        Game game = comboTurn(15, 4, 4);
        game.getPlayers().get(0).getZone(ZoneType.Battlefield).add(createCard("Island", game.getPlayers().get(0)));
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("Dragonstorm kept: " + round.log, 0, round.cast);
        AssertJUnit.assertEquals("Rite of Flame kept", 1, countCardsWithName(game, "Rite of Flame", ZoneType.Hand));
        AssertJUnit.assertEquals(15, game.getPlayers().get(0).getLife());
    }

    /** The same table with the Island tapped, or with no blue at all: the window is open. */
    @Test
    public void testAiGoesWhenTheOpenManaIsNotBlue() {
        Game game = comboTurn(15, 4, 4);
        addCard("Mountain", game.getPlayers().get(0));

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }

    @Test
    public void testAiGoesWhenTheBlueManaIsTapped() {
        Game game = comboTurn(15, 4, 4);
        addCard("Island", game.getPlayers().get(0)).setTapped(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }

    /** Four storage counters on Dreadship Reef are three more mana: Rite, Song and Dragonstorm without Lotus Bloom. */
    @Test
    public void testAiSpendsTheStoredMana() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 3, ai);
        Card reef = addCard("Dreadship Reef", ai);
        reef.addCounterInternal(forge.game.card.CounterEnumType.STORAGE, 4, ai, false,
                new forge.game.GameEntityCounterTable(), null);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Dragonstorm", ai, ZoneType.Hand);
        stack(ai, 4);
        fillLibrary(opponent, 10);
        opponent.setLife(15, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }

    /** A cantrip is one more spell: Sleight of Hand first, then the chain makes four copies, 20 damage. */
    @Test
    public void testAiCastsACantripFirstToGetTheLastCopy() {
        // five in the library: Sleight of Hand may take one of them into the hand
        Game game = comboTurn(20, 5, 4);
        Player ai = game.getPlayers().get(1);
        addCard("Island", ai);
        addCardToZone("Sleight of Hand", ai, ZoneType.Hand);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }

    /** With only four Hellkites a cantrip that takes one would leave three copies short: no cantrip, no waste. */
    @Test
    public void testAiDoesNotCountACantripThatCostsTheKill() {
        Game game = comboTurn(20, 4, 4);
        Player ai = game.getPlayers().get(1);
        addCard("Island", ai);
        addCardToZone("Sleight of Hand", ai, ZoneType.Hand);

        playUntilPhase(game, PhaseType.MAIN2);

        AssertJUnit.assertEquals("Rite of Flame kept", 1, countCardsWithName(game, "Rite of Flame", ZoneType.Hand));
        AssertJUnit.assertEquals("Dragonstorm kept", 1, countCardsWithName(game, "Dragonstorm", ZoneType.Hand));
    }

    /** Turn one: with a land and nothing else to spend it on, the AI suspends Lotus Bloom for 0. */
    @Test
    public void testAiSuspendsLotusBloomOnTurnOne() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Island", ai);
        addCardToZone("Lotus Bloom", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("Lotus Bloom suspended", 1, countCardsWithName(game, "Lotus Bloom", ZoneType.Exile));
        Card suspended = ai.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertEquals(3, suspended.getCounters(forge.game.card.CounterEnumType.TIME));
    }

    /** The guide's turn four: Bloom comes off suspend at the upkeep (spell one), then Rite, Song and Dragonstorm. */
    @Test
    public void testAiRunsTheTurnFourLine() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        Card bloom = addCardToZone("Lotus Bloom", ai, ZoneType.Exile);
        bloom.addCounterInternal(forge.game.card.CounterEnumType.TIME, 1, ai, false,
                new forge.game.GameEntityCounterTable(), null);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Dragonstorm", ai, ZoneType.Hand);
        stack(ai, 4);
        fillLibrary(opponent, 10);
        opponent.setLife(20, null);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);
        for (int i = 0; i < 400 && !game.isGameOver() && !(game.getPhaseHandler().is(PhaseType.END_OF_TURN)
                && game.getPhaseHandler().isPlayerTurn(ai)); i++) {
            game.getPhaseHandler().mainLoopStep();
        }

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }
}
