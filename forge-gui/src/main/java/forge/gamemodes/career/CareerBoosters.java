package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Opens career boosters: 15 cards from one set of the bloc, 11 commons, 3 uncommons and a rare (a mythic one pack in
 * eight when the set has them). Basic lands, banned cards and cards that would be a fifth copy never come out, so a
 * slot with nothing left to give stays empty rather than break those rules.
 */
public final class CareerBoosters {
    private static final int COMMONS = 11;
    private static final int UNCOMMONS = 3;
    private static final int MAX_COPIES = 4;
    private static final int MYTHIC_ONE_IN = 8;

    private CareerBoosters() {
    }

    /**
     * @param collection card name to copies owned, before this booster
     * @param allowed    which cards may come out, such as the starter deck's colors until the first PTQ
     * @return the booster's card names
     */
    public static List<String> open(CareerEditions editions, String setCode, Map<String, Integer> collection,
            Predicate<String> allowed, Random rng) {
        Map<String, String> setCards = editions.getSetCards(setCode);
        Map<String, Integer> owned = new HashMap<>(collection);
        boolean hasMythics = setCards.containsValue("M");

        List<String> booster = new ArrayList<>();
        draw(booster, setCards, "C", COMMONS, owned, editions, allowed, rng);
        draw(booster, setCards, "U", UNCOMMONS, owned, editions, allowed, rng);
        String rare = hasMythics && rng.nextInt(MYTHIC_ONE_IN) == 0 ? "M" : "R";
        if (draw(booster, setCards, rare, 1, owned, editions, allowed, rng) == 0 && rare.equals("M")) {
            draw(booster, setCards, "R", 1, owned, editions, allowed, rng);
        }
        return booster;
    }

    private static int draw(List<String> booster, Map<String, String> setCards, String rarity, int count,
            Map<String, Integer> owned, CareerEditions editions, Predicate<String> allowed, Random rng) {
        int drawn = 0;
        for (int i = 0; i < count; i++) {
            List<String> eligible = new ArrayList<>();
            for (Map.Entry<String, String> card : setCards.entrySet()) {
                String name = card.getKey();
                // A pack never holds the same card twice
                if (card.getValue().equals(rarity) && !editions.isBanned(name) && !booster.contains(name)
                        && owned.getOrDefault(name, 0) < MAX_COPIES && allowed.test(name)) {
                    eligible.add(name);
                }
            }
            if (eligible.isEmpty()) {
                break;
            }
            String pick = eligible.get(rng.nextInt(eligible.size()));
            booster.add(pick);
            owned.merge(pick, 1, Integer::sum);
            drawn++;
        }
        return drawn;
    }
}
