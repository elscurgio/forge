package forge.ai.premodern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.testng.annotations.Test;

import forge.ai.AITest;
import forge.ai.AiCostDecision;
import forge.game.card.Card;
import forge.game.cost.CostPayment;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.zone.ZoneType;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

public class PremodernPaymentSignalTest extends AITest {
    @Test
    public void p11OnlyAResponsiveOpponentChangesThePreferredLegalPayment() {
        int afterIsland = blueAfterPayment(true);
        int afterForest = blueAfterPayment(false);
        assertEquals(afterIsland, 1);
        assertEquals(afterForest, 2);
        var profile = new DeckProfile("signal-test", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "Signal fixture", List.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var deck = new Registration(profile, Map.of("Counterspell", 4, "Island", 56),
                Map.of("Mountain", 15), "b".repeat(64));
        var context = new SeatContext(SeatContext.Seat.SECOND, deck, deck, 1, List.of());
        var view = new AuthorizedView(context, 1, 1, "MAIN1", context.seat(),
                new AuthorizedView.Totals(20, 1, 50), new AuthorizedView.Totals(20, 7, 50), List.of());
        var island = payment("a-island");
        var forest = payment("b-forest");
        var decision = new Decision(view, List.of(forest, island));

        assertEquals(decision.resolve(choose(new OpponentResponseModel(75), decision,
                island, forest, afterIsland, afterForest)), forest);
        assertEquals(decision.resolve(choose(new OpponentResponseModel(0), decision,
                island, forest, afterIsland, afterForest)), island);
        var unlisted = new OpponentResponseModel(100);
        assertEquals(unlisted.score(deck, "Force of Will", afterForest, 2, 10, 30), 10);
    }

    private static Action payment(String key) {
        return new Action(new Action.Key(key, 0), Action.Kind.MANA, List.of(), 0, List.of(), List.of(key));
    }

    private static Decision.Selection choose(OpponentResponseModel model, Decision decision,
                                             Action island, Action forest, int afterIsland, int afterForest) {
        Simulator simulator = request -> {
            var deck = request.decision().view().context().own();
            return request.result(Map.of(
                    island.key(), model.score(deck, "Counterspell", afterIsland, 2, 10, 30),
                    forest.key(), model.score(deck, "Counterspell", afterForest, 2, 10, 30)), 2, true);
        };
        var search = new DecisionSearch(simulator, Simulator.Mode.ALL_CHOICES, 32, 256,
                current -> Optional.empty(), current -> Optional.empty(), current -> Optional.empty());
        return search.choose(decision, false, 911).selection();
    }

    private int blueAfterPayment(boolean useIsland) {
        var game = initAndCreateGame();
        var player = game.getPlayers().get(1);
        Card first = addCard("Island", player);
        Card second = addCard("Island", player);
        Card forest = addCard("Forest", player);
        Card sphere = addCardToZone("Chromatic Sphere", player, ZoneType.Hand);
        assertFalse(player.getCardsIn(ZoneType.Hand).stream().anyMatch(card -> "Counterspell".equals(card.getName())));
        game.getAction().checkStateEffects(true);

        var source = useIsland ? first : forest;
        var mana = source.getManaAbilities().getFirst();
        mana.setActivatingPlayer(player);
        assertTrue(mana.canPlay());
        assertTrue(new CostPayment(mana.getPayCosts(), mana).payComputerCosts(new AiCostDecision(player, mana, false)));
        mana.resolve();
        assertTrue(source.isTapped());

        var spell = sphere.getFirstSpellAbility();
        spell.setActivatingPlayer(player);
        var cost = new ManaCostBeingPaid(spell.getPayCosts().getTotalMana());
        assertTrue(player.getManaPool().payManaCostFromPool(cost, spell, false, new ArrayList<>()));
        assertTrue(cost.isPaid());
        return (first.isUntapped() ? 1 : 0) + (second.isUntapped() ? 1 : 0);
    }
}
