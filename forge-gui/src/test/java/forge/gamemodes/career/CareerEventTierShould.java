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
 * The tier table is data: these check that res/career/events.txt reads back as the ladder the design settled on.
 */
public class CareerEventTierShould {
    private static List<CareerEventTier> shippedTiers() throws IOException {
        return CareerEventTier.parse(Files.readAllLines(Paths.get("res/career/events.txt")));
    }

    @Test
    public void readTheShippedTiersInOrder() throws IOException {
        List<CareerEventTier> tiers = shippedTiers();

        assertThat(tiers).extracting(CareerEventTier::getName).containsExactly("FNM", "PTQ", "Pro Tour");
        assertThat(tiers).extracting(CareerEventTier::getPlayers).containsExactly(8, 16, 32);
        assertThat(tiers).extracting(CareerEventTier::getRounds).containsExactly(3, 4, 5);
        assertThat(tiers).extracting(CareerEventTier::getBestOf).containsExactly(1, 3, 3);
        assertThat(tiers).extracting(CareerEventTier::hasTop8).containsExactly(false, false, true);
        assertThat(tiers).extracting(CareerEventTier::getPool).containsExactly("precons", "tournament:5-", "tournament:1-8");
        assertThat(tiers).extracting(CareerEventTier::getQualifyWins).containsExactly(2, 4, -1);
    }

    @Test
    public void skipCommentsAndBlankLines() {
        List<CareerEventTier> tiers = CareerEventTier.parse(Arrays.asList("# comment", "", "FNM|8|3|1|false|precons|-"));

        assertThat(tiers).hasSize(1);
    }

    @Test
    public void rejectALastTierThatQualifiesForSomething() {
        assertThatThrownBy(() -> CareerEventTier.parse(Arrays.asList("FNM|8|3|1|false|precons|2")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("FNM");
    }

    @Test
    public void rejectALowerTierWithoutQualifyingWins() {
        assertThatThrownBy(() -> CareerEventTier.parse(Arrays.asList("FNM|8|3|1|false|precons|-", "PTQ|16|4|3|false|precons|-")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("FNM");
    }

    @Test
    public void rejectMoreQualifyingWinsThanRounds() {
        assertThatThrownBy(() -> CareerEventTier.parse(Arrays.asList("FNM|8|3|1|false|precons|4", "PTQ|16|4|3|false|precons|-")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("FNM");
    }

    @Test
    public void rejectAFieldThatSwissCannotPairWithoutByes() {
        assertThatThrownBy(() -> CareerEventTier.parse(Arrays.asList("Odd|7|3|1|false|precons|-")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Odd");
    }
}
