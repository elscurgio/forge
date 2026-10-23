package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The trade binder offered between events: 30 rares the collection lacks, each playset bought for one joker.
 */
public class TradeBinderShould {
    private CareerEditions invasion;

    @BeforeClass
    public void readInvasion() {
        invasion = CareerEditions.forBloc(Paths.get("res"), "Invasion Block");
    }

    private static CareerProgress withJokers(int jokers) {
        CareerProgress progress = new CareerProgress();
        if (jokers > 0) {
            progress.finish(CareerEventTier.parse(Arrays.asList("Solo|8|3|1|false|precons|-")).get(0),
                    CareerEventTier.parse(Arrays.asList("Solo|8|3|1|false|precons|-")), jokers - 1);
        }
        return progress;
    }

    @Test
    public void offerThirtyDifferentRares() {
        TradeBinder binder = TradeBinder.fill(invasion, new HashMap<>(), 1);

        assertThat(binder.getCards()).hasSize(TradeBinder.SIZE).doesNotHaveDuplicates();
        assertThat(binder.getCards()).allMatch(card -> "R".equals(invasion.getRarity(card)) || "M".equals(invasion.getRarity(card)));
    }

    @Test
    public void neverOfferARareAlreadyOwned() {
        Map<String, Integer> owned = new HashMap<>();
        for (String card : invasion.getCardNames()) {
            if ("R".equals(invasion.getRarity(card)) && !card.equals("Pernicious Deed")) {
                owned.put(card, 4);
            }
        }

        TradeBinder binder = TradeBinder.fill(invasion, owned, 2);

        assertThat(binder.getCards()).containsExactly("Pernicious Deed");
    }

    @Test
    public void fillTheSameBinderFromTheSameSeed() {
        assertThat(TradeBinder.fill(invasion, new HashMap<>(), 3).getCards())
                .isEqualTo(TradeBinder.fill(invasion, new HashMap<>(), 3).getCards());
    }

    @Test
    public void sellAPlaysetForOneJoker() {
        TradeBinder binder = TradeBinder.fill(invasion, new HashMap<>(), 4);
        String rare = binder.getCards().get(0);
        Map<String, Integer> owned = new HashMap<>();
        CareerProgress progress = withJokers(2);

        binder.buy(rare, owned, progress);

        assertThat(owned).containsEntry(rare, 4);
        assertThat(progress.getJokers()).isEqualTo(1);
        assertThat(binder.getCards()).doesNotContain(rare).hasSize(TradeBinder.SIZE - 1);
    }

    @Test
    public void refuseToSellWithoutAJoker() {
        TradeBinder binder = TradeBinder.fill(invasion, new HashMap<>(), 5);
        String rare = binder.getCards().get(0);
        Map<String, Integer> owned = new HashMap<>();

        assertThatThrownBy(() -> binder.buy(rare, owned, withJokers(0))).isInstanceOf(IllegalStateException.class);
        assertThat(owned).isEmpty();
        assertThat(binder.getCards()).contains(rare);
    }

    @Test
    public void refuseACardThatIsNotInTheBinder() {
        TradeBinder binder = TradeBinder.fill(invasion, new HashMap<>(), 6);

        assertThatThrownBy(() -> binder.buy("Harrow", new HashMap<>(), withJokers(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
