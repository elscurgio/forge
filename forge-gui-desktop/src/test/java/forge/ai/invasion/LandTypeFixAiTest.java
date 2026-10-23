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

/** Land type changers (AILogic$ LandTypeFix): turn a spare land into the type a spell in hand is missing. */
public class LandTypeFixAiTest extends AITest {

    @Test
    public void testDreamThrushLetsForestsCastABlueSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Dream Thrush", ai).setSickness(false);
        addCards("Forest", 2, ai);
        playTurnWith(game, ai, "Merfolk of the Pearl Trident");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Merfolk of the Pearl Trident", ZoneType.Battlefield));
    }

    @Test
    public void testKavuRecluseLetsIslandsCastAGreenSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Kavu Recluse", ai).setSickness(false);
        addCards("Island", 2, ai);
        playTurnWith(game, ai, "Llanowar Elves");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Llanowar Elves", ZoneType.Battlefield));
    }

    @Test
    public void testTundraKavuLetsMountainsCastAWhiteSpell() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Tundra Kavu", ai).setSickness(false);
        addCards("Mountain", 2, ai);
        playTurnWith(game, ai, "Benalish Trapper");

        AssertJUnit.assertEquals(1, countCardsWithName(game, "Benalish Trapper", ZoneType.Battlefield));
    }

    @Test
    public void testNoChangeWhenTheLandsPay() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card thrush = addCard("Dream Thrush", ai);
        thrush.setSickness(false);
        addCards("Island", 2, ai);
        addCardToZone("Merfolk of the Pearl Trident", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = thrush.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        sa.setActivatingPlayer(ai);

        AssertJUnit.assertFalse(SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay());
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
