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
        // an open flyer: Hunted Dragon would not get through, so it is no damage
        addCard("Serra Angel", game.getPlayers().get(0)).setSickness(false);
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

    /** Four lands, Lotus Bloom, two Rites, Seething Song and Dragonstorm: four copies. */
    private Game fourCopies(int opponentLife, int hellkites) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        addCard("Lotus Bloom", ai);
        addCards("Rite of Flame", 2, ai).forEach(c -> c.getGame().getAction().moveTo(ZoneType.Hand, c, null, null));
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Dragonstorm", ai, ZoneType.Hand);
        stack(ai, hellkites);
        fillLibrary(opponent, 10);
        opponent.setLife(opponentLife, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    /** Hunted Dragon flies in with haste for 6: three Hellkites and Hunted Dragon make the 21. */
    @Test
    public void testHuntedDragonMakesUpTheDamage() {
        Game game = fourCopies(21, 3);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }

    /** An opposing flyer can block it: 15 damage is not 21, so the AI keeps its cards. */
    @Test
    public void testAnOpenFlyerTakesHuntedDragonOutOfTheCount() {
        Game game = fourCopies(21, 3);
        addCard("Serra Angel", game.getPlayers().get(0)).setSickness(false);
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("Dragonstorm kept: " + round.log, 0, round.cast);
        AssertJUnit.assertEquals(2, countCardsWithName(game, "Rite of Flame", ZoneType.Hand));
    }

    /** A Hellkite drawn is no longer a copy in the library: three left make 15, and ten mana leave nothing to cast it. */
    @Test
    public void testADrawnHellkiteIsNotCountedTwice() {
        Game game = fourCopies(20, 3);
        addCard("Serra Angel", game.getPlayers().get(0)).setSickness(false);
        addCardToZone("Bogardan Hellkite", game.getPlayers().get(1), ZoneType.Hand);
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.MAIN2);

        AssertJUnit.assertEquals("Dragonstorm kept: " + round.log, 0, round.cast);
    }

    /** No Dragonstorm, but Hunted Dragon in hand: a Rite pays for it and it kills in the air. */
    @Test
    public void testAiWinsWithoutTheComboWhenAHastyDragonKills() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Hunted Dragon", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        opponent.setLife(6, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the opponent is dead", game.isGameOver());
    }

    /** No kill and no Dragonstorm: rituals still pay for the Hellkite the lands alone can't cast. */
    @Test
    public void testAiUsesRitualsToCastABigDragon() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 5, ai);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Bogardan Hellkite", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        opponent.setLife(30, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("Hellkite cast", 1, countCardsWithName(game, "Bogardan Hellkite", ZoneType.Battlefield));
    }

    /** Plan B: from its eighth turn the AI casts Dragonstorm even when the copies will not kill. */
    @Test
    public void testAiGoesAnywayOnItsEighthTurn() {
        Game game = fourCopies(40, 4);
        Player ai = game.getPlayers().get(1);
        for (int i = 0; i < 8; i++) {
            ai.incrementTurn();
        }
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("Dragonstorm cast: " + round.log, round.cast > 0);
    }

    /** Before that, with 40 life to go and 20 damage in the library, there is no kill and no reason to rush: as before. */
    @Test
    public void testAiWaitsWhileTheKillIsOutOfReachButPossible() {
        Game game = fourCopies(21, 4);
        addCard("Serra Angel", game.getPlayers().get(0)).setSickness(false);
        Round round = record(game, "Dragonstorm");

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("Dragonstorm kept: " + round.log, 0, round.cast);
    }

    // ---- Gigadrowse ----

    /** The AI's turn comes next, with the chain ready and three blue sources open on the other side. */
    private Game endOfTheirTurn(int hellkites) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 4, ai);
        addCards("Island", 3, ai);
        addCard("Lotus Bloom", ai);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Dragonstorm", ai, ZoneType.Hand);
        addCardToZone("Gigadrowse", ai, ZoneType.Hand);
        stack(ai, hellkites);
        fillLibrary(opponent, 10);
        addCards("Island", 3, opponent);
        opponent.setLife(15, null);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);
        return game;
    }

    private long tappedIslands(Game game) {
        return game.getPlayers().get(0).getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> c.getName().equals("Island") && c.isTapped()).count();
    }

    /** The chain would kill next turn but the Islands may hold a counterspell: Gigadrowse, replicated, taps all three. */
    @Test
    public void testGigadrowseTapsTheOpenBlueManaAtTheirEndOfTurn() {
        Game game = endOfTheirTurn(4);
        Round round = record(game, "Gigadrowse");

        playUntilNextTurn(game);

        AssertJUnit.assertEquals("Gigadrowse and two copies: " + round.log, 3, round.cast);
        AssertJUnit.assertEquals("three Islands tapped: " + round.log, 3, tappedIslands(game));
    }

    /** No chain, no window to make: Gigadrowse stays in hand. */
    @Test
    public void testGigadrowseWaitsWithoutAChain() {
        Game game = endOfTheirTurn(0);
        Round round = record(game, "Gigadrowse");

        playUntilNextTurn(game);

        AssertJUnit.assertEquals(round.log.toString(), 0, round.cast);
    }

    /** On its own turn the AI does not spend Gigadrowse on nothing. */
    @Test
    public void testGigadrowseIsNotCastOnItsOwnTurn() {
        Game game = endOfTheirTurn(0);
        Player ai = game.getPlayers().get(1);
        addCard("Craw Wurm", game.getPlayers().get(0)).setSickness(false);
        Round round = record(game, "Gigadrowse");
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals(round.log.toString(), 0, round.cast);
    }

    /** Facing a lethal attack, the AI taps the attacker before it is declared. */
    @Test
    public void testGigadrowseTapsALethalAttacker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCard("Island", ai);
        addCardToZone("Gigadrowse", ai, ZoneType.Hand);
        Card wurm = addCard("Craw Wurm", opponent);
        wurm.setSickness(false);
        ai.setLife(5, null);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        Round round = record(game, "Gigadrowse");
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.COMBAT_DECLARE_ATTACKERS);

        AssertJUnit.assertEquals("Gigadrowse cast: " + round.log, 1, round.cast);
        AssertJUnit.assertTrue("Craw Wurm tapped", wurm.isTapped());
    }

    // ---- Remand ----

    /** The opponent's Wrath of God on the stack during the AI's own turn, the chain ready and {@code mountains} Mountains. */
    private boolean remandWillBeCast(int mountains) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", mountains, ai);
        addCard("Island", ai);
        addCard("Lotus Bloom", ai);
        addCardToZone("Rite of Flame", ai, ZoneType.Hand);
        addCardToZone("Seething Song", ai, ZoneType.Hand);
        addCardToZone("Dragonstorm", ai, ZoneType.Hand);
        Card remand = addCardToZone("Remand", ai, ZoneType.Hand);
        stack(ai, 4);
        fillLibrary(opponent, 10);
        opponent.setLife(15, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        Card wrath = addCardToZone("Wrath of God", opponent, ZoneType.Hand);
        forge.game.spellability.SpellAbility spell = wrath.getFirstSpellAbility();
        spell.setActivatingPlayer(opponent);
        game.getStackZone().add(wrath);
        game.getStack().add(spell);
        forge.game.spellability.SpellAbility sa = remand.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        boolean will = false;
        for (int i = 0; i < 20; i++) {
            will |= forge.ai.SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
        }
        return will;
    }

    /** Two mana for Remand would leave the chain nine mana short: the AI lets the Wrath resolve. */
    @Test
    public void testRemandDoesNotEatTheManaOfTheChain() {
        AssertJUnit.assertFalse("Remand held back", remandWillBeCast(3));
    }

    /** With mana to spare the same Remand is fine. */
    @Test
    public void testRemandIsCastWhenTheChainHasManaToSpare() {
        AssertJUnit.assertTrue("Remand cast", remandWillBeCast(6));
    }
}
