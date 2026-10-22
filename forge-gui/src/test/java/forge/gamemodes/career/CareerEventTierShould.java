package forge.gamemodes.career;

import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The tier table is data: these check that res/career/events.txt reads back as the payouts the design settled on.
 */
public class CareerEventTierShould {
    private static List<CareerEventTier> shippedTiers() throws IOException {
        return CareerEventTier.parse(Files.readAllLines(Paths.get("res/career/events.txt")));
    }

    @Test
    public void readTheShippedTiersInOrder() throws IOException {
        List<CareerEventTier> tiers = shippedTiers();

        assertThat(tiers).extracting(CareerEventTier::getName).containsExactly("FNM", "PTQ", "Pro Tour", "Worlds");
        assertThat(tiers).extracting(CareerEventTier::getPlayers).containsExactly(8, 16, 32, 64);
        assertThat(tiers).extracting(CareerEventTier::getRounds).containsExactly(3, 4, 5, 6);
        assertThat(tiers).extracting(CareerEventTier::getBestOf).containsExactly(1, 3, 3, 3);
        assertThat(tiers).extracting(CareerEventTier::getEntry).containsExactly(0, 6, 24, 96);
        assertThat(tiers).extracting(CareerEventTier::hasTop8).containsExactly(false, false, false, true);
        assertThat(tiers).extracting(CareerEventTier::getPool).containsExactly("precons", "precons", "pt", "worlds");
    }

    @Test
    public void payBoostersAndRatingByWins() throws IOException {
        CareerEventTier worlds = shippedTiers().get(3);

        int[] boosters = new int[7];
        int[] rating = new int[7];
        for (int wins = 0; wins <= 6; wins++) {
            boosters[wins] = worlds.getPayout(wins).getBoosters();
            rating[wins] = worlds.getPayout(wins).getRating();
        }
        assertThat(boosters).containsExactly(4, 6, 8, 12, 16, 24, 32);
        assertThat(rating).containsExactly(4, 8, 16, 32, 64, 128, 256);
    }

    @Test
    public void payProTourBoostersByWins() throws IOException {
        CareerEventTier proTour = shippedTiers().get(2);

        assertThat(proTour.getPayout(0).getBoosters()).isEqualTo(4);
        assertThat(proTour.getPayout(4).getBoosters()).isEqualTo(26);
        assertThat(proTour.getPayout(5).getRating()).isEqualTo(64);
    }

    @Test
    public void skipCommentsAndBlankLines() {
        List<CareerEventTier> tiers = CareerEventTier.parse(Arrays.asList(
                "# comment", "", "FNM|8|3|1|0|false|precons|1/0,2/1,4/2,8/4"));

        assertThat(tiers).hasSize(1);
    }

    @Test
    public void rejectAPayoutTableThatDoesNotCoverEveryWinCount() {
        assertThatThrownBy(() -> CareerEventTier.parse(Arrays.asList("FNM|8|3|1|0|false|precons|1/0,2/1,4/2")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("FNM");
    }

    @Test
    public void rejectAFieldThatSwissCannotPairWithoutByes() {
        assertThatThrownBy(() -> CareerEventTier.parse(Arrays.asList("Odd|7|3|1|0|false|precons|1/0,2/1,4/2,8/4")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Odd");
    }
}
