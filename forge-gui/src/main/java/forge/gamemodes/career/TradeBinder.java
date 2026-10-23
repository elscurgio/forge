package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The rares offered for jokers between two events, refilled after each one: up to 30 different rares (mythics
 * included) the collection does not hold yet. One joker buys the playset of one of them.
 */
public final class TradeBinder {
    public static final int SIZE = 30;

    private final List<String> cards;

    private TradeBinder(List<String> cards) {
        this.cards = cards;
    }

    /**
     * Fills a binder with rares the collection does not hold, leaving out banned cards.
     *
     * @param collection card name to copies owned
     */
    public static TradeBinder fill(CareerEditions editions, Map<String, Integer> collection, long seed) {
        List<String> rares = unownedRares(editions, collection);
        Collections.shuffle(rares, new Random(seed));
        return new TradeBinder(new ArrayList<>(rares.subList(0, Math.min(SIZE, rares.size()))));
    }

    /** A binder over a saved card list; purchases remove cards from that list. */
    public static TradeBinder restore(List<String> cards) {
        return new TradeBinder(cards);
    }

    /** The bloc's rares and mythics, not banned, of which the collection holds no copy, sorted by name. */
    public static List<String> unownedRares(CareerEditions editions, Map<String, Integer> collection) {
        List<String> rares = new ArrayList<>();
        for (String name : editions.getCardNames()) {
            String rarity = editions.getRarity(name);
            if (("R".equals(rarity) || "M".equals(rarity)) && !editions.isBanned(name)
                    && collection.getOrDefault(name, 0) == 0) {
                rares.add(name);
            }
        }
        // The name set has no order of its own, so sort before any seeded shuffle
        Collections.sort(rares);
        return rares;
    }

    public List<String> getCards() { return Collections.unmodifiableList(cards); }

    /** Spends one joker on the playset of a binder card; the collection and the progress are updated in place. */
    public void buy(String received, Map<String, Integer> collection, CareerProgress progress) {
        if (!cards.contains(received)) {
            throw new IllegalArgumentException(received + " is not in the binder");
        }
        progress.spendJoker();
        cards.remove(received);
        collection.put(received, CareerRun.PLAYSET);
    }
}
