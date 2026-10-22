package forge.gamemodes.career;

import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One event: Swiss rounds where the human's match is reported by the caller and every other table is a seeded coin
 * flip, then for Worlds a top 8 cut on points and opponents' match-win percentage.
 */
public class CareerEventShould {
    private static List<String> decks(int count) {
        List<String> decks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            decks.add("Deck " + i);
        }
        return decks;
    }

    private static CareerEvent playOut(CareerEvent event, boolean humanAlwaysWins) {
        while (!event.isOver()) {
            event.reportHumanMatch(humanAlwaysWins);
        }
        return event;
    }

    @Test
    public void neverPairTheSamePlayersTwiceInSwiss() {
        for (long seed = 0; seed < 50; seed++) {
            CareerEvent event = playOut(new CareerEvent(6, false, decks(63), seed), seed % 2 == 0);

            Set<String> pairs = new HashSet<>();
            for (CareerEvent.Match match : event.getMatches()) {
                String key = Math.min(match.getSeatA(), match.getSeatB()) + "-" + Math.max(match.getSeatA(), match.getSeatB());
                assertThat(pairs.add(key)).as("seed %d pairs %s twice", seed, key).isTrue();
            }
        }
    }

    @Test
    public void giveEverySeatOneMatchPerRound() {
        CareerEvent event = playOut(new CareerEvent(5, false, decks(31), 3), false);

        for (int seat = 0; seat < 32; seat++) {
            assertThat(event.getSwissWins(seat) + event.getSwissLosses(seat)).isEqualTo(5);
        }
    }

    @Test
    public void replayTheSameEventFromTheSameSeed() {
        CareerEvent first = playOut(new CareerEvent(6, true, decks(63), 42), true);
        CareerEvent second = playOut(new CareerEvent(6, true, decks(63), 42), true);

        assertThat(second.getStandings()).isEqualTo(first.getStandings());
        assertThat(second.getChampion()).isEqualTo(first.getChampion());
    }

    @Test
    public void payTheHumanByTheirSwissWins() {
        CareerEvent event = new CareerEvent(3, false, decks(7), 1);
        event.reportHumanMatch(true);
        event.reportHumanMatch(false);
        event.reportHumanMatch(true);

        assertThat(event.isOver()).isTrue();
        assertThat(event.getSwissWins(CareerEvent.HUMAN)).isEqualTo(2);
    }

    @Test
    public void crownAnUndefeatedHumanAfterTheTop8() {
        CareerEvent event = playOut(new CareerEvent(6, true, decks(63), 7), true);

        assertThat(event.getTop8()).hasSize(8).contains(CareerEvent.HUMAN);
        assertThat(event.getChampion()).isEqualTo(CareerEvent.HUMAN);
        assertThat(event.getSwissWins(CareerEvent.HUMAN)).isEqualTo(6);
    }

    @Test
    public void playNineMatchesForAChampionAtWorlds() {
        CareerEvent event = new CareerEvent(6, true, decks(63), 9);
        int played = 0;
        while (!event.isOver()) {
            event.reportHumanMatch(true);
            played++;
        }

        assertThat(played).isEqualTo(9);
    }

    @Test
    public void finishTheTop8WithoutAHumanWhoMissedTheCut() {
        CareerEvent event = playOut(new CareerEvent(6, true, decks(63), 11), false);

        assertThat(event.getTop8()).doesNotContain(CareerEvent.HUMAN);
        assertThat(event.getChampion()).isNotNull().isNotEqualTo(CareerEvent.HUMAN);
    }

    @Test
    public void endTheEventWhenTheHumanLosesInTheTop8() {
        CareerEvent event = new CareerEvent(6, true, decks(63), 13);
        for (int round = 0; round < 6; round++) {
            event.reportHumanMatch(true);
        }
        assertThat(event.isOver()).isFalse();
        event.reportHumanMatch(false);

        assertThat(event.isOver()).isTrue();
        assertThat(event.getChampion()).isNotEqualTo(CareerEvent.HUMAN);
    }

    @Test
    public void cutTheTop8OnPointsThenOpponentsMatchWinPercentage() {
        for (long seed = 0; seed < 20; seed++) {
            CareerEvent event = playOut(new CareerEvent(6, true, decks(63), seed), seed % 3 == 0);
            List<Integer> standings = event.getStandings();

            for (int i = 1; i < standings.size(); i++) {
                int above = standings.get(i - 1), below = standings.get(i);
                int pointsAbove = event.getSwissWins(above), pointsBelow = event.getSwissWins(below);
                assertThat(pointsAbove).isGreaterThanOrEqualTo(pointsBelow);
                if (pointsAbove == pointsBelow) {
                    assertThat(event.getOpponentsMatchWinPercentage(above))
                            .isGreaterThanOrEqualTo(event.getOpponentsMatchWinPercentage(below));
                }
            }
            assertThat(event.getTop8()).containsExactlyInAnyOrderElementsOf(standings.subList(0, 8));
        }
    }

    @Test
    public void floorEachOpponentsMatchWinPercentageAtOneThird() {
        CareerEvent event = new CareerEvent(3, false, decks(7), 5);
        event.reportHumanMatch(true);

        int opponent = event.getMatches().stream()
                .filter(m -> m.involves(CareerEvent.HUMAN)).findFirst().get().opponentOf(CareerEvent.HUMAN);
        assertThat(event.getSwissWins(opponent)).isZero();
        assertThat(event.getOpponentsMatchWinPercentage(CareerEvent.HUMAN)).isEqualTo(1.0 / 3);
    }

    @Test
    public void avoidGivingTheHumanADeckListTheyAlreadyFaced() {
        // Two lists for 15 opponents: in round 2 the human meets the list they have not faced whenever some other 1-0
        // player brings it. Points still come first, so a 1-0 human never drops to a 0-1 table to dodge a list.
        List<String> twoLists = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            twoLists.add(i % 2 == 0 ? "Aggro" : "Control");
        }
        for (long seed = 0; seed < 30; seed++) {
            CareerEvent event = new CareerEvent(4, false, twoLists, seed);
            event.reportHumanMatch(true);
            Set<String> otherListsAtOneWin = new HashSet<>();
            for (int seat = 1; seat < 16; seat++) {
                if (event.getSwissWins(seat) == 1) {
                    otherListsAtOneWin.add(event.getDeck(seat));
                }
            }
            event.reportHumanMatch(true);

            List<String> faced = new ArrayList<>();
            for (CareerEvent.Match match : event.getMatches()) {
                if (match.involves(CareerEvent.HUMAN)) {
                    faced.add(event.getDeck(match.opponentOf(CareerEvent.HUMAN)));
                }
            }
            otherListsAtOneWin.remove(faced.get(0));
            if (!otherListsAtOneWin.isEmpty()) {
                assertThat(faced).as("seed %d", seed).doesNotHaveDuplicates();
            }
        }
    }
}
