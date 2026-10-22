package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Questing Phelddagrif: a 4/4 for four. Each ability gives the opponent something (a Hippo, 2 life, a card), so the
 * AI uses one only when it pays off: flying for lethal damage, +1/+1 or protection to win a fight. Nothing out of
 * combat for no reason.
 */
public class QuestingPhelddagrifAiTest extends AITest {

    @Test
    public void testCastsIt() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCardToZone("Questing Phelddagrif", ai, ZoneType.Hand);
        addCards("Forest", 2, ai);
        addCard("Plains", ai);
        addCard("Island", ai);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        playUntilPhase(game, PhaseType.END_OF_TURN);
        playUntilStackClear(game);

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Questing Phelddagrif", ZoneType.Battlefield));
    }

    @Test
    public void testDoesNothingOutOfCombat() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card grif = setUp(game, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        for (SpellAbility sa : grif.getSpellAbilities()) {
            if (sa.isActivatedAbility()) {
                AssertJUnit.assertFalse(sa.getDescription(), willActivate(ai, sa));
            }
        }
    }

    @Test
    public void testFliesOverAGroundBlockerForLethal() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        setUp(game, ai);
        addCard("Hill Giant", opponent);
        opponent.setLife(4, null);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertTrue("the AI should fly over the Hill Giant for lethal", opponent.getLife() <= 0 || game.isGameOver());
    }

    @Test
    public void testGivesTheOpponentNothingForAPlainAttack() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        setUp(game, ai);
        addCard("Hill Giant", opponent);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);

        playUntilPhase(game, PhaseType.END_OF_TURN);

        AssertJUnit.assertEquals("no Hippo for the opponent", 0, countCardsWithName(game, "Hippo Token", ZoneType.Battlefield));
        AssertJUnit.assertEquals("no card for the opponent", 0, opponent.getCardsIn(ZoneType.Hand).size());
        AssertJUnit.assertEquals("no life for the opponent", 0, opponent.getLifeGainedThisTurn());
    }

    private Card setUp(Game game, Player ai) {
        Card grif = addCard("Questing Phelddagrif", ai);
        grif.setSickness(false);
        addCard("Forest", ai);
        addCard("Plains", ai);
        addCard("Island", ai);
        game.getAction().checkStateEffects(true);
        return grif;
    }

    private boolean willActivate(Player ai, SpellAbility sa) {
        sa.setActivatingPlayer(ai);
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }
}
