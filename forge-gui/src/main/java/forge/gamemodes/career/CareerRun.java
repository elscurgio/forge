package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Drives one career over its saved {@link CareerData}: entering events, reporting the human's matches, paying
 * results, opening boosters and trading. It plays no game and shows nothing, so the screens only call it and save.
 */
public final class CareerRun {
    private final CareerData data;
    private final CareerEditions editions;
    private final List<CareerEventTier> tiers;
    private final Map<String, OpponentPool> pools;
    private final Predicate<String> inStarterColors;

    /**
     * @param pools           every tier's {@link CareerEventTier#getPool() pool}, loaded
     * @param inStarterColors whether a card fits the starter deck's colors, for boosters until the first PTQ
     */
    public CareerRun(CareerData data, CareerEditions editions, List<CareerEventTier> tiers,
            Map<String, OpponentPool> pools, Predicate<String> inStarterColors) {
        this.data = data;
        this.editions = editions;
        this.tiers = tiers;
        this.pools = pools;
        this.inStarterColors = inStarterColors;
    }

    /** A new career on a bloc precon: the precon is the deck and the whole collection, with no rating. */
    public static CareerData newCareer(String name, CareerEditions editions, OpponentDeck starter, long seed) {
        CareerData data = new CareerData(name, editions.getBlocName(), starter.getName(), seed);
        data.getDeckMain().addAll(starter.getMain());
        data.getDeckSideboard().addAll(starter.getSideboard());
        for (String line : starter.getMain()) {
            data.getCollection().merge(cardName(line), cardCount(line), Integer::sum);
        }
        for (String line : starter.getSideboard()) {
            data.getCollection().merge(cardName(line), cardCount(line), Integer::sum);
        }
        // Basic lands are unlimited in the deck editor, so the collection does not track them
        data.getCollection().keySet().removeIf(card -> "L".equals(editions.getRarity(card)));
        refillBinder(data, editions);
        return data;
    }

    public CareerData getData() { return data; }

    public TradeBinder getBinder() { return TradeBinder.restore(editions, data.getBinderCards()); }

    /** Every tier, lowest first, whether the rating pays its entry or not. */
    public List<CareerEventTier> getTiers() { return tiers; }

    /** Whether the human can register now: no event under way, the career not won, the rating paying the entry. */
    public boolean canEnter(CareerEventTier tier) {
        return data.getCurrentEvent() == null && data.getProgress().canEnter(tier);
    }

    /** The tiers whose entry the rating pays, lowest first; none once the career is won or an event is under way. */
    public List<CareerEventTier> getEnterableTiers() {
        List<CareerEventTier> enterable = new ArrayList<>();
        if (data.getCurrentEvent() != null) {
            return enterable;
        }
        for (CareerEventTier tier : tiers) {
            if (canEnter(tier)) {
                enterable.add(tier);
            }
        }
        return enterable;
    }

    /** Pays the entry and seats the field drawn from the tier's pool. */
    public void enter(CareerEventTier tier) {
        if (data.getCurrentEvent() != null) {
            throw new IllegalStateException("An event is already under way");
        }
        data.getProgress().enter(tier, tiers);
        List<String> seats = new ArrayList<>();
        for (OpponentDeck deck : pools.get(tier.getPool()).drawField(tier.getPlayers() - 1, data.nextSeed())) {
            seats.add(deck.getName());
        }
        CareerEvent event = new CareerEvent(tier.getRounds(), tier.hasTop8(), seats, data.nextSeed());
        data.setCurrentEvent(new CareerData.CurrentEvent(tier.getName(), event));
    }

    public CareerEventTier getCurrentTier() {
        return data.getCurrentEvent() == null ? null : tier(data.getCurrentEvent().getTierName());
    }

    /** The deck the human faces in the current round, or null between events. */
    public OpponentDeck getCurrentOpponent() {
        CareerData.CurrentEvent current = data.getCurrentEvent();
        if (current == null) {
            return null;
        }
        CareerEvent event = current.getEvent();
        int seat = event.getHumanMatch().opponentOf(CareerEvent.HUMAN);
        return pools.get(getCurrentTier().getPool()).find(event.getDeck(seat));
    }

    /** Marks the human's match as being played; save right after, so quitting now counts as a loss. */
    public void startMatch() {
        if (data.getCurrentEvent() == null) {
            throw new IllegalStateException("No event under way");
        }
        data.getCurrentEvent().setMatchInProgress(true);
    }

