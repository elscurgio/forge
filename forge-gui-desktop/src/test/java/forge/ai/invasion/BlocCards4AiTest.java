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
