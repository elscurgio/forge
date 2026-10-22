package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A career from start to title on the shipped Invasion data: entering events, reporting the human's matches, opening
 * boosters and trading, with no game engine and no screen involved.
 */
public class CareerRunShould {
    private CareerEditions invasion;
    private List<CareerEventTier> tiers;
    private Map<String, OpponentPool> pools;
    private OpponentDeck domain;

    @BeforeClass
    public void readInvasion() throws IOException {
        Path res = Paths.get("res");
        invasion = CareerEditions.forBloc(res, "Invasion Block");
        tiers = CareerEventTier.parse(Files.readAllLines(res.resolve("career").resolve("events.txt")));
        pools = new HashMap<>();
        for (CareerEventTier tier : tiers) {
            pools.computeIfAbsent(tier.getPool(), source -> OpponentPool.load(res, invasion, source));
        }
        domain = pools.get(OpponentPool.PRECONS).find("Domain");
    }

    private CareerRun newRun(long seed) {
        return new CareerRun(CareerRun.newCareer("Test", invasion, domain, seed), invasion, tiers, pools, card -> true);
    }

    private CareerEventTier tier(String name) {
        return tiers.stream().filter(t -> t.getName().equals(name)).findFirst().get();
    }

    @Test
    public void startWithTheStarterDeckAsCollectionAndNoRating() {
        CareerRun run = newRun(1);

        assertThat(run.getData().getCollection().get("Harrow")).isEqualTo(3);
        assertThat(run.getData().getDeckMain()).isEqualTo(domain.getMain());
        assertThat(run.getData().getProgress().getRating()).isZero();
        assertThat(run.getEnterableTiers()).extracting(CareerEventTier::getName).containsExactly("FNM");
        assertThat(run.getBinder().getCards()).hasSize(30);
    }

    @Test
    public void payAFinishedEventAndRefillTheBinder() {
        CareerRun run = newRun(2);
        List<String> binderBefore = new ArrayList<>(run.getBinder().getCards());

        run.enter(tier("FNM"));
        assertThat(run.getCurrentOpponent()).isNotNull();
        for (int round = 0; round < 3; round++) {
            run.startMatch();
            run.reportMatch(true);
        }

        assertThat(run.getData().getCurrentEvent()).isNull();
        assertThat(run.getData().getProgress().getRating()).isEqualTo(4);
        assertThat(run.getData().getProgress().getUnopenedBoosters()).isEqualTo(8);
        assertThat(run.getData().getHistory()).hasSize(1);
        assertThat(run.getData().getHistory().get(0).getSwissWins()).isEqualTo(3);
        assertThat(run.getBinder().getCards()).isNotEqualTo(binderBefore);
    }

