package forge.gamemodes.career;

import org.testng.annotations.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The bloc list offered when starting a career, and the showcase cards of a starter deck. */
public class CareerSessionShould {
    @Test
    public void listEveryBlocOldestFirstWithOnlyInvasionPlayable() {
        Map<String, Boolean> blocs = CareerSession.listBlocs(Paths.get("res"));

        assertThat(new ArrayList<>(blocs.keySet())).hasSize(24).startsWith("Ice Age Block").endsWith("Amonkhet Block")
                .containsSubsequence("Mirage Block", "Invasion Block", "Kaladesh Block");
        assertThat(blocs.get("Invasion Block")).isTrue();
        assertThat(blocs.get("Khans of Tarkir Block")).isFalse();
    }

    @Test
    public void featureTheRarestThenCostliestSpellsAndNoLand() {
        List<String> deck = Arrays.asList("4 Bear|INV", "2 Dragon|INV", "1 Bolt|INV", "1 Angel|INV", "1 Ogre|INV",
                "10 Mountain|INV", "1 Fetch|INV");
        Map<String, String> rarity = new HashMap<>();
        rarity.put("Bear", "C");
        rarity.put("Dragon", "R");
        rarity.put("Bolt", "U");
        rarity.put("Angel", "R");
        rarity.put("Ogre", "U");
        rarity.put("Mountain", "L");
        rarity.put("Fetch", "R");
        Map<String, Integer> manaValue = new HashMap<>();
        manaValue.put("Bear", 2);
        manaValue.put("Dragon", 6);
        manaValue.put("Bolt", 1);
        manaValue.put("Angel", 6);
        manaValue.put("Ogre", 3);

        List<String> featured = CareerSession.featuredCards(deck, rarity::get, card -> manaValue.getOrDefault(card, 0),
                card -> card.equals("Mountain") || card.equals("Fetch"), 3);

        assertThat(featured).containsExactly("Angel", "Dragon", "Ogre");
    }
}
