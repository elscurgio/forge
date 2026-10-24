package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A career from start to title on the shipped Invasion data: entering events, reporting the human's matches, taking
 * rares and spending jokers, with no game engine and no screen involved.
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
        return new CareerRun(CareerRun.newCareer("Test", invasion, domain, seed), invasion, tiers, pools);
    }

    private CareerEventTier tier(String name) {
        return tiers.stream().filter(t -> t.getName().equals(name)).findFirst().get();
    }

    // Plays the human's matches with these results
    private static void play(CareerRun run, boolean... results) {
        for (boolean won : results) {
            run.startMatch();
            run.reportMatch(won);
        }
    }

    private void inviteToTheProTour(CareerRun run) {
        run.getData().getProgress().finish(tier("FNM"), tiers, 3);
        run.getData().getProgress().finish(tier("PTQ"), tiers, 4);
    }

    @Test
    public void startWithEveryCommonAndUncommonAsPlaysets() {
        CareerRun run = newRun(1);
        Map<String, Integer> collection = run.getData().getCollection();

        for (String card : invasion.getCardNames()) {
            String rarity = invasion.getRarity(card);
            if (("C".equals(rarity) || "U".equals(rarity)) && !invasion.isBanned(card)) {
                assertThat(collection.get(card)).as(card).isEqualTo(4);
            }
        }
        assertThat(collection.get("Harrow")).isEqualTo(4);
        assertThat(collection.values()).allMatch(copies -> copies == 4);
        assertThat(run.getData().getDeckMain()).isEqualTo(domain.getMain());
        assertThat(run.getData().getProgress().getJokers()).isZero();
        assertThat(run.getEnterableTiers()).extracting(CareerEventTier::getName).containsExactly("FNM");
    }

    @Test
    public void ownTheStarterRaresAsPlaysets() {
        CareerRun run = newRun(2);

        for (String line : domain.getMain()) {
            String card = CareerRun.cardName(line);
            if (!"L".equals(invasion.getRarity(card))) {
                assertThat(run.getData().getCollection().get(card)).as(card).isEqualTo(4);
            }
        }
    }

    // The beaten deck's rares, main and sideboard, that the collection lacks
    private List<String> unownedRaresOf(CareerRun run, OpponentDeck deck) {
        List<String> rares = new ArrayList<>();
        for (List<String> lines : List.of(deck.getMain(), deck.getSideboard())) {
            for (String line : lines) {
                String card = CareerRun.cardName(line);
                if (("R".equals(invasion.getRarity(card)) || "M".equals(invasion.getRarity(card)))
                        && !run.getData().getCollection().containsKey(card) && !rares.contains(card)) {
                    rares.add(card);
                }
            }
        }
        return rares;
    }

    @Test
    public void giveThreeRaresOfTheDeckJustBeaten() {
        CareerRun run = newRun(3);
        run.getData().getProgress().finish(tier("FNM"), tiers, 2);
        run.enter(tier("PTQ"));
        List<String> deckRares = unownedRaresOf(run, run.getCurrentOpponent());

        play(run, true);

        List<String> received = run.takeNewRares();
        assertThat(received).hasSize(Math.min(3, deckRares.size())).doesNotHaveDuplicates();
        assertThat(deckRares).containsAll(received);
        for (String rare : received) {
            assertThat(run.getData().getCollection().get(rare)).isEqualTo(4);
        }
        assertThat(run.takeNewRares()).isEmpty();
    }

    @Test
    public void giveRaresOfTheWholeBlocOnceTheBeatenDeckHasNoneLeft() {
        CareerRun run = newRun(16);
        run.getData().getProgress().finish(tier("FNM"), tiers, 2);
        run.enter(tier("PTQ"));
        OpponentDeck beaten = run.getCurrentOpponent();
        for (String rare : unownedRaresOf(run, beaten)) {
            run.getData().getCollection().put(rare, 4);
        }
        List<String> unowned = TradeBinder.unownedRares(invasion, run.getData().getCollection());

        play(run, true);

        List<String> received = run.takeNewRares();
        assertThat(received).hasSize(3).doesNotHaveDuplicates();
        assertThat(unowned).containsAll(received);
    }

    @Test
    public void giveNothingAfterALoss() {
        CareerRun run = newRun(4);
        run.enter(tier("FNM"));

        play(run, false);

        assertThat(run.takeNewRares()).isEmpty();
    }

    @Test
    public void openARareBoosterPerJokerAtTheEnd() {
        CareerRun run = newRun(5);
        List<String> unowned = TradeBinder.unownedRares(invasion, run.getData().getCollection());
        run.enter(tier("FNM"));

        play(run, true, true, false);

        // Up to 3 rares for each of the 2 wins (a precon may have fewer left), then 3 boosters of 15: every one a rare
        // not owned before
        List<String> received = run.takeNewRares();
        assertThat(received).hasSizeBetween(3 * 15 + 2, 3 * 15 + 2 * 3).doesNotHaveDuplicates();
        assertThat(unowned).containsAll(received);
        assertThat(run.getBinder().getCards()).doesNotContainAnyElementsOf(received);
    }

    @Test
    public void stopGivingRaresOnceTheBlocIsOwned() {
        CareerRun run = newRun(6);
        for (String rare : TradeBinder.unownedRares(invasion, run.getData().getCollection())) {
            run.getData().getCollection().put(rare, 4);
        }
        run.enter(tier("FNM"));

        play(run, true, true, true);

        assertThat(run.takeNewRares()).isEmpty();
        assertThat(run.getData().getProgress().getJokers()).isEqualTo(4);
    }

    @Test
    public void payJokersInviteAndRefillTheBinderAtTheEnd() {
        CareerRun run = newRun(7);
        List<String> binderBefore = new ArrayList<>(run.getBinder().getCards());

        run.enter(tier("FNM"));
        play(run, true, true, false);

        assertThat(run.getData().getCurrentEvent()).isNull();
        assertThat(run.getData().getProgress().getJokers()).isEqualTo(3);
        assertThat(run.canEnter(tier("PTQ"))).isTrue();
        assertThat(run.canEnter(tier("Pro Tour"))).isFalse();
        assertThat(run.getData().getHistory()).hasSize(1);
        assertThat(run.getBinder().getCards()).isNotEqualTo(binderBefore);
    }

    @Test
    public void fillTheBinderWithThirtyUnownedRares() {
        CareerRun run = newRun(8);

        assertThat(run.getBinder().getCards()).hasSize(30).doesNotHaveDuplicates();
        for (String rare : run.getBinder().getCards()) {
            assertThat(invasion.getRarity(rare)).isIn("R", "M");
            assertThat(run.getData().getCollection()).doesNotContainKey(rare);
        }
    }

    @Test
    public void buyABinderRareForAJoker() {
        CareerRun run = newRun(9);
        run.getData().getProgress().finish(tier("FNM"), tiers, 0);
        String rare = run.getBinder().getCards().get(0);

        run.buy(rare);

        assertThat(run.getData().getCollection().get(rare)).isEqualTo(4);
        assertThat(run.getData().getProgress().getJokers()).isZero();
        assertThat(run.getBinder().getCards()).doesNotContain(rare);
        String next = run.getBinder().getCards().get(0);
        assertThatThrownBy(() -> run.buy(next)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void refuseASecondEventWhileOneIsUnderWay() {
        CareerRun run = newRun(10);
        run.enter(tier("FNM"));

        assertThatThrownBy(() -> run.enter(tier("FNM"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void countAMatchLeftUnfinishedAsALoss() {
        CareerRun run = newRun(11);
        run.enter(tier("FNM"));
        run.startMatch();

        run.resolveAbandonedMatch();

        assertThat(run.getData().getCurrentEvent().getEvent().getSwissLosses(CareerEvent.HUMAN)).isEqualTo(1);
        assertThat(run.getData().getCurrentEvent().isMatchInProgress()).isFalse();
    }

    @Test
    public void leaveAnEventWithNoMatchStartedAlone() {
        CareerRun run = newRun(12);
        run.enter(tier("FNM"));

        run.resolveAbandonedMatch();

        assertThat(run.getData().getCurrentEvent().getEvent().getMatches()).isEmpty();
    }

    @Test
    public void crownTheHumanWhoWinsTheProTour() {
        CareerRun run = newRun(13);
        inviteToTheProTour(run);

        run.enter(tier("Pro Tour"));
        while (run.getData().getCurrentEvent() != null) {
            play(run, true);
        }

        assertThat(run.getData().getProgress().isChampion()).isTrue();
        assertThat(run.getData().getProgress().getScore()).isEqualTo(1);
        assertThat(run.getData().getHistory().get(0).isChampion()).isTrue();
        assertThat(run.getEnterableTiers()).isEmpty();
    }

    @Test
    public void drawPtqOpponentsFromOutsideTheHistoricalTop4() {
        CareerRun run = newRun(14);
        run.getData().getProgress().finish(tier("FNM"), tiers, 2);

        run.enter(tier("PTQ"));

        CareerEvent event = run.getData().getCurrentEvent().getEvent();
        OpponentPool pool = pools.get(tier("PTQ").getPool());
        for (int seat = 1; seat < event.getSeats(); seat++) {
            assertThat(pool.find(event.getDeck(seat)).getPlace()).isGreaterThanOrEqualTo(5);
        }
    }

    @Test
    public void drawProTourOpponentsFromTheHistoricalTop8() {
        CareerRun run = newRun(15);
        inviteToTheProTour(run);

        run.enter(tier("Pro Tour"));

        assertThat(run.getCurrentOpponent().getPlace()).isBetween(1, 8);
    }
}