    public void reportMatch(boolean humanWon) {
        CareerData.CurrentEvent current = data.getCurrentEvent();
        if (current == null) {
            throw new IllegalStateException("No event under way");
        }
        current.setMatchInProgress(false);
        current.getEvent().reportHumanMatch(humanWon);
        if (current.getEvent().isOver()) {
            finishEvent(current);
        }
    }

    /** On load: a match that was started and never reported is lost. */
    public void resolveAbandonedMatch() {
        CareerData.CurrentEvent current = data.getCurrentEvent();
        if (current != null && current.isMatchInProgress()) {
            reportMatch(false);
        }
    }

    private void finishEvent(CareerData.CurrentEvent current) {
        CareerEvent event = current.getEvent();
        int wins = event.getSwissWins(CareerEvent.HUMAN);
        boolean champion = Integer.valueOf(CareerEvent.HUMAN).equals(event.getChampion());
        data.getProgress().award(tier(current.getTierName()).getPayout(wins));
        if (champion) {
            data.getProgress().crown();
        }
        data.getHistory().add(new CareerData.EventRecord(current.getTierName(), wins,
                event.getSwissLosses(CareerEvent.HUMAN), champion));
        data.setCurrentEvent(null);
        refillBinder(data, editions);
    }

    /** Opens one unopened booster of a bloc set chosen by the player, straight into the collection. */
    public List<String> openBooster(String setCode) {
        data.getProgress().takeBooster();
        Predicate<String> allowed = data.getProgress().isBoostersLockedToStarterColors() ? inStarterColors : card -> true;
        List<String> booster = CareerBoosters.open(editions, setCode, data.getCollection(), allowed, new Random(data.nextSeed()));
        for (String card : booster) {
            data.getCollection().merge(card, 1, Integer::sum);
        }
        return booster;
    }

    /** Opens several unopened boosters at once, set by set in the order given, and returns every card together. */
    public List<String> openBoosters(Map<String, Integer> countPerSet) {
        int total = 0;
        for (int count : countPerSet.values()) {
            total += count;
        }
        if (total > data.getProgress().getUnopenedBoosters()) {
            throw new IllegalStateException("Only " + data.getProgress().getUnopenedBoosters() + " boosters to open, not " + total);
        }
        List<String> cards = new ArrayList<>();
        for (Map.Entry<String, Integer> set : countPerSet.entrySet()) {
            for (int i = 0; i < set.getValue(); i++) {
                cards.addAll(openBooster(set.getKey()));
            }
        }
        return cards;
    }

    /** A random split of {@code boosters} among the sets, every set listed even when it gets none. */
    public static Map<String, Integer> randomSplit(List<String> setCodes, int boosters, Random rng) {
        Map<String, Integer> split = new LinkedHashMap<>();
        for (String set : setCodes) {
            split.put(set, 0);
        }
        for (int i = 0; i < boosters; i++) {
            split.merge(setCodes.get(rng.nextInt(setCodes.size())), 1, Integer::sum);
        }
        return split;
    }

    /** One owned card for one binder card of the same rarity, as long as the deck does not still need that copy. */
    public void trade(String given, String received) {
        if (data.getCollection().getOrDefault(given, 0) <= countInDeck(given)) {
            throw new IllegalStateException("The deck uses every owned " + given + "; take one out first");
        }
        getBinder().trade(given, received, data.getCollection());
    }

    /** Copies of a card in the deck and its sideboard together. */
    public int countInDeck(String card) {
        int copies = 0;
        for (String line : data.getDeckMain()) {
            copies += cardName(line).equals(card) ? cardCount(line) : 0;
        }
        for (String line : data.getDeckSideboard()) {
            copies += cardName(line).equals(card) ? cardCount(line) : 0;
        }
        return copies;
    }

    private CareerEventTier tier(String name) {
        for (CareerEventTier tier : tiers) {
            if (tier.getName().equals(name)) {
                return tier;
            }
        }
        throw new IllegalArgumentException("No tier named " + name);
    }

    private static void refillBinder(CareerData data, CareerEditions editions) {
        data.getBinderCards().clear();
        data.getBinderCards().addAll(TradeBinder.fill(editions, data.getCollection(), data.nextSeed()).getCards());
    }

    public static String cardName(String deckLine) {
        String card = deckLine.substring(deckLine.indexOf(' ') + 1);
        int bar = card.indexOf('|');
        return bar < 0 ? card : card.substring(0, bar);
    }

    public static int cardCount(String deckLine) {
        return Integer.parseInt(deckLine.substring(0, deckLine.indexOf(' ')));
    }
}
