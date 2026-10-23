package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilAbility;
import forge.ai.PlayerControllerAi;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** The last Invasion bloc cards: each needed a logic of its own, with the rule the user validated. */
public class BlocCards4AiTest extends AITest {

    @Test
    public void testBendOrBreakWithMoreLands() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card bend = addCardToZone("Bend or Break", ai, ZoneType.Hand);
        addCards("Mountain", 7, ai);
        addCards("Forest", 3, game.getPlayers().get(0));
        SpellAbility sa = mainPhase(game, ai, bend);

        AssertJUnit.assertTrue(willCast(ai, sa));
    }

    @Test
    public void testBendOrBreakNotWhenBehindOnLands() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card bend = addCardToZone("Bend or Break", ai, ZoneType.Hand);
        addCards("Mountain", 4, ai);
        addCards("Forest", 6, game.getPlayers().get(0));
        SpellAbility sa = mainPhase(game, ai, bend);

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    @Test
    public void testBendOrBreakSplitsItsLandsEvenly() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card bend = addCardToZone("Bend or Break", ai, ZoneType.Hand);
        addCards("Mountain", 3, ai);
        addCards("Island", 3, ai);
        SpellAbility sa = mainPhase(game, ai, bend);
        SpellAbility piles = sa.getAdditionalAbility("RepeatSubAbility").findSubAbilityByType(forge.game.ability.ApiType.TwoPiles);

        CardCollection pile = ((PlayerControllerAi) ai.getController()).getAi()
                .chooseCardsForEffect(ai.getLandsInPlay(), piles, 0, 6, false, null);
        AssertJUnit.assertEquals("half the lands", 3, pile.size());
        AssertJUnit.assertTrue("both colors in the pile", pile.anyMatch(c -> c.getName().equals("Island"))
                && pile.anyMatch(c -> c.getName().equals("Mountain")));
    }

    @Test
    public void testGoblinGameFinishesALowOpponent() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card goblinGame = addCardToZone("Goblin Game", ai, ZoneType.Hand);
        addCards("Mountain", 7, ai);
        opponent.setLife(5, null);
        SpellAbility sa = mainPhase(game, ai, goblinGame);

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertEquals("as many items as the opponent's life", 5,
                ((PlayerControllerAi) ai.getController()).getAi().chooseNumber(sa, "", 1, 99));
    }

    @Test
    public void testGoblinGameNotAgainstAHealthyOpponent() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card goblinGame = addCardToZone("Goblin Game", ai, ZoneType.Hand);
        addCards("Mountain", 7, ai);
        SpellAbility sa = mainPhase(game, ai, goblinGame);

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    @Test
    public void testBreakingWaveTapsTheirAttackers() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card wave = addCardToZone("Breaking Wave", ai, ZoneType.Hand);
        addCards("Island", 6, ai);
        addCard("Grizzly Bears", ai).tap(true, null, null);
        addCard("Serra Angel", opponent).setSickness(false);
        addCard("Hill Giant", opponent).setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_BEGIN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, wave.getFirstSpellAbility()));
    }

    @Test
    public void testBreakingWaveNotWhenItTapsMoreOfOurs() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card wave = addCardToZone("Breaking Wave", ai, ZoneType.Hand);
        addCards("Island", 6, ai);
        addCard("Serra Angel", ai);
        addCard("Hill Giant", ai);
        addCard("Grizzly Bears", opponent).setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_BEGIN, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willCast(ai, wave.getFirstSpellAbility()));
    }

    @Test
    public void testNoxiousVaporsAgainstAFullHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card vapors = addCardToZone("Noxious Vapors", ai, ZoneType.Hand);
        addCards("Swamp", 3, ai);
        for (int i = 0; i < 5; i++) {
            addCardToZone("Grizzly Bears", game.getPlayers().get(0), ZoneType.Hand);
        }
        AssertJUnit.assertTrue(willCast(ai, mainPhase(game, ai, vapors)));
    }

    @Test
    public void testNoxiousVaporsNotWithAHandOfItsOwn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card vapors = addCardToZone("Noxious Vapors", ai, ZoneType.Hand);
        addCards("Swamp", 3, ai);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Hill Giant", ai, ZoneType.Hand);
            addCardToZone("Grizzly Bears", game.getPlayers().get(0), ZoneType.Hand);
        }
        AssertJUnit.assertFalse(willCast(ai, mainPhase(game, ai, vapors)));
    }

    @Test
    public void testPlanarOverlayAgainstADomainDeck() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card overlay = addCardToZone("Planar Overlay", ai, ZoneType.Hand);
        addCards("Island", 3, ai);
        for (String basic : new String[] {"Plains", "Swamp", "Mountain", "Forest"}) {
            addCard(basic, opponent);
        }
        AssertJUnit.assertTrue(willCast(ai, mainPhase(game, ai, overlay)));
    }

    @Test
    public void testPlanarOverlayNotAgainstAnEvenDomain() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card overlay = addCardToZone("Planar Overlay", ai, ZoneType.Hand);
        addCards("Island", 2, ai);
        addCard("Swamp", ai);
        addCard("Plains", opponent);
        addCard("Forest", opponent);
        AssertJUnit.assertFalse(willCast(ai, mainPhase(game, ai, overlay)));
    }

    @Test
    public void testManaMazeAgainstAOneColorDeck() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Island", 2, ai);
        addCardToZone("Lightning Bolt", ai, ZoneType.Library);
        addCards("Grizzly Bears", 2, opponent);
        playTurnWith(game, ai, "Mana Maze");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Mana Maze", ZoneType.Battlefield));
    }

    @Test
    public void testManaMazeNotAgainstTwoColors() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCards("Island", 2, ai);
        addCardToZone("Lightning Bolt", ai, ZoneType.Library);
        addCard("Grizzly Bears", opponent);
        addCard("Serra Angel", opponent);
        playTurnWith(game, ai, "Mana Maze");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Mana Maze", ZoneType.Hand));
    }

    @Test
    public void testMaliciousAdviceTapsTheBlockerForLethal() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card advice = addCardToZone("Malicious Advice", ai, ZoneType.Hand);
        addCards("Island", 2, ai);
        addCards("Swamp", 2, ai);
        addCards("Hill Giant", 2, ai).forEach(c -> c.setSickness(false));
        Card bears = addCard("Grizzly Bears", opponent);
        opponent.setLife(6, null);
        SpellAbility sa = mainPhase(game, ai, advice);

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertTrue(sa.getTargets().contains(bears));
        AssertJUnit.assertEquals(1, sa.getXManaCostPaid().intValue());
    }

    @Test
    public void testMaliciousAdviceNotWithoutLethal() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card advice = addCardToZone("Malicious Advice", ai, ZoneType.Hand);
        addCards("Island", 2, ai);
        addCards("Swamp", 2, ai);
        addCards("Hill Giant", 2, ai).forEach(c -> c.setSickness(false));
        addCard("Grizzly Bears", opponent);

        AssertJUnit.assertFalse(willCast(ai, mainPhase(game, ai, advice)));
    }

    @Test
    public void testDivineLightShieldsAnAttackIntoABiggerBlocker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card light = addCardToZone("Divine Light", ai, ZoneType.Hand);
        addCard("Plains", ai);
        addCard("Hill Giant", ai).setSickness(false);
        addCard("Serra Angel", game.getPlayers().get(0));

        AssertJUnit.assertTrue(willCast(ai, mainPhase(game, ai, light)));
    }

    @Test
    public void testDivineLightNotWithoutBlockers() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card light = addCardToZone("Divine Light", ai, ZoneType.Hand);
        addCard("Plains", ai);
        addCard("Hill Giant", ai).setSickness(false);

        AssertJUnit.assertFalse(willCast(ai, mainPhase(game, ai, light)));
    }

    @Test
    public void testFalseDawnUnlocksABlueSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Plains", 3, ai);
        addCardToZone("Merfolk of the Pearl Trident", ai, ZoneType.Hand);
        playTurnWith(game, ai, "False Dawn");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "False Dawn", ZoneType.Graveyard));
        AssertJUnit.assertEquals("cast with white mana", 1, countCardsWithName(game, "Merfolk of the Pearl Trident", ZoneType.Battlefield));
    }

    @Test
    public void testUnnaturalSelectionLinesUpATsabosDecree() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card selection = addCard("Unnatural Selection", ai);
        addCardToZone("Tsabo's Decree", ai, ZoneType.Hand);
        addCards("Swamp", 7, ai);
        addCards("Grizzly Bears", 2, opponent);
        addCard("Hill Giant", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = selection.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();

        AssertJUnit.assertTrue(willCast(ai, sa));
        AssertJUnit.assertEquals("the Bears' type, the most common", "Bear", selection.getChosenType());
        AssertJUnit.assertTrue("on the Hill Giant", sa.findSubAbilityByType(forge.game.ability.ApiType.Animate)
                .getTargets().getTargetCards().stream().allMatch(c -> c.getName().equals("Hill Giant")));
    }

    @Test
    public void testUnnaturalSelectionWaitsWithoutASweep() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card selection = addCard("Unnatural Selection", ai);
        addCards("Swamp", 7, ai);
        addCards("Grizzly Bears", 2, opponent);
        addCard("Hill Giant", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = selection.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();

        AssertJUnit.assertFalse(willCast(ai, sa));
    }

    @Test
    public void testPulseOfLlanowarLetsForestsPayBlue() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Pulse of Llanowar", ai);
        addCards("Forest", 2, ai);
        playTurnWith(game, ai, "Merfolk of the Pearl Trident");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Merfolk of the Pearl Trident", ZoneType.Battlefield));
    }

    @Test
    public void testCastsPulseOfLlanowar() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Forest", 4, ai);
        playTurnWith(game, ai, "Pulse of Llanowar");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Pulse of Llanowar", ZoneType.Battlefield));
    }

    private void playTurnWith(Game game, Player ai, String spell) {
        addCardToZone(spell, ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);
    }

    private SpellAbility mainPhase(Game game, Player ai, Card card) {
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = card.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private boolean willCast(Player ai, SpellAbility sa) {
        sa.setActivatingPlayer(ai);
        for (SpellAbility version : ComputerUtilAbility.getOriginalAndAltCostAbilities(List.of(sa), ai)) {
            if (SpellApiToAi.Converter.get(version).canPlayWithSubs(ai, version).willingToPlay()) {
                return true;
            }
        }
        return false;
    }
}
