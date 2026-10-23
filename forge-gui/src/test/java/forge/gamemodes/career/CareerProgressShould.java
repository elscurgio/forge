package forge.gamemodes.career;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The career's ladder: the lowest tier is open, a good enough result invites to the next tier for good, every event
 * pays one rare joker more than its Swiss wins, and the score is the number of events entered before the title.
 */
public class CareerProgressShould {
    private List<CareerEventTier> tiers;
    private CareerEventTier fnm, ptq, proTour;

    @BeforeMethod
    public void readTiers() {
        tiers = CareerEventTier.parse(Arrays.asList(
                "FNM|8|3|1|false|precons|2",
                "PTQ|16|4|3|false|precons|4",
                "Pro Tour|32|5|3|true|precons|-"));
        fnm = tiers.get(0);
        ptq = tiers.get(1);
        proTour = tiers.get(2);
    }

    @Test
    public void startWithOnlyTheLowestTierOpen() {
        CareerProgress progress = new CareerProgress();

        assertThat(progress.canEnter(fnm, tiers)).isTrue();
        assertThat(progress.canEnter(ptq, tiers)).isFalse();
        assertThat(progress.canEnter(proTour, tiers)).isFalse();
        assertThat(progress.getJokers()).isZero();
    }

    @Test
    public void inviteToThePtqFromTwoFnmWins() {
        CareerProgress oneWin = new CareerProgress();
        oneWin.finish(fnm, tiers, 1);
        CareerProgress twoWins = new CareerProgress();
        twoWins.finish(fnm, tiers, 2);

        assertThat(oneWin.canEnter(ptq, tiers)).isFalse();
        assertThat(twoWins.canEnter(ptq, tiers)).isTrue();
        assertThat(twoWins.canEnter(proTour, tiers)).isFalse();
    }

    @Test
    public void inviteToTheProTourOnlyFromAPerfectPtq() {
        CareerProgress progress = new CareerProgress();
        progress.finish(fnm, tiers, 3);

        progress.finish(ptq, tiers, 3);
        assertThat(progress.canEnter(proTour, tiers)).isFalse();

        progress.finish(ptq, tiers, 4);
        assertThat(progress.canEnter(proTour, tiers)).isTrue();
    }

    @Test
    public void keepAnInvitationAfterABadResult() {
        CareerProgress progress = new CareerProgress();
        progress.finish(fnm, tiers, 2);

        progress.finish(fnm, tiers, 0);
        progress.finish(ptq, tiers, 0);

        assertThat(progress.canEnter(ptq, tiers)).isTrue();
    }

    @Test
    public void payOneJokerMoreThanTheSwissWins() {
        CareerProgress progress = new CareerProgress();

        progress.finish(fnm, tiers, 0);
        assertThat(progress.getJokers()).isEqualTo(1);
        progress.finish(fnm, tiers, 3);
        assertThat(progress.getJokers()).isEqualTo(5);
    }

    @Test
    public void spendJokersOneAtATime() {
        CareerProgress progress = new CareerProgress();
        progress.finish(fnm, tiers, 0);

        progress.spendJoker();

        assertThat(progress.getJokers()).isZero();
        assertThatThrownBy(progress::spendJoker).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void refuseATierWithoutInvitation() {
        CareerProgress progress = new CareerProgress();

        assertThatThrownBy(() -> progress.enter(ptq, tiers)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void countEventsEnteredAsTheScore() {
        CareerProgress progress = new CareerProgress();
        progress.enter(fnm, tiers);
        progress.enter(fnm, tiers);

        assertThat(progress.getScore()).isEqualTo(2);
    }

    @Test
    public void closeEveryTierOnceCrowned() {
        CareerProgress progress = new CareerProgress();
        progress.crown();

        assertThat(progress.canEnter(fnm, tiers)).isFalse();
    }
}
