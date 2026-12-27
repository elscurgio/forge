package forge.ai.premodern;

import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import com.google.common.eventbus.Subscribe;
import forge.ai.simulation.GameCopier;
import forge.ai.simulation.GameStateEvaluator;
import forge.ai.simulation.SimulationController;
import forge.ai.simulation.SpellAbilityPicker;
import forge.util.MyRandom;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.event.GameEvent;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** T03A experiments documenting whether current Forge simulation primitives meet the isolation contract. */
public class PremodernIsolationSpikeTest extends PremodernAiTest {
    @Test
    public void gameCopierRetainsAnUnseenOpponentLibraryIdentity() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card hidden = addCardToZone("Lightning Bolt", opponent, ZoneType.Library);

        AssertJUnit.assertFalse(hidden.getView().canBeShownTo(ai.getView()));

        GameCopier copier = new GameCopier(game);
        copier.makeCopy(null, ai);
        Card copied = copier.find(hidden);

        AssertJUnit.assertNotNull(copied);
        AssertJUnit.assertEquals("Lightning Bolt", copied.getName());
    }

    @Test
    public void spellAbilityEvaluationConsumesTheGlobalRandomSource() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Mountain", ai);
        addCardToZone("Shock", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        SpellAbilityPicker picker = new SpellAbilityPicker(ai);
        List<SpellAbility> candidates = picker.getCandidateSpellsAndAbilities();
        int index = -1;
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i).isSpell()) {
                index = i;
                break;
            }
        }
        AssertJUnit.assertTrue("Expected a castable spell", index >= 0);

        GameStateEvaluator.Score score = new GameStateEvaluator().getScoreForGameState(game, ai);
        int lifeBefore = ai.getLife();
        int handBefore = ai.getCardsIn(ZoneType.Hand).size();
        int libraryBefore = ai.getCardsIn(ZoneType.Library).size();
        PhaseType phaseBefore = game.getPhaseHandler().getPhase();
        AtomicInteger realGameCallbacks = new AtomicInteger();
        game.subscribeToEvents(new Object() {
            @Subscribe
            public void onGameEvent(GameEvent event) {
                realGameCallbacks.incrementAndGet();
            }
        });

        CountingRandom tracked = new CountingRandom();
        Random previous = MyRandom.getRandom();
        try {
            MyRandom.setRandom(tracked);
            Random installed = MyRandom.getRandom();
            picker.evaluateSa(new SimulationController(score), game.getPhaseHandler().getPhase(), candidates, index);
            AssertJUnit.assertEquals(2, tracked.calls);
            AssertJUnit.assertSame(installed, MyRandom.getRandom());
            AssertJUnit.assertEquals(lifeBefore, ai.getLife());
            AssertJUnit.assertEquals(handBefore, ai.getCardsIn(ZoneType.Hand).size());
            AssertJUnit.assertEquals(libraryBefore, ai.getCardsIn(ZoneType.Library).size());
            AssertJUnit.assertEquals(phaseBefore, game.getPhaseHandler().getPhase());
            AssertJUnit.assertEquals(0, realGameCallbacks.get());
        } finally {
            MyRandom.setRandom(previous);
        }
    }

    private static final class CountingRandom extends Random {
        private static final long serialVersionUID = 1L;
        private int calls;

        @Override
        protected int next(int bits) {
            calls++;
            return 31;
        }
    }
}

