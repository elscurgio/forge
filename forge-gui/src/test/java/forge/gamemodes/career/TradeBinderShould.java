package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The trade binder offered between events: bloc cards with rares over-represented, traded one for one at the same
 * rarity.
 */
public class TradeBinderShould {
    private CareerEditions invasion;

    @BeforeClass
    public void readInvasion() {
        invasion = CareerEditions.forBloc(Paths.get("res"), "Invasion Block");
    }

    private static Map<String, Integer> collection(Object... nameThenCount) {
        Map<String, Integer> cards = new HashMap<>();
        for (int i = 0; i < nameThenCount.length; i += 2) {
            cards.put((String) nameThenCount[i], (Integer) nameThenCount[i + 1]);
        }
        return cards;
    }

    @Test
    public void offerAThirdOfItsCardsAtEachRarity() {
        TradeBinder binder = TradeBinder.fill(invasion, collection(), 1);

        assertThat(binder.getCards()).hasSize(30).doesNotHaveDuplicates();
        assertThat(binder.getCards()).filteredOn(card -> invasion.getRarity(card).equals("R")).hasSize(10);
        assertThat(binder.getCards()).filteredOn(card -> invasion.getRarity(card).equals("U")).hasSize(10);
        assertThat(binder.getCards()).filteredOn(card -> invasion.getRarity(card).equals("C")).hasSize(10);
    }

    @Test
    public void neverOfferABasicLandOrACardAlreadyOwnedFourTimes() {
        Map<String, Integer> owned = collection();
        for (String card : invasion.getCardNames()) {
            if ("R".equals(invasion.getRarity(card)) && !card.equals("Pernicious Deed")) {
                owned.put(card, 4);
            }
        }

        TradeBinder binder = TradeBinder.fill(invasion, owned, 2);

        assertThat(binder.getCards()).noneMatch(card -> "L".equals(invasion.getRarity(card)));
        assertThat(binder.getCards()).filteredOn(card -> invasion.getRarity(card).equals("R")).containsExactly("Pernicious Deed");
    }

    @Test
    public void fillTheSameBinderFromTheSameSeed() {
        assertThat(TradeBinder.fill(invasion, collection(), 3).getCards())
                .isEqualTo(TradeBinder.fill(invasion, collection(), 3).getCards());
    }

    @Test
    public void tradeOneCardForOneOfTheSameRarity() {
        TradeBinder binder = TradeBinder.fill(invasion, collection(), 4);
        String rare = binder.getCards().stream().filter(card -> invasion.getRarity(card).equals("R")).findFirst().get();
        Map<String, Integer> owned = collection("Pernicious Deed", 1);
        if (rare.equals("Pernicious Deed")) {
            owned = collection("Spiritmonger", 1);
        }
        String given = owned.keySet().iterator().next();

        binder.trade(given, rare, owned);

        assertThat(owned).doesNotContainKey(given).containsEntry(rare, 1);
        assertThat(binder.getCards()).doesNotContain(rare).hasSize(29);
    }

    @Test
    public void refuseATradeAcrossRarities() {
        TradeBinder binder = TradeBinder.fill(invasion, collection(), 5);
        String rare = binder.getCards().stream().filter(card -> invasion.getRarity(card).equals("R")).findFirst().get();

        assertThatThrownBy(() -> binder.trade("Harrow", rare, collection("Harrow", 2)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void refuseToGiveACardThatIsNotOwned() {
        TradeBinder binder = TradeBinder.fill(invasion, collection(), 6);
        String common = binder.getCards().stream().filter(card -> invasion.getRarity(card).equals("C")).findFirst().get();
        String otherCommon = common.equals("Harrow") ? "Recoil" : "Harrow";

        assertThatThrownBy(() -> binder.trade(otherCommon, common, collection()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
