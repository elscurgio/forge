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
 * Invasion cards whose ability costs something real (a land, the card itself, the whole board): the AI casts the card
 * and keeps the ability for when it pays off.
 */
public class RestraintAiTest extends AITest {

    @Test
    public void testCastsWhirlpoolWarrior() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Island", 3, ai);
        playTurnWith(game, ai, "Whirlpool Warrior");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Whirlpool Warrior", ZoneType.Battlefield));
    }

    @Test
    public void testWhirlpoolWarriorKeepsAGoodHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card warrior = addCard("Whirlpool Warrior", ai);
        addCard("Mountain", ai);
        for (int i = 0; i < 5; i++) {
            addCardToZone("Grizzly Bears", ai, ZoneType.Hand);
        }
        addCardToZone("Island", opponent, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertFalse("no wheel that refills the opponent's hand", willActivate(ai, warrior));
    }

    @Test
    public void testWhirlpoolWarriorReplacesADeadHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card warrior = addCard("Whirlpool Warrior", ai);
        addCards("Mountain", 6, ai);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Forest", ai, ZoneType.Hand);
        }
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertTrue("four extra lands are a dead hand", willActivate(ai, warrior));
    }

    @Test
    public void testCastsOvergrownEstate() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Plains", ai);
        addCard("Swamp", ai);
        addCard("Forest", ai);
        playTurnWith(game, ai, "Overgrown Estate");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Overgrown Estate", ZoneType.Battlefield));
    }

    @Test
    public void testOvergrownEstateKeepsTheLandsOfAHealthyAi() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card estate = addCard("Overgrown Estate", ai);
        addCards("Forest", 4, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);

        AssertJUnit.assertFalse(willActivate(ai, estate));
    }

    @Test
    public void testBloodfireInfusionDoesNotSweepItsOwnBoard() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card giant = addCard("Hill Giant", ai);
        addCards("Grizzly Bears", 2, ai);
        addCard("Grizzly Bears", opponent);
        addCard("Mountain", ai);
        Card infusion = addCard("Bloodfire Infusion", ai);
        infusion.attachToEntity(giant, null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willActivate(ai, infusion));
    }

    @Test
    public void testPollenRemedyWaitsForDamage() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card remedy = addCardToZone("Pollen Remedy", ai, ZoneType.Hand);
        addCard("Plains", ai);
        addCard("Grizzly Bears", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = remedy.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
    }

    private boolean willActivate(Player ai, Card source) {
        for (SpellAbility sa : source.getSpellAbilities()) {
            if (sa.isActivatedAbility()) {
                sa.setActivatingPlayer(ai);
                if (SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay()) {
                    return true;
                }
            }
        }
        return false;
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
}
