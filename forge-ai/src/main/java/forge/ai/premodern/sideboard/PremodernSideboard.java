package forge.ai.premodern.sideboard;

import forge.ai.premodern.Registration;
import forge.ai.premodern.SeatContext;
import forge.ai.premodern.SideboardPlan;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckFormat;
import forge.deck.DeckSection;
import forge.game.player.RegisteredPlayer;
import forge.item.PaperCard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Private intergame deck adapter for one registered seat. */
public final class PremodernSideboard {
    private static final int MAIN_SIZE = 60;
    private static final int SIDEBOARD_SIZE = 15;

    private final SeatContext.Seat seat;
    private final Registration own;
    private final RegisteredPlayer owner;
    private final SideboardPlan.Policy policy;
    private final Consumer<Deck> validatePremodern;
    private final List<PaperCard> initialMain;
    private final List<PaperCard> initialSideboard;
    private final CardPool registeredCards;

    public PremodernSideboard(SeatContext.Seat seat, Registration own, RegisteredPlayer owner,
                              Consumer<Deck> validatePremodern) {
        this(seat, own, owner, validatePremodern, new PublishedSideboardPolicy());
    }

    /** Capture the owner's submitted 75 before G1. The validator throws for an illegal copy. */
    public PremodernSideboard(SeatContext.Seat seat, Registration own, RegisteredPlayer owner,
                              Consumer<Deck> validatePremodern, SideboardPlan.Policy policy) {
        this.seat = Objects.requireNonNull(seat);
        this.own = Objects.requireNonNull(own);
        this.owner = Objects.requireNonNull(owner);
        this.validatePremodern = Objects.requireNonNull(validatePremodern);
        this.policy = Objects.requireNonNull(policy);

        Deck submitted = owner.getDeck();
        CardPool main = submitted.getMain();
        CardPool sideboard = submitted.get(DeckSection.Sideboard);
        requireSizes(main, sideboard);
        initialMain = List.copyOf(main.toFlatList());
        initialSideboard = List.copyOf(sideboard.toFlatList());
        if (!countNames(initialMain).equals(own.main()) || !countNames(initialSideboard).equals(own.sideboard())) {
            throw new IllegalArgumentException("The owner's deck does not match its Premodern registration");
        }

        Deck initial = deckOf(initialMain, initialSideboard);
        registeredCards = initial.getAllCardsInASinglePool();
        validate(initial);
    }

    /** Return a detached main deck for Match to apply, or null when both sections already match. */
    public List<PaperCard> sideboard(SeatContext context, Deck currentDeck) {
        if (context.seat() != seat || !context.own().equals(own) || currentDeck != owner.getDeck()) {
            throw new IllegalArgumentException("Sideboard request belongs to a different Premodern seat");
        }

        CardPool currentMain = currentDeck.getMain();
        CardPool currentSideboard = currentDeck.get(DeckSection.Sideboard);
        requireSizes(currentMain, currentSideboard);
        CardPool currentCards = new CardPool(currentMain);
        currentCards.addAll(currentSideboard);
        requireRegisteredCards(currentCards);

        List<PaperCard> main = new ArrayList<>(initialMain);
        List<PaperCard> sideboard = new ArrayList<>(initialSideboard);
        if (context.gameNumber() > 1) {
            policy.plan(context).ifPresent(plan -> {
                List<PaperCard> in = extract(sideboard, plan.in(), DeckSection.Sideboard);
                List<PaperCard> out = extract(main, plan.out(), DeckSection.Main);
                main.addAll(in);
                sideboard.addAll(out);
            });
        }

        Deck target = deckOf(main, sideboard);
        CardPool targetSideboard = target.get(DeckSection.Sideboard);
        requireSizes(target.getMain(), targetSideboard);
        requireRegisteredCards(target.getAllCardsInASinglePool());
        validate(target);
        return currentMain.equals(target.getMain()) && currentSideboard.equals(targetSideboard) ? null : main;
    }

    private void requireRegisteredCards(CardPool cards) {
        if (!registeredCards.equals(cards)) {
            throw new IllegalArgumentException("Sideboarding must preserve every registered Premodern printing");
        }
    }

    private void validate(Deck deck) {
        for (Map.Entry<PaperCard, Integer> entry : registeredCards) {
            PaperCard card = entry.getKey();
            if (card.getRules().isUnsupported()) {
                throw new IllegalArgumentException("Unsupported Premodern printing for " + card.getCardName());
            }
        }
        String problem = DeckFormat.Constructed.getDeckConformanceProblem(deck);
        if (problem != null) {
            throw new IllegalArgumentException("Invalid Constructed deck: " + problem);
        }
        validatePremodern.accept(new Deck(deck));
    }

    private static void requireSizes(CardPool main, CardPool sideboard) {
        if (main.countAll() != MAIN_SIZE || sideboard == null || sideboard.countAll() != SIDEBOARD_SIZE) {
            throw new IllegalArgumentException("Premodern sideboarding requires exactly 60 main and 15 reserve cards");
        }
    }

    private static Deck deckOf(List<PaperCard> main, List<PaperCard> sideboard) {
        Deck deck = new Deck();
        deck.getMain().add(main);
        deck.getOrCreate(DeckSection.Sideboard).add(sideboard);
        return deck;
    }

    private static Map<String, Integer> countNames(List<PaperCard> cards) {
        Map<String, Integer> counts = new HashMap<>();
        for (PaperCard card : cards) {
            counts.merge(card.getCardName(), 1, Integer::sum);
        }
        return counts;
    }

    private static List<PaperCard> extract(List<PaperCard> cards, Map<String, Integer> requested, DeckSection source) {
        List<PaperCard> selected = new ArrayList<>();
        for (Map.Entry<String, Integer> exchange : requested.entrySet()) {
            String name = exchange.getKey();
            int needed = exchange.getValue();
            for (var iter = cards.iterator(); iter.hasNext() && needed > 0; ) {
                PaperCard card = iter.next();
                if (card.getCardName().equals(name)) {
                    selected.add(card);
                    iter.remove();
                    needed--;
                }
            }
            if (needed != 0) {
                throw new IllegalArgumentException("Premodern plan needs " + exchange.getValue() + " × " + name
                        + " from " + source.name() + ", found " + (exchange.getValue() - needed));
            }
        }
        return selected;
    }
}
