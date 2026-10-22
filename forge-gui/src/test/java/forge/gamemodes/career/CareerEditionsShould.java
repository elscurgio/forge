package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Paths;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Every card in a career wears its printing from the bloc: older reprints in Forge's precons and in mtgtop8 exports
 * come back to the bloc's first set that printed them.
 */
public class CareerEditionsShould {
    private CareerEditions invasion;

    @BeforeClass
    public void readInvasion() {
        invasion = CareerEditions.forBloc(Paths.get("res"), "Invasion Block");
    }

    @Test
    public void listTheBlocSetsInReleaseOrder() {
        assertThat(invasion.getSetCodes()).containsExactly("INV", "PLS", "APC");
    }

    @Test
    public void bringOlderReprintsBackToTheBloc() {
        assertThat(invasion.toBlockPrinting("3 Harrow|TMP")).isEqualTo("3 Harrow|INV");
        assertThat(invasion.toBlockPrinting("2 Fertile Ground|USG")).isEqualTo("2 Fertile Ground|INV");
        assertThat(invasion.toBlockPrinting("2 Ravenous Rats|PO2")).isEqualTo("2 Ravenous Rats|INV");
        assertThat(invasion.toBlockPrinting("1 Quirion Elves|MIR")).isEqualTo("1 Quirion Elves|INV");
    }

    @Test
    public void keepACardOnTheFirstBlocSetThatPrintedIt() {
        assertThat(invasion.toBlockPrinting("1 Rith's Charm|PLS")).isEqualTo("1 Rith's Charm|PLS");
        assertThat(invasion.toBlockPrinting("4 Pernicious Deed")).isEqualTo("4 Pernicious Deed|APC");
        assertThat(invasion.toBlockPrinting("2 Fire // Ice|APC")).isEqualTo("2 Fire // Ice|APC");
    }

    @Test
    public void keepBasicLandArtOnlyWhenItIsAlreadyTheBlocPrinting() {
        assertThat(invasion.toBlockPrinting("1 Island|INV|2")).isEqualTo("1 Island|INV|2");
        assertThat(invasion.toBlockPrinting("7 Forest|M10|1")).isEqualTo("7 Forest|INV");
    }

    @Test
    public void rejectACardTheBlocNeverPrinted() {
        assertThatThrownBy(() -> invasion.toBlockPrinting("4 Lightning Bolt|M10"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Lightning Bolt");
    }

    @Test
    public void refuseSnowBasicsOutsideIceAge() {
        assertThatThrownBy(() -> invasion.toBlockPrinting("1 Snow-Covered Island|CSP"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void readTheBlocBannedList() {
        CareerEditions mirrodin = CareerEditions.forBloc(Paths.get("res"), "Mirrodin Block");

        assertThat(mirrodin.isBanned("Skullclamp")).isTrue();
        assertThat(mirrodin.isBanned("Aether Vial")).isTrue();
        assertThat(mirrodin.isBanned("Pyrite Spellbomb")).isFalse();
        assertThat(invasion.isBanned("Pernicious Deed")).isFalse();
    }

    @Test
    public void giveTheRarityOfTheBlocPrinting() {
        assertThat(invasion.getRarity("Pernicious Deed")).isEqualTo("R");
        assertThat(invasion.getRarity("Harrow")).isEqualTo("C");
        assertThat(invasion.getRarity("Island")).isEqualTo("L");
    }
}
