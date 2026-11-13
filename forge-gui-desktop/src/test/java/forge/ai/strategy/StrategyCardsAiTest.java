package forge.ai.strategy;

import java.util.List;

import forge.ai.ComputerUtilAbility;
import forge.ai.SpellApiToAi;
import forge.ai.premodern.PremodernAiTest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Cards of the Faeries 2008 / Dragonstorm 2006 / Scryb & Force 2007 decks that used to carry AI:RemoveDeck:All.
 * The AI is player 1, the opponent player 0.
 */
public class StrategyCardsAiTest extends PremodernAiTest {

    private Game main(PhaseType phase) {
        return main(phase, false);
    }

    /** The phase of the AI's turn, or of the opponent's turn so that the AI's turn is next. */
    private Game main(PhaseType phase, boolean opponentsTurn) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(phase, opponentsTurn ? game.getPlayers().get(0) : ai);
        game.getAction().checkStateEffects(true);
        return game;
    }

    // ---- Scryb Ranger ----

    /** After attacking, a tapped Spectral Force can't untap by itself: the Ranger untaps it to block, returning a Forest. */
    @Test
    public void testScrybRangerUntapsATappedCreatureToBlock() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Forest", 4, ai);
        addCard("Scryb Ranger", ai).setSickness(false);
        Card force = addCard("Spectral Force", ai);
        force.setSickness(false);
        force.setTapped(true);
        addCard("Craw Wurm", opponent).setSickness(false);
        addCard("Hill Giant", opponent).setSickness(false);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        Round round = record(game, "Scryb Ranger");
        moveToMain2(game, ai);

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilNextTurn(game);

        AssertJUnit.assertEquals("Ranger untaps the Force: " + round.log, 1, round.activated);
        AssertJUnit.assertFalse("Force untapped", force.isTapped());
    }

    /** Nothing is tapped: the Ranger keeps its Forests. */
    @Test
    public void testScrybRangerKeepsItsForestsWhenNothingIsTapped() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Forest", 4, ai);
        addCard("Scryb Ranger", ai).setSickness(false);
        addCard("Grizzly Bears", ai).setSickness(false);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        Round round = record(game, "Scryb Ranger");
        moveToMain2(game, ai);

        playUntilNextTurn(game);

        AssertJUnit.assertEquals(round.log.toString(), 0, round.activated);
    }

    // ---- Razormane Masticore ----

    /** With cards in hand the AI discards one at its upkeep rather than lose the 5/5. */
    @Test
    public void testMasticoreKeepsItsUpkeepCostWhenThereIsSomethingToDiscard() {
        Game game = main(PhaseType.END_OF_TURN, true);
        Player ai = game.getPlayers().get(1);
        addCard("Razormane Masticore", ai).setSickness(false);
        addCardToZone("Plains", ai, ZoneType.Hand);
        addCardToZone("Plains", ai, ZoneType.Hand);

        playUntilPhase(game, PhaseType.DRAW);

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Razormane Masticore", ZoneType.Battlefield));
        AssertJUnit.assertEquals("one Plains discarded", 1, ai.getCardsIn(ZoneType.Graveyard).size());
    }

    /** At its draw step the Masticore shoots a creature of the opponent, never one of the AI's. */
    @Test
    public void testMasticoreShootsAnOpposingCreatureAtItsDrawStep() {
        Game game = main(PhaseType.END_OF_TURN, true);
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCard("Razormane Masticore", ai).setSickness(false);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCardToZone("Plains", ai, ZoneType.Hand);
        addCard("Hill Giant", opponent).setSickness(false);
        addCard("Llanowar Elves", opponent).setSickness(false);

        playUntilPhase(game, PhaseType.MAIN1);

        AssertJUnit.assertEquals("Grizzly Bears alive", 1, countCardsWithName(game, "Grizzly Bears", ZoneType.Battlefield));
        AssertJUnit.assertEquals("an opposing creature died", 1, opponent.getCardsIn(ZoneType.Graveyard).size());
    }

    // ---- Calciform Pools / Dreadship Reef ----

    /** With mana to spare and nothing to cast, the AI stores mana on its storage land. */
    @Test
    public void testStorageLandsStoreManaWhenThereIsNothingToCast() {
        for (String land : new String[] {"Calciform Pools", "Dreadship Reef"}) {
            Game game = main(PhaseType.MAIN1);
            Player ai = game.getPlayers().get(1);
            addCards("Island", 3, ai);
            Card storage = addCard(land, ai);

            playUntilNextTurn(game);
            playUntilNextTurn(game); // through the opponent's turn

            AssertJUnit.assertTrue(land + " stored mana", storage.getCounters(forge.game.card.CounterEnumType.STORAGE) > 0);
        }
    }

    // ---- Ignorant Bliss ----

    /** On its own turn with cards worth casting, exiling its hand only loses the turn. */
    @Test
    public void testIgnorantBlissIsNotCastOnItsOwnTurn() {
        Game game = main(PhaseType.MAIN1);
        Player ai = game.getPlayers().get(1);
        addCards("Mountain", 4, ai);
        addCardToZone("Ignorant Bliss", ai, ZoneType.Hand);
        addCardToZone("Hill Giant", ai, ZoneType.Hand);
        addCardToZone("Plains", ai, ZoneType.Hand);
        Round round = record(game, "Ignorant Bliss");

        playUntilNextTurn(game);

        AssertJUnit.assertEquals(round.log.toString(), 0, round.cast);
    }

    /** The opponent's discard spell on the stack: Bliss saves the hand. */
    @Test
    public void testIgnorantBlissAnswersADiscardSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1), opponent = game.getPlayers().get(0);
        addCards("Mountain", 2, ai);
        Card bliss = addCardToZone("Ignorant Bliss", ai, ZoneType.Hand);
        addCardToZone("Hill Giant", ai, ZoneType.Hand);
        addCardToZone("Serra Angel", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);
        Card rot = addCardToZone("Mind Rot", opponent, ZoneType.Hand);
        SpellAbility spell = rot.getFirstSpellAbility();
        spell.setActivatingPlayer(opponent);
        spell.getTargets().add(ai);
        game.getStackZone().add(rot);
        game.getStack().add(spell);

        SpellAbility sa = bliss.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        boolean willCast = false;
        for (SpellAbility version : ComputerUtilAbility.getOriginalAndAltCostAbilities(List.of(sa), ai)) {
            willCast |= SpellApiToAi.Converter.get(version).canPlayWithSubs(ai, version).willingToPlay();
        }

        AssertJUnit.assertTrue("Bliss in response to Mind Rot", willCast);
    }
}
