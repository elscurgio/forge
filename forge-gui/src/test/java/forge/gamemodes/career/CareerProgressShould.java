package forge.gamemodes.career;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The career's economy: rating pays entries, results pay rating and boosters, and the score is the number of events
 * entered before the title.
 */
public class CareerProgressShould {
    private List<CareerEventTier> tiers;
    private CareerEventTier fnm, ptq, worlds;

    @BeforeMethod
    public void readTiers() {
        tiers = CareerEventTier.parse(Arrays.asList(
                "FNM|8|3|1|0|false|precons|1/0,2/1,4/2,8/4",
                "PTQ|16|4|3|6|false|precons|2/1,4/2,6/4,10/8,16/16",
                "Worlds|64|6|3|96|true|precons|4/4,6/8,8/16,12/32,16/64,24/128,32/256"));
        fnm = tiers.get(0);
        ptq = tiers.get(1);
        worlds = tiers.get(2);
    }

    @Test
    public void startWithNoRatingSoOnlyTheFreeTierIsOpen() {
        CareerProgress progress = new CareerProgress();

        assertThat(progress.getRating()).isZero();
        assertThat(progress.canEnter(fnm)).isTrue();
        assertThat(progress.canEnter(ptq)).isFalse();
    }

    @Test
    public void chargeTheEntryAndCountTheEvent() {
        CareerProgress progress = new CareerProgress();
        progress.award(fnm.getPayout(3));
        progress.award(fnm.getPayout(2));

        progress.enter(ptq, tiers);

        assertThat(progress.getRating()).isZero();
        assertThat(progress.getEventsPlayed()).isEqualTo(1);
    }

    @Test
    public void refuseAnEntryTheRatingCannotPay() {
        CareerProgress progress = new CareerProgress();

        assertThatThrownBy(() -> progress.enter(ptq, tiers)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void addBoostersAndRatingFromAPayout() {
        CareerProgress progress = new CareerProgress();

        progress.award(fnm.getPayout(3));

        assertThat(progress.getRating()).isEqualTo(4);
        assertThat(progress.getUnopenedBoosters()).isEqualTo(8);
    }

    @Test
    public void keepBoostersToStarterColorsUntilAnEventAboveTheLowestTier() {
        CareerProgress progress = new CareerProgress();
        progress.enter(fnm, tiers);
        assertThat(progress.isBoostersLockedToStarterColors()).isTrue();

        progress.award(fnm.getPayout(3));
        progress.award(fnm.getPayout(2));
        progress.enter(ptq, tiers);
        assertThat(progress.isBoostersLockedToStarterColors()).isFalse();

        progress.enter(fnm, tiers);
        assertThat(progress.isBoostersLockedToStarterColors()).isFalse();
    }

    @Test
    public void scoreTheEventsPlayedWhenCrowned() {
        CareerProgress progress = new CareerProgress();
        progress.enter(fnm, tiers);
        progress.enter(fnm, tiers);

        progress.crown();

        assertThat(progress.isChampion()).isTrue();
        assertThat(progress.getScore()).isEqualTo(2);
        assertThat(progress.canEnter(fnm)).isFalse();
    }

    @Test
    public void openBoostersOneAtATime() {
        CareerProgress progress = new CareerProgress();
        progress.award(worlds.getPayout(0));

        progress.takeBooster();

        assertThat(progress.getUnopenedBoosters()).isEqualTo(3);
    }
}
