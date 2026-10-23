package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilAbility;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.Trigger;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** A third set of Invasion bloc cards outside the Career AI decks. */
public class BlocCards3AiTest extends AITest {

    @Test
    public void testMartyrsTombWaitsForDamage() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card tomb = addCard("Martyrs' Tomb", ai);
        addCard("Grizzly Bears", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertFalse(willCast(ai, activated(tomb)));
    }

    @Test
    public void testProtectiveSphereWaitsForDamage() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card sphere = addCard("Protective Sphere", ai);
        addCard("Plains", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertFalse(willCast(ai, activated(sphere)));
    }

    @Test
    public void testDiabolicIntentSacrificesAToken() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card intent = addCardToZone("Diabolic Intent", ai, ZoneType.Hand);
        addCards("Swamp", 2, ai);
        addToken("g_1_1_saproling", ai);
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, intent.getFirstSpellAbility()));
    }

    @Test
    public void testDiabolicIntentKeepsAGoodCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card intent = addCardToZone("Diabolic Intent", ai, ZoneType.Hand);
        addCards("Swamp", 2, ai);
        addCard("Serra Angel", ai);
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willCast(ai, intent.getFirstSpellAbility()));
    }

    @Test
    public void testSuppressEmptiesAFullHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card suppress = addCardToZone("Suppress", ai, ZoneType.Hand);
        addCards("Swamp", 3, ai);
        for (int i = 0; i < 3; i++) {
            addCardToZone("Grizzly Bears", opponent, ZoneType.Hand);
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        // ChangeZoneAllAi plays on an 80% chance
        boolean cast = false;
        for (int i = 0; i < 20 && !cast; i++) {
            cast = willCast(ai, suppress.getFirstSpellAbility());
        }
        AssertJUnit.assertTrue(cast);
    }

    @Test
    public void testSuppressNotAgainstAnEmptyHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card suppress = addCardToZone("Suppress", ai, ZoneType.Hand);
        addCards("Swamp", 3, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willCast(ai, suppress.getFirstSpellAbility()));
    }

    @Test
    public void testMindExtractionAgainstAFullHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card extraction = addCardToZone("Mind Extraction", ai, ZoneType.Hand);
        addCards("Swamp", 3, ai);
        addToken("g_1_1_saproling", ai);
        addCard("Llanowar Elves", opponent);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Grizzly Bears", opponent, ZoneType.Hand);
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        // DiscardAi waits for the second main phase
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, extraction.getFirstSpellAbility()));
    }

    @Test
    public void testElfhameSanctuaryFetchesWhileShortOnLands() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sa = sanctuaryTrigger(game, ai, 2);

        AssertJUnit.assertTrue(SpellApiToAi.Converter.get(sa).doTrigger(ai, sa, false));
    }

    @Test
    public void testElfhameSanctuaryDrawsOnceTheLandsAreThere() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        SpellAbility sa = sanctuaryTrigger(game, ai, 6);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).doTrigger(ai, sa, false));
    }

    @Test
    public void testDiversionaryTacticsTapsTheirAttacker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card tactics = addCard("Diversionary Tactics", ai);
        addTokens("g_1_1_saproling", 2, ai);
        addCard("Serra Angel", opponent).setSickness(false);
        // TapAi taps the opponent's creatures before their attack (on its own turn only with PLAY_AGGRO)
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, activated(tactics)));
    }

    @Test
    public void testScoutingTrekWhenShortOnLands() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card trek = addCardToZone("Scouting Trek", ai, ZoneType.Hand);
        addCards("Forest", 2, ai);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Forest", ai, ZoneType.Library);
        }
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, trek.getFirstSpellAbility()));
    }

    @Test
    public void testManipulateFateCyclesWithIdleMana() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card fate = addCardToZone("Manipulate Fate", ai, ZoneType.Hand);
        addCards("Island", 2, ai);
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, fate.getFirstSpellAbility()));
    }

    @DataProvider(name = "cantrips")
    public static Object[][] cantrips() {
        return new Object[][] {{"Skyshroud Blessing"}, {"Shimmering Mirage"}, {"Sway of Illusion"}, {"Crystal Spray"}};
    }

    @Test(dataProvider = "cantrips")
    public void testCantripCycledAtTheEndOfTheOpponentsTurn(String name) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        addCardToZone(name, ai, ZoneType.Hand);
        for (String basic : new String[] {"Island", "Forest", "Plains"}) {
            addCards(basic, 2, ai);
        }
        addCard("Grizzly Bears", ai);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, opponent);
        game.getAction().checkStateEffects(true);

        playUntilNextTurn(game);

        AssertJUnit.assertEquals(name + " cycled", 1, countCardsWithName(game, name, ZoneType.Graveyard));
    }

    @Test(dataProvider = "cantrips")
    public void testCantripKeptOnTheAisOwnTurn(String name) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card card = addCardToZone(name, ai, ZoneType.Hand);
        addCards("Island", 3, ai);
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willCast(ai, card.getFirstSpellAbility()));
    }

    @Test
    public void testSquEesRevengeFlipsOnce() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card revenge = addCardToZone("Squee's Revenge", ai, ZoneType.Hand);
        addCards("Island", 2, ai);
        addCard("Mountain", ai);
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertTrue(willCast(ai, revenge.getFirstSpellAbility()));
        AssertJUnit.assertEquals(1, ((forge.ai.PlayerControllerAi) ai.getController()).getAi()
                .chooseNumber(revenge.getFirstSpellAbility(), "", 0, 99));
    }

    @Test
    public void testDesperateResearchNamesItsMostCommonCard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Swamp", 2, ai);
        // DigAi won't exile seven cards from a library of nine or fewer
        for (int i = 0; i < 7; i++) {
            addCardToZone("Grizzly Bears", ai, ZoneType.Library);
        }
        fillLibrary(ai, 3);
        addCardToZone("Desperate Research", ai, ZoneType.Hand);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);

        AssertJUnit.assertTrue("it names the Bears, its most common card", countCardsWithName(game, "Grizzly Bears", ZoneType.Hand) > 0);
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Runeclaw Bear", ZoneType.Hand));
    }

    private SpellAbility sanctuaryTrigger(Game game, Player ai, int lands) {
        Card sanctuary = addCard("Elfhame Sanctuary", ai);
        addCards("Forest", lands, ai);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Plains", ai, ZoneType.Library);
        }
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, ai);
        game.getAction().checkStateEffects(true);
        for (Trigger t : sanctuary.getTriggers()) {
            SpellAbility sa = t.ensureAbility();
            if (sa != null) {
                sa.setActivatingPlayer(ai);
                return sa;
            }
        }
        throw new AssertionError("no trigger on Elfhame Sanctuary");
    }

    private SpellAbility activated(Card card) {
        return card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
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
