package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Career boosters: 15 cards from the chosen set of the bloc, 11 commons, 3 uncommons and a rare, never a basic land,
 * a banned card or a card the collection already holds four of.
 */
public class CareerBoostersShould {
    private CareerEditions invasion;

    @BeforeClass
    public void readInvasion() {
        invasion = CareerEditions.forBloc(Paths.get("res"), "Invasion Block");
    }

    private List<String> open(String set, Map<String, Integer> collection, long seed) {
        return CareerBoosters.open(invasion, set, collection, card -> true, new Random(seed));
    }

    @Test
    public void holdElevenCommonsThreeUncommonsAndARare() {
        List<String> booster = open("PLS", new HashMap<>(), 1);
        Map<String, String> planeshift = invasion.getSetCards("PLS");

        assertThat(booster).hasSize(15);
        assertThat(booster).filteredOn(card -> planeshift.get(card).equals("C")).hasSize(11);
        assertThat(booster).filteredOn(card -> planeshift.get(card).equals("U")).hasSize(3);
        assertThat(booster).filteredOn(card -> planeshift.get(card).equals("R")).hasSize(1);
    }

    @Test
    public void neverHoldABasicLand() {
        for (long seed = 0; seed < 50; seed++) {
            assertThat(open("INV", new HashMap<>(), seed)).noneMatch(card -> "L".equals(invasion.getSetCards("INV").get(card)));
        }
    }

    @Test
    public void neverGiveAFifthCopy() {
        Map<String, Integer> collection = new HashMap<>();
        for (Map.Entry<String, String> card : invasion.getSetCards("APC").entrySet()) {
            if (card.getValue().equals("R") && !card.getKey().equals("Pernicious Deed")) {
                collection.put(card.getKey(), 4);
            }
        }
        collection.put("Pernicious Deed", 3);

        List<String> booster = open("APC", collection, 3);

        assertThat(booster).filteredOn(card -> invasion.getSetCards("APC").get(card).equals("R")).containsExactly("Pernicious Deed");
    }

    @Test
    public void countCopiesAlreadyInTheSameBooster() {
        // With three copies owned of every common but one, the pack can only add one more of that card
        Map<String, Integer> collection = new HashMap<>();
        for (Map.Entry<String, String> card : invasion.getSetCards("INV").entrySet()) {
            if (card.getValue().equals("C")) {
                collection.put(card.getKey(), 4);
            }
        }
        collection.put("Harrow", 3);

        List<String> booster = open("INV", collection, 4);

        assertThat(booster).filteredOn(card -> invasion.getSetCards("INV").get(card).equals("C")).containsExactly("Harrow");
    }

    @Test
    public void keepToTheCardsTheFilterAllows() {
        List<String> booster = CareerBoosters.open(invasion, "INV", new HashMap<>(), card -> card.startsWith("S"), new Random(5));

        assertThat(booster).isNotEmpty().allMatch(card -> card.startsWith("S"));
    }

    @Test
    public void openTheSameBoosterFromTheSameSeed() {
        assertThat(open("INV", new HashMap<>(), 9)).isEqualTo(open("INV", new HashMap<>(), 9));
    }

    @Test
    public void refuseASetOutsideTheBloc() {
        assertThatThrownBy(() -> open("TMP", new HashMap<>(), 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
