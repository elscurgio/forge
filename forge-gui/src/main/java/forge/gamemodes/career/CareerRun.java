package forge.gamemodes.career;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Drives one career over its saved {@link CareerData}: entering events, reporting the human's matches, paying
 * results in rares, rare boosters and jokers, and buying from the binder. It plays no game and shows nothing, so the
 * screens only call it and save. Every card is owned as a playset, and every rare received is one not owned yet.
 */
public final class CareerRun {
    public static final int PLAYSET = 4;
    public static final int MATCH_RARES = 3;
    public static final int BOOSTER_RARES = 15;

    private final CareerData data;
    private final CareerEditions editions;
    private final List<CareerEventTier> tiers;
    private final Map<String, OpponentPool> pools;

    /** @param pools every tier's {@link CareerEventTier#getPool() pool}, loaded */
    public CareerRun(CareerData data, CareerEditions editions, List<CareerEventTier> tiers, Map<String, OpponentPool> pools) {
        this.data = data;
        this.editions = editions;
        this.tiers = tiers;
        this.pools = pools;
    }

    /**
     * A new career on a bloc precon: the precon is the deck, and the collection is a playset of every common and
     * uncommon of the bloc and of every card in the precon.
     */
    public static CareerData newCareer(String name, CareerEditions editions, OpponentDeck starter, long seed) {
        CareerData data = new CareerData(name, editions.getBlocName(), starter.getName(), seed);
        data.getDeckMain().addAll(starter.getMain());
        data.getDeckSideboard().addAll(starter.getSideboard());
        for (String card : editions.getCardNames()) {
            String rarity = editions.getRarity(card);
            if (("C".equals(rarity) || "U".equals(rarity)) && !editions.isBanned(card)) {
                data.getCollection().put(card, PLAYSET);
            }
        }
        for (String line : starter.getMain()) {
            data.getCollection().put(cardName(line), PLAYSET);
        }
        for (String line : starter.getSideboard()) {
            data.getCollection().put(cardName(line), PLAYSET);
        }
        // Basic lands are unlimited in the deck editor, so the collection does not track them
        data.getCollection().keySet().removeIf(card -> "L".equals(editions.getRarity(card)));
        refillBinder(data, editions);
        return data;
    }

    public CareerData getData() { return data; }

    public TradeBinder getBinder() { return TradeBinder.restore(data.getBinderCards()); }

    /** Every tier, lowest first, whether the career is invited to it or not. */
    public List<CareerEventTier> getTiers() { return tiers; }

    /** Whether the human can register now: no event under way, the career not won, and an invitation to the tier. */
    public boolean canEnter(CareerEventTier tier) {
        return data.getCurrentEvent() == null && data.getProgress().canEnter(tier, tiers);
    }

    /** The tiers the career can enter now, lowest first; none once the career is won or an event is under way. */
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

    /** Registers with the tier's invitation and seats the field drawn from the tier's pool. */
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
        OpponentDeck opponent = getCurrentOpponent();
        current.getEvent().reportHumanMatch(humanWon);
        if (humanWon) {
            grantRares(raresOf(opponent), MATCH_RARES);
        }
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
        // A save from when wins offered a choice of three holds that choice: all three are given now
        for (String rare : data.getNewRares()) {
            data.getCollection().put(rare, PLAYSET);
        }
    }

    private void finishEvent(CareerData.CurrentEvent current) {
        CareerEvent event = current.getEvent();
        int wins = event.getSwissWins(CareerEvent.HUMAN);
        boolean champion = Integer.valueOf(CareerEvent.HUMAN).equals(event.getChampion());
        data.getProgress().finish(tier(current.getTierName()), tiers, wins);
        // One rare booster per joker the event pays
        for (int booster = 0; booster < wins + 1; booster++) {
            grantRares(TradeBinder.unownedRares(editions, data.getCollection()), BOOSTER_RARES);
        }
        if (champion) {
            data.getProgress().crown();
        }
        data.getHistory().add(new CareerData.EventRecord(current.getTierName(), wins,
                event.getSwissLosses(CareerEvent.HUMAN), champion));
        data.setCurrentEvent(null);
        refillBinder(data, editions);
    }

    /**
     * The rares the collection lacks in a beaten deck, its sideboard included; once that deck has none left, every
     * rare of the bloc the collection lacks.
     */
    private List<String> raresOf(OpponentDeck beaten) {
        List<String> unowned = TradeBinder.unownedRares(editions, data.getCollection());
        List<String> fromDeck = new ArrayList<>();
        for (List<String> lines : List.of(beaten.getMain(), beaten.getSideboard())) {
            for (String line : lines) {
                String card = cardName(line);
                if (unowned.contains(card) && !fromDeck.contains(card)) {
                    fromDeck.add(card);
                }
            }
        }
        return fromDeck.isEmpty() ? unowned : fromDeck;
    }

    // Gives the playsets of up to this many of the candidates, drawn from the career's seed so a reload gives the same
    private void grantRares(List<String> candidates, int count) {
        List<String> rares = new ArrayList<>(candidates);
        Collections.shuffle(rares, new Random(data.nextSeed()));
        for (String rare : rares.subList(0, Math.min(count, rares.size()))) {
            data.getCollection().put(rare, PLAYSET);
            data.getBinderCards().remove(rare);
            data.getNewRares().add(rare);
        }
    }

    /** The rares received since the last call, for the screens to show; the list is emptied. */
    public List<String> takeNewRares() {
        List<String> rares = new ArrayList<>(data.getNewRares());
        data.getNewRares().clear();
        return rares;
    }

    /** Spends a joker on the playset of a binder rare. */
    public void buy(String rare) {
        getBinder().buy(rare, data.getCollection(), data.getProgress());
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
