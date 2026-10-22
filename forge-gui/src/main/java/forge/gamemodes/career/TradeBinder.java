package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The cards offered for trade between two events, refilled after each one. A third of the binder is rares (mythics
 * share their slot), so it is where the fourth copy of a key rare comes from. A trade is one card for one card of the
 * same rarity.
 */
public final class TradeBinder {
    private static final int PER_RARITY = 10;
    private static final int MAX_COPIES = 4;

    private final CareerEditions editions;
    private final List<String> cards;

    private TradeBinder(CareerEditions editions, List<String> cards) {
        this.editions = editions;
        this.cards = cards;
    }

    /**
     * Fills a binder from the bloc, leaving out basic lands, banned cards and cards the collection already holds four
     * of.
     *
     * @param collection card name to copies owned
     */
    public static TradeBinder fill(CareerEditions editions, Map<String, Integer> collection, long seed) {
        List<String> names = new ArrayList<>(editions.getCardNames());
        // The name set has no order of its own, so sort before shuffling to keep the seed meaningful
        Collections.sort(names);
        Collections.shuffle(names, new Random(seed));

        List<String> rares = new ArrayList<>(), uncommons = new ArrayList<>(), commons = new ArrayList<>();
        for (String name : names) {
            if (editions.isBanned(name) || collection.getOrDefault(name, 0) >= MAX_COPIES) {
                continue;
            }
            String rarity = editions.getRarity(name);
            List<String> slot = "R".equals(rarity) || "M".equals(rarity) ? rares
                    : "U".equals(rarity) ? uncommons : "C".equals(rarity) ? commons : null;
            if (slot != null && slot.size() < PER_RARITY) {
                slot.add(name);
            }
        }
        List<String> cards = new ArrayList<>();
        cards.addAll(rares);
        cards.addAll(uncommons);
        cards.addAll(commons);
        return new TradeBinder(editions, cards);
    }

    /** A binder over a saved card list; trades remove cards from that list. */
    public static TradeBinder restore(CareerEditions editions, List<String> cards) {
        return new TradeBinder(editions, cards);
    }

    public List<String> getCards() { return Collections.unmodifiableList(cards); }

    /** Gives one owned card for one binder card of the same rarity; the collection is updated in place. */
    public void trade(String given, String received, Map<String, Integer> collection) {
        if (!cards.contains(received)) {
            throw new IllegalArgumentException(received + " is not in the binder");
        }
        if (collection.getOrDefault(given, 0) < 1) {
            throw new IllegalArgumentException(given + " is not in the collection");
        }
        String givenRarity = editions.getRarity(given);
        if (givenRarity == null || !givenRarity.equals(editions.getRarity(received))) {
            throw new IllegalArgumentException(given + " and " + received + " are not the same rarity");
        }
        if (collection.getOrDefault(received, 0) >= MAX_COPIES) {
            throw new IllegalArgumentException(received + " is already owned " + MAX_COPIES + " times");
        }
        cards.remove(received);
        collection.merge(given, -1, Integer::sum);
        collection.remove(given, 0);
        collection.merge(received, 1, Integer::sum);
    }
}
