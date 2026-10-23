package forge.ai.invasion;

import forge.ai.AITest;
import forge.ai.ColorTricks;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Color changers (AILogic$ ColorTrick): dodge a spell that targets by color, or keep a blocker from blocking. */
public class ColorTricksAiTest extends AITest {

    @Test
    public void testTidalVisionaryDodgesSlay() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card visionary = addCard("Tidal Visionary", ai);
        visionary.setSickness(false);
        Card bears = addCard("Grizzly Bears", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        castAt(game, opponent, "Slay", bears);
        SpellAbility sa = activated(visionary);

        AssertJUnit.assertTrue(willActivate(ai, sa));
        AssertJUnit.assertTrue(sa.findSubAbilityByType(ApiType.Animate).getTargets().contains(bears));
        AssertJUnit.assertFalse("not green any more", "green".equalsIgnoreCase(ColorTricks.takePlanned(visionary)));
    }

    @Test
    public void testTidalVisionarySavesTheBearsInPlay() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card visionary = addCard("Tidal Visionary", ai);
        visionary.setSickness(false);
        addCard("Grizzly Bears", ai);
        fillLibrary(ai, 10);
        fillLibrary(opponent, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        Card bears = game.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Grizzly Bears")).findFirst().get();
        castAt(game, opponent, "Slay", bears);

        playUntilStackClear(game);

        AssertJUnit.assertTrue("Slay fizzles on a creature that is no longer green",
                ai.getCardsIn(ZoneType.Battlefield).anyMatch(c -> c.getName().equals("Grizzly Bears")));
    }

    @Test
    public void testRainbowCrowDodgesWallop() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card crow = addCard("Rainbow Crow", ai);
        addCard("Island", ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opponent);
        castAt(game, opponent, "Wallop", crow);
        SpellAbility sa = activated(crow);

        AssertJUnit.assertTrue(willActivate(ai, sa));
        String color = ColorTricks.takePlanned(crow);
        AssertJUnit.assertTrue("neither blue nor black: " + color, !"blue".equalsIgnoreCase(color) && !"black".equalsIgnoreCase(color));
    }

    @Test
    public void testTidalVisionaryTurnsABlockerBlackForAProtectedAttacker() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card visionary = addCard("Tidal Visionary", ai);
        visionary.setSickness(false);
        addCard("Llanowar Knight", ai).setSickness(false);
        Card bears = addCard("Grizzly Bears", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = activated(visionary);

        AssertJUnit.assertTrue(willActivate(ai, sa));
        AssertJUnit.assertTrue(sa.findSubAbilityByType(ApiType.Animate).getTargets().contains(bears));
        AssertJUnit.assertEquals("black", ColorTricks.takePlanned(visionary).toLowerCase());
    }

    @Test
    public void testMetathranTransportTurnsItsBlockerBlue() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card transport = addCard("Metathran Transport", ai);
        transport.setSickness(false);
        addCard("Island", ai);
        Card angel = addCard("Serra Angel", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbility sa = activated(transport);

        AssertJUnit.assertTrue(willActivate(ai, sa));
        AssertJUnit.assertTrue(sa.getTargets().contains(angel));
    }

    @Test
    public void testNoTrickWithoutAReason() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card visionary = addCard("Tidal Visionary", ai);
        visionary.setSickness(false);
        addCard("Grizzly Bears", ai);
        addCard("Grizzly Bears", game.getPlayers().get(0));
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(willActivate(ai, activated(visionary)));
    }

    private void castAt(Game game, Player caster, String spell, Card target) {
        Card card = addCardToZone(spell, caster, ZoneType.Hand);
        SpellAbility sa = card.getFirstSpellAbility();
        sa.setActivatingPlayer(caster);
        sa.getTargets().add(target);
        game.getStackZone().add(card);
        game.getStack().add(sa);
    }

    private SpellAbility activated(Card card) {
        return card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
    }

    private boolean willActivate(Player ai, SpellAbility sa) {
        sa.setActivatingPlayer(ai);
        return SpellApiToAi.Converter.get(sa).canPlayWithSubs(ai, sa).willingToPlay();
    }
}