    @Test
    public void refuseASecondEventWhileOneIsUnderWay() {
        CareerRun run = newRun(3);
        run.enter(tier("FNM"));

        assertThatThrownBy(() -> run.enter(tier("FNM"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void countAMatchLeftUnfinishedAsALoss() {
        CareerRun run = newRun(4);
        run.enter(tier("FNM"));
        run.startMatch();

        run.resolveAbandonedMatch();

        assertThat(run.getData().getCurrentEvent().getEvent().getSwissLosses(CareerEvent.HUMAN)).isEqualTo(1);
        assertThat(run.getData().getCurrentEvent().isMatchInProgress()).isFalse();
    }

    @Test
    public void leaveAnEventWithNoMatchStartedAlone() {
        CareerRun run = newRun(5);
        run.enter(tier("FNM"));

        run.resolveAbandonedMatch();

        assertThat(run.getData().getCurrentEvent().getEvent().getMatches()).isEmpty();
    }

    @Test
    public void openABoosterIntoTheCollection() {
        CareerRun run = newRun(6);
        run.getData().getProgress().award(new CareerEventTier.Payout(1, 0));

        List<String> booster = run.openBooster("APC");

        assertThat(booster).hasSize(15);
        assertThat(run.getData().getProgress().getUnopenedBoosters()).isZero();
        for (String card : booster) {
            assertThat(run.getData().getCollection().get(card)).isPositive();
        }
    }

    @Test
    public void openSeveralBoostersSplitAmongTheSets() {
        CareerRun run = newRun(12);
        run.getData().getProgress().award(new CareerEventTier.Payout(8, 0));
        Map<String, Integer> split = new LinkedHashMap<>();
        split.put("INV", 3);
        split.put("APC", 2);

        List<String> cards = run.openBoosters(split);

        assertThat(cards).hasSize(5 * 15);
        assertThat(run.getData().getProgress().getUnopenedBoosters()).isEqualTo(3);
        assertThat(cards).noneMatch(card -> "L".equals(invasion.getRarity(card)));
        for (String card : cards) {
            assertThat(run.getData().getCollection().get(card)).isLessThanOrEqualTo(4);
        }
    }

    @Test
    public void refuseToOpenMoreBoostersThanTheReserveHolds() {
        CareerRun run = newRun(13);
        run.getData().getProgress().award(new CareerEventTier.Payout(2, 0));
        Map<String, Integer> split = new LinkedHashMap<>();
        split.put("INV", 3);

        assertThatThrownBy(() -> run.openBoosters(split)).isInstanceOf(IllegalStateException.class);
        assertThat(run.getData().getProgress().getUnopenedBoosters()).isEqualTo(2);
    }

    @Test
    public void splitBoostersRandomlyAcrossEverySet() {
        Map<String, Integer> split = CareerRun.randomSplit(invasion.getSetCodes(), 8, new Random(14));

        assertThat(split.keySet()).containsExactlyElementsOf(invasion.getSetCodes());
        assertThat(split.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(8);
    }

    @Test
    public void listEveryTierButOnlyLetTheRatingPayTheEntry() {
        CareerRun run = newRun(15);
        run.getData().getProgress().award(new CareerEventTier.Payout(0, 4));

        assertThat(run.getTiers()).extracting(CareerEventTier::getName)
                .containsExactly("FNM", "PTQ", "Pro Tour", "Worlds");
        assertThat(run.canEnter(tier("FNM"))).isTrue();
        assertThat(run.canEnter(tier("PTQ"))).isFalse();
        run.enter(tier("FNM"));
        assertThat(run.canEnter(tier("FNM"))).isFalse();
    }

    @Test
    public void keepBoostersToTheStarterColorsUntilTheFirstPtq() {
        CareerRun run = new CareerRun(CareerRun.newCareer("Test", invasion, domain, 7), invasion, tiers, pools,
                card -> card.startsWith("S"));
        run.getData().getProgress().award(new CareerEventTier.Payout(2, 6));

        assertThat(run.openBooster("INV")).allMatch(card -> card.startsWith("S"));
        run.enter(tier("PTQ"));
        assertThat(run.openBooster("INV")).anyMatch(card -> !card.startsWith("S"));
    }

    @Test
    public void refuseToTradeAwayACopyTheDeckStillUses() {
        CareerRun run = newRun(8);
        String common = run.getBinder().getCards().stream()
                .filter(card -> invasion.getRarity(card).equals("C") && !card.equals("Harrow")).findFirst().get();

        assertThatThrownBy(() -> run.trade("Harrow", common)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void tradeACopyTheDeckDoesNotUse() {
        CareerRun run = newRun(9);
        run.getData().getCollection().merge("Harrow", 1, Integer::sum);
        String common = run.getBinder().getCards().stream()
                .filter(card -> invasion.getRarity(card).equals("C") && !card.equals("Harrow")).findFirst().get();

        run.trade("Harrow", common);

        assertThat(run.getData().getCollection().get("Harrow")).isEqualTo(3);
        assertThat(run.getData().getCollection().get(common)).isPositive();
        assertThat(run.getData().getBinderCards()).doesNotContain(common);
    }

    @Test
    public void crownTheHumanWhoWinsWorlds() {
        CareerRun run = newRun(10);
        run.getData().getProgress().award(new CareerEventTier.Payout(0, 96));

        run.enter(tier("Worlds"));
        while (run.getData().getCurrentEvent() != null) {
            run.startMatch();
            run.reportMatch(true);
        }

        assertThat(run.getData().getProgress().isChampion()).isTrue();
        assertThat(run.getData().getProgress().getScore()).isEqualTo(1);
        assertThat(run.getData().getHistory().get(0).isChampion()).isTrue();
        assertThat(run.getEnterableTiers()).isEmpty();
    }

    @Test
    public void drawWorldsOpponentsFromTheHistoricalTop8() {
        CareerRun run = newRun(11);
        run.getData().getProgress().award(new CareerEventTier.Payout(0, 96));

        run.enter(tier("Worlds"));

        assertThat(run.getCurrentOpponent().getPlace()).isBetween(1, 8);
    }
}
