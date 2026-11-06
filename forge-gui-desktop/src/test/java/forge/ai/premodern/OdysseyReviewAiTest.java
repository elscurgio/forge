package forge.ai.premodern;

import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardLists;
import forge.game.player.PlayerController;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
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

    /** Visara and an opponent's Anurid Brushhopper, from {@code phase} of the AI's turn ({@code aiTurn}) or the opponent's. */
    private Game visaraBoard(PhaseType phase, boolean aiTurn) {
        Game game = mbcTurn(6);
        Player ai = game.getPlayers().get(1);
        addCard("Visara the Dreadful", ai).setSickness(false);
        addCard("Anurid Brushhopper", opp(game)).setSickness(false);
        game.getPhaseHandler().devModeSet(phase, aiTurn ? ai : opp(game));
        return game;
    }

    /** Game 2, turn 13: Visara tapped in MBC's upkeep and then couldn't block. */
    @Test
    public void testVisaraNotInOwnUpkeep() {
        Game game = visaraBoard(PhaseType.UPKEEP, true);
        Round visara = record(game, "Visara the Dreadful");
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("not on its own turn " + visara.log, 0, visara.activated);
    }

    /** On the opponent's turn it waits until blockers are declared (or the end step), then destroys. */
    @Test
    public void testVisaraOnOpponentsTurn() {
        Game game = visaraBoard(PhaseType.UPKEEP, false);
        Round visara = record(game, "Visara the Dreadful");
        playUntilPhase(game, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("on the opponent's turn " + visara.log, 1, visara.activated);
        AssertJUnit.assertTrue("only after blockers or at the end step " + visara.log,
                visara.log.get(0).startsWith("opp:COMBAT_") || visara.log.get(0).startsWith("opp:END_OF_TURN"));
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

    /** Does the AI keep {@code hand} as its opening seven, on the play or on the draw? */
    private boolean keeps(boolean onThePlay, String... hand) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        for (String card : hand) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        fillLibrary(ai, 20);
        PlayerController controller = ai.getController();
        return controller.mulliganKeepHand(onThePlay ? ai : game.getPlayers().get(0), 0);
    }

    /** Game 1: GWW kept two lands on the play with nothing below three mana. */
    @Test
    public void testMulliganSlowTwoLanderOnThePlay() {
        AssertJUnit.assertFalse(keeps(true, "Forest", "Windswept Heath", "Glory", "Call of the Herd",
                "Phantom Centaur", "Phantom Centaur", "Mystic Enforcer"));
    }

    /** Two lands with cheap plays is a keep. */
    @Test
    public void testKeepTwoLanderWithCheapSpells() {
        AssertJUnit.assertTrue(keeps(true, "Forest", "Plains", "Sylvan Safekeeper", "True Believer",
                "Call of the Herd", "Mystic Enforcer", "Glory"));
    }

    /** Three lands is a keep. */
    @Test
    public void testKeepThreeLanders() {
        AssertJUnit.assertTrue(keeps(true, "Forest", "Plains", "Brushland", "Glory", "Call of the Herd",
                "Phantom Centaur", "Mystic Enforcer"));
    }

    /** Mutilate with four Swamps against {@code oppCreatures}, MBC at {@code life}: was it cast this turn? */
    private int mutilate(int life, String... oppCreatures) {
        Game game = mbcTurn(4, "Mutilate");
        game.getPlayers().get(1).setLife(life, null);
        for (String card : oppCreatures) {
            addCard(card, opp(game)).setSickness(false);
        }
        Round round = record(game, "Mutilate");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        return round.cast;
    }

    /** Game 1, turn 16: Mutilate at 20 life for a lone Glory. Keep the sweeper for when the opponent overextends. */
    @Test
    public void testMutilateWaitsForMoreCreatures() {
        AssertJUnit.assertEquals(0, mutilate(20, "Glory"));
    }

    @Test
    public void testMutilateTwoCreatures() {
        AssertJUnit.assertEquals(1, mutilate(20, "Glory", "Mystic Enforcer"));
    }

    @Test
    public void testMutilateLowOnLife() {
        AssertJUnit.assertEquals(1, mutilate(6, "Glory"));
    }

    /** MBC casts Diabolic Tutor with Visara, Smother, Chainer's Edict and Mutilate in the library: what did it fetch? */
    private String tutorAgainst(String... oppCreatures) {
        Game game = mbcTurn(4, "Diabolic Tutor");
        Player ai = game.getPlayers().get(1);
        for (String card : new String[] {"Visara the Dreadful", "Smother", "Chainer's Edict", "Mutilate"}) {
            addCardToZone(card, ai, ZoneType.Library);
        }
        for (String card : oppCreatures) {
            addCard(card, opp(game)).setSickness(false);
        }
        Round round = record(game, "Diabolic Tutor");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Diabolic Tutor should be cast " + round.log, 1, round.cast);
        StringBuilder fetched = new StringBuilder();
        for (String card : new String[] {"Visara the Dreadful", "Smother", "Chainer's Edict", "Mutilate"}) {
            if (ai.getCardsIn(ZoneType.Hand).anyMatch(c -> c.getName().equals(card))
                    || ai.getCardsIn(ZoneType.Stack).anyMatch(c -> c.getName().equals(card))
                    || ai.getCardsIn(ZoneType.Graveyard).anyMatch(c -> c.getName().equals(card))
                    || ai.getCardsIn(ZoneType.Battlefield).anyMatch(c -> c.getName().equals(card))) {
                fetched.append(card);
            }
        }
        return fetched.toString();
    }

    /** Game 2, turn 9: against a pro-black Mystic Enforcer the tutor went for Visara, which can't target it. */
    @Test
    public void testTutorForAnAnswerThatWorks() {
        AssertJUnit.assertEquals("Chainer's Edict", tutorAgainst("Mystic Enforcer"));
    }

    @Test
    public void testTutorForASweeperAgainstTwoProBlackCreatures() {
        AssertJUnit.assertEquals("Mutilate", tutorAgainst("Mystic Enforcer", "Mystic Enforcer"));
    }

    // ---- series 2 (2026-10-29 logs) ----

    /** MBC casts Chainer's Edict against GWW's {@code oppCreatures}: GWW's life once the turn is over. */
    private int lifeAfterEdict(String... oppCreatures) {
        Game game = mbcTurn(2, "Chainer's Edict");
        for (String card : oppCreatures) {
            addCard(card, opp(game)).setSickness(false);
        }
        Round edict = record(game, "Chainer's Edict");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Chainer's Edict should be cast " + edict.log, 1, edict.cast);
        return opp(game).getLife();
    }

    /** Game 2, turns 9 and 11: the lone Ravenous Baloth died to the Edict instead of being sacrificed for 4 life. */
    @Test
    public void testBalothSacrificedInResponseToEdict() {
        AssertJUnit.assertEquals(24, lifeAfterEdict("Ravenous Baloth"));
    }

    /** With another creature to give up, sacrificing the Baloth would lose both. */
    @Test
    public void testBalothKeptWhenEdictHasAnotherChoice() {
        AssertJUnit.assertEquals(20, lifeAfterEdict("Ravenous Baloth", "Llanowar Elves"));
    }

    /** MBC's upkeep with Undead Gladiator in the graveyard and Duress, Mind Sludge in hand; GWW holds {@code oppHand}. */
    private Game gladiatorUpkeep(String... oppHand) {
        Game game = mbcTurn(3, "Duress", "Mind Sludge");
        Player ai = game.getPlayers().get(1);
        addCardToZone("Undead Gladiator", ai, ZoneType.Graveyard);
        for (String card : oppHand) {
            addCardToZone(card, opp(game), ZoneType.Hand);
        }
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, ai);
        playUntilPhase(game, PhaseType.MAIN1);
        return game;
    }

    /** Game 2, turn 21: Duress and Mind Sludge do nothing against an empty hand, so one of them pays for the Gladiator. */
    @Test
    public void testGladiatorReturnsByDiscardingADeadCard() {
        Game game = gladiatorUpkeep();
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertTrue("Undead Gladiator should come back " + gameStateToString(game),
                ai.getCardsIn(ZoneType.Hand).anyMatch(c -> c.getName().equals("Undead Gladiator")));
    }

    /** Against a full hand Duress is a real card: don't throw it away. */
    @Test
    public void testDuressKeptAgainstAFullHand() {
        Game game = gladiatorUpkeep("Glory", "Call of the Herd", "Mystic Enforcer");
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertTrue(gameStateToString(game), ai.getCardsIn(ZoneType.Hand).anyMatch(c -> c.getName().equals("Duress")));
    }

    /** Skeletal Scrying with three Swamps at GWW's end step, with {@code graveyard} in MBC's graveyard. */
    private Game scryingAtEndStep(Round[] round, String... graveyard) {
        Game game = mbcTurn(3, "Skeletal Scrying");
        Player ai = game.getPlayers().get(1);
        for (String card : graveyard) {
            addCardToZone(card, ai, ZoneType.Graveyard);
        }
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opp(game));
        round[0] = record(game, "Skeletal Scrying");
        playUntilPhase(game, PhaseType.CLEANUP);
        return game;
    }

    /** Game 1, turn 8: Scrying for one card exiled Chainer's Edict, the deck's flashback answer. */
    @Test
    public void testScryingKeepsFlashbackEdict() {
        Round[] round = new Round[1];
        scryingAtEndStep(round, "Chainer's Edict");
        AssertJUnit.assertEquals("nothing else to exile " + round[0].log, 0, round[0].cast);
    }

    @Test
    public void testScryingExilesTheRestOfTheGraveyard() {
        Round[] round = new Round[1];
        Game game = scryingAtEndStep(round, "Chainer's Edict", "Duress", "Swamp");
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertEquals("Scrying with the two spare cards " + round[0].log, 1, round[0].cast);
        AssertJUnit.assertTrue("Chainer's Edict stays " + gameStateToString(game),
                ai.getCardsIn(ZoneType.Graveyard).anyMatch(c -> c.getName().equals("Chainer's Edict")));
    }

    /**
     * Game 1, turn 10: with three Swamps Mutilate is only -3/-3, so it doesn't answer a 3/4 Anurid Brushhopper;
     * the tutor went for Undead Gladiator instead of Smother.
     */
    @Test
    public void testTutorDoesNotCountASweeperThatCantKill() {
        Game game = mbcTurn(3, "Diabolic Tutor", "Mutilate");
        Player ai = game.getPlayers().get(1);
        addCard("Cabal Coffers", ai);
        addCardToZone("Undead Gladiator", ai, ZoneType.Library);
        addCardToZone("Smother", ai, ZoneType.Library);
        addCard("Anurid Brushhopper", opp(game)).setSickness(false);
        Round round = record(game, "Diabolic Tutor");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Diabolic Tutor should be cast " + round.log, 1, round.cast);
        AssertJUnit.assertTrue("Smother fetched " + gameStateToString(game),
                ai.getCardsIn(ZoneType.Hand).anyMatch(c -> c.getName().equals("Smother"))
                        || ai.getCardsIn(ZoneType.Graveyard).anyMatch(c -> c.getName().equals("Smother")));
    }

    /** Game 2, turns 4 and 6: GWW played Sungrass Prairie while Windswept Heath, its way to a Forest, stayed in hand. */
    @Test
    public void testFetchlandForTheMissingColor() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Plains", ai);
        for (String card : new String[] {"Windswept Heath", "Sungrass Prairie", "Call of the Herd", "Ravenous Baloth"}) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        addCardToZone("Forest", ai, ZoneType.Library);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        Round heath = record(game, "Windswept Heath");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Windswept Heath should be the land drop " + gameStateToString(game), 1, heath.played);
    }

    /** Game 2, turn 6: with three mana GWW cast True Believer (2/2) and kept Call of the Herd (3/3, flashback). */
    @Test
    public void testCallOfTheHerdBeforeTwoDrop() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Plains", ai);
        addCard("Plains", ai);
        addCard("Forest", ai);
        addCardToZone("True Believer", ai, ZoneType.Hand);
        addCardToZone("Call of the Herd", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        Round call = record(game, "Call of the Herd");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Call of the Herd uses all the mana " + call.log, 1, call.cast);
    }

    // ---- series 3 (2026-10-30 logs) ----

    /** Log 124757, turn 1: GWW played Sungrass Prairie, which needs another land, and couldn't cast Weathered Wayfarer. */
    @Test
    public void testFirstLandCastsTheOneDrop() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        for (String card : new String[] {"Sungrass Prairie", "Forest", "Weathered Wayfarer", "Ravenous Baloth"}) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        fillLibrary(ai, 10);
        fillLibrary(opp(game), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        Round forest = record(game, "Forest");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(gameStateToString(game), 1, forest.played);
    }

    /** Log 124411, turn 4: Weathered Wayfarer must search in GWW's upkeep, while MBC still has more lands, then GWW plays its land. */
    @Test
    public void testWayfarerBeforeTheLandDrop() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Plains", ai);
        addCard("Weathered Wayfarer", ai).setSickness(false);
        for (String card : new String[] {"Plains", "True Believer", "Sylvan Safekeeper", "Genesis", "Call of the Herd"}) {
            addCardToZone(card, ai, ZoneType.Hand);
        }
        addCards("Swamp", 2, opp(game));
        fillLibrary(ai, 10);
        addCardToZone("Forest", ai, ZoneType.Library);
        fillLibrary(opp(game), 10);
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, ai);
        game.getAction().checkStateEffects(true);
        Round wayfarer = record(game, "Weathered Wayfarer");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Wayfarer searched " + wayfarer.log, 1, wayfarer.activated);
        AssertJUnit.assertEquals("and the land was still played " + gameStateToString(game), 2, ai.getLandsInPlay().size());
    }

    /**
     * Log 124039, turn 10: Haunting Echoes on a two-card graveyard, while Mind Sludge would first put GWW's whole hand
     * (three Mystic Enforcers) there for Echoes to take the copies from the library next turn.
     */
    @Test
    public void testMindSludgeBeforeHauntingEchoes() {
        Game game = mbcTurn(5, "Haunting Echoes", "Mind Sludge");
        Player gww = opp(game);
        for (String card : new String[] {"Mystic Enforcer", "Mystic Enforcer", "Mystic Enforcer"}) {
            addCardToZone(card, gww, ZoneType.Hand);
        }
        addCardToZone("Elephant Guide", gww, ZoneType.Graveyard);
        addCardToZone("Glowrider", gww, ZoneType.Graveyard);
        addCardToZone("Mystic Enforcer", gww, ZoneType.Library);
        addCardToZone("Glowrider", gww, ZoneType.Library);
        Round sludge = record(game, "Mind Sludge");
        Round echoes = record(game, "Haunting Echoes");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Mind Sludge first " + sludge.log + echoes.log, 1, sludge.cast);
        AssertJUnit.assertEquals("Echoes waits " + echoes.log, 0, echoes.cast);
    }

    /** Log 124411, turn 9: Mutilate paid with four Swamps, Cabal Coffers untouched. Coffers makes four, leaving two Swamps open. */
    @Test
    public void testCabalCoffersPaysMutilate() {
        Game game = mbcTurn(4, "Mutilate");
        Player ai = game.getPlayers().get(1);
        addCard("Cabal Coffers", ai);
        addCard("Glory", opp(game)).setSickness(false);
        addCard("Mystic Enforcer", opp(game)).setSickness(false);
        Round mutilate = record(game, "Mutilate");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Mutilate cast " + mutilate.log, 1, mutilate.cast);
        AssertJUnit.assertEquals("two Swamps still open " + gameStateToString(game), 2,
                CardLists.count(ai.getCardsIn(ZoneType.Battlefield), c -> c.getName().equals("Swamp") && !c.isTapped()));
    }

    // ---- series 4 (2026-11-06 logs, UG Madness vs MBC) ----

    /** A spell by the opponent on the stack, aimed at {@code target}. */
    private void oppCasts(Game game, String spell, Card target) {
        Card card = addCardToZone(spell, opp(game), ZoneType.Hand);
        SpellAbility sa = card.getFirstSpellAbility();
        sa.setActivatingPlayer(opp(game));
        sa.getTargets().add(target);
        game.getStackZone().add(card);
        game.getStack().add(sa);
    }

    private boolean willActivate(Player ai, SpellAbility sa) {
        sa.setActivatingPlayer(ai);
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }

    private SpellAbility activated(Card card) {
        return card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
    }

    /** Log 101054, turns 14 and 18: Visara tapped in MBC's own turn, in response to a Daze, and couldn't block. */
    @Test
    public void testVisaraNotInOwnTurnEvenWithSomethingOnTheStack() {
        Game game = visaraBoard(PhaseType.MAIN2, true);
        Player ai = game.getPlayers().get(1);
        Card visara = findCardWithName(game, "Visara the Dreadful");
        oppCasts(game, "Shock", findCardWithName(game, "Anurid Brushhopper"));
        AssertJUnit.assertFalse(willActivate(ai, activated(visara)));
    }

    /** On the opponent's turn it still answers what is on the stack. */
    @Test
    public void testVisaraAnswersOnTheOpponentsTurn() {
        Game game = visaraBoard(PhaseType.MAIN1, false);
        Player ai = game.getPlayers().get(1);
        Card visara = findCardWithName(game, "Visara the Dreadful");
        oppCasts(game, "Shock", findCardWithName(game, "Anurid Brushhopper"));
        AssertJUnit.assertTrue(willActivate(ai, activated(visara)));
    }

    /** MBC with {@code swamps} Swamps and a Skeletal Scrying: the graveyard holds three spare cards. */
    private Game scryingBoard(PhaseType phase, boolean aiTurn) {
        Game game = mbcTurn(5, "Skeletal Scrying");
        Player ai = game.getPlayers().get(1);
        for (String card : new String[] {"Duress", "Duress", "Swamp"}) {
            addCardToZone(card, ai, ZoneType.Graveyard);
        }
        game.getPhaseHandler().devModeSet(phase, aiTurn ? ai : opp(game));
        return game;
    }

    /** Log 101054, comment 1: Skeletal Scrying waits for the end of the opponent's turn, to draw as many as possible. */
    @Test
    public void testScryingWaitsForTheOpponentsEndStep() {
        Game game = scryingBoard(PhaseType.MAIN1, true);
        Round own = record(game, "Skeletal Scrying");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("not in its own turn " + own.log, 0, own.cast);
    }

    @Test
    public void testScryingAtTheOpponentsEndStep() {
        Game game = scryingBoard(PhaseType.END_OF_TURN, false);
        Round end = record(game, "Skeletal Scrying");
        playUntilPhase(game, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("at the opponent's end step " + end.log, 1, end.cast);
    }

    /** Log 101054, comment 1: Diabolic Tutor for Riptide Replicator (a token every turn) rather than Undead Gladiator. */
    @Test
    public void testTutorForTheTokenEngine() {
        Game game = mbcTurn(7, "Diabolic Tutor");
        Player ai = game.getPlayers().get(1);
        addCardToZone("Undead Gladiator", ai, ZoneType.Library);
        addCardToZone("Riptide Replicator", ai, ZoneType.Library);
        Round round = record(game, "Diabolic Tutor");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Diabolic Tutor should be cast " + round.log, 1, round.cast);
        AssertJUnit.assertTrue("Riptide Replicator fetched " + gameStateToString(game),
                ai.getCardsIn(ZoneType.Hand, ZoneType.Battlefield, ZoneType.Stack).anyMatch(c -> c.getName().equals("Riptide Replicator")));
    }
}
