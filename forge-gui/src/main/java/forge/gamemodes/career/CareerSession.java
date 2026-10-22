package forge.gamemodes.career;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import forge.StaticData;
import forge.card.CardRules;
import forge.card.ColorSet;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.player.RegisteredPlayer;
import forge.gamemodes.match.HostedMatch;
import forge.gui.GuiBase;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;
import forge.player.GamePlayerUtil;

/**
 * Where a career meets the rest of Forge: one bloc's loaded data, the starter colors from the card database, Forge
 * decks built from career deck lines, and the human's matches played for real. Shared by the desktop and mobile
 * screens; the logic it wraps lives in {@link CareerRun}.
 */
public final class CareerSession {
    private static final Map<String, CareerSession> LOADED = new HashMap<>();
    // The career covers Ice Age to Amonkhet: nothing after Amonkhet
    private static final String LAST_BLOC = "Amonkhet Block";
    private static final List<String> RARITY_ORDER = Arrays.asList("M", "R", "U", "C", "S", "L", "null");

    private final CareerEditions editions;
    private final List<CareerEventTier> tiers;
    private final Map<String, OpponentPool> pools = new HashMap<>();

    private CareerSession(Path resDir, String blocName) {
        editions = CareerEditions.forBloc(resDir, blocName);
        tiers = readTiers(resDir);
        for (CareerEventTier tier : tiers) {
            pools.computeIfAbsent(tier.getPool(), source -> OpponentPool.load(resDir, editions, source));
        }
    }

    private static Path resDir() {
        return Paths.get(ForgeConstants.RES_DIR);
    }

    private static List<CareerEventTier> readTiers(Path resDir) {
        try {
            return CareerEventTier.parse(Files.readAllLines(resDir.resolve("career").resolve("events.txt")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The bloc's data, read once per Forge session. */
    public static synchronized CareerSession forBloc(String blocName) {
        return LOADED.computeIfAbsent(blocName, name -> new CareerSession(resDir(), name));
    }

    /** Every bloc, oldest first, and whether its career data is there to play it. */
    public static Map<String, Boolean> listBlocs() {
        return listBlocs(resDir());
    }

    static Map<String, Boolean> listBlocs(Path resDir) {
        List<String[]> blocs = new ArrayList<>();
        for (Path file : CareerEditions.list(resDir.resolve("formats").resolve("Block"), "*.txt")) {
            String name = null, order = "0";
            for (String line : CareerEditions.readLines(file)) {
                if (line.startsWith("Name:")) {
                    name = line.substring(5).trim();
                } else if (line.startsWith("Order:")) {
                    order = line.substring(6).trim();
                }
            }
            if (name != null) {
                blocs.add(new String[] {order, name});
            }
        }
        // Forge numbers blocks newest first
        blocs.sort((a, b) -> Integer.compare(Integer.parseInt(b[0]), Integer.parseInt(a[0])));
        int last = 0;
        for (String[] bloc : blocs) {
            if (bloc[1].equals(LAST_BLOC)) {
                last = Integer.parseInt(bloc[0]);
            }
        }
        final int lastOrder = last;
        blocs.removeIf(bloc -> Integer.parseInt(bloc[0]) < lastOrder);

        List<CareerEventTier> tiers = readTiers(resDir);
        Map<String, Boolean> playable = new LinkedHashMap<>();
        for (String[] bloc : blocs) {
            playable.put(bloc[1], hasOpponents(resDir, bloc[1], tiers));
        }
        return playable;
    }

    // Precons always exist in Forge, so a bloc is playable once its historical pools are filled in
    private static boolean hasOpponents(Path resDir, String blocName, List<CareerEventTier> tiers) {
        Path opponents = CareerEditions.dataDir(resDir, blocName).resolve("opponents");
        for (CareerEventTier tier : tiers) {
            if (!tier.getPool().equals(OpponentPool.PRECONS)
                    && CareerEditions.list(opponents.resolve(tier.getPool()), "*.dck").isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public CareerEditions getEditions() { return editions; }
    public List<CareerEventTier> getTiers() { return tiers; }

    /** The bloc precons a career can start from. */
    public List<OpponentDeck> getStarterDecks() { return pools.get(OpponentPool.PRECONS).getDecks(); }

    /** Every deck the AI pilots in this bloc, each pool once, a deck in two pools only once. */
    public List<OpponentDeck> getAiDecks() {
        Map<String, OpponentDeck> decks = new LinkedHashMap<>();
        for (CareerEventTier tier : tiers) {
            for (OpponentDeck deck : pools.get(tier.getPool()).getDecks()) {
                decks.putIfAbsent(deck.getName(), deck);
            }
        }
        return new ArrayList<>(decks.values());
    }

    public CareerData newCareer(String name, OpponentDeck starter) {
        return CareerRun.newCareer(name, editions, starter, System.nanoTime());
    }

    public CareerRun open(CareerData data) {
        CareerRun run = new CareerRun(data, editions, tiers, pools, starterColors(data));
        run.resolveAbandonedMatch();
        return run;
    }

    /** The colors of a deck's spells, its lands left out. */
    public ColorSet getColors(OpponentDeck deck) {
        int mask = 0;
        for (String line : deck.getMain()) {
            CardRules rules = rules(CareerRun.cardName(line));
            if (rules != null && !rules.getType().isLand()) {
                mask |= rules.getColor().getColor();
            }
        }
        return ColorSet.fromMask(mask);
    }

    /** The deck's showcase cards: its rarest spells, the costliest first among the same rarity. */
    public List<String> getFeaturedCards(OpponentDeck deck, int count) {
        return featuredCards(deck.getMain(), editions::getRarity, card -> {
            CardRules rules = rules(card);
            return rules == null ? 0 : rules.getManaCost().getCMC();
        }, card -> {
            CardRules rules = rules(card);
            return rules == null || rules.getType().isLand();
        }, count);
    }

    // Ranked by rarity, then mana value, then name so the same deck always shows the same cards
    static List<String> featuredCards(List<String> deckLines, Function<String, String> rarity,
            ToIntFunction<String> manaValue, Predicate<String> isLand, int count) {
        List<String> cards = new ArrayList<>();
        for (String line : deckLines) {
            String card = CareerRun.cardName(line);
            if (!isLand.test(card) && !cards.contains(card)) {
                cards.add(card);
            }
        }
        cards.sort(Comparator.<String>comparingInt(card -> RARITY_ORDER.indexOf(String.valueOf(rarity.apply(card))))
                .thenComparing(Comparator.comparingInt(manaValue).reversed())
                .thenComparing(Comparator.naturalOrder()));
        return cards.subList(0, Math.min(count, cards.size()));
    }

    /** The card on its bloc printing, as Forge's screens show it; null when the bloc never printed it. */
    public PaperCard toPaperCard(String cardName) {
        String set = editions.getPrintingSet(cardName);
        return set == null ? null : StaticData.instance().getCommonCards().getCard(cardName, set);
    }

    /** Owned or offered cards, name to copies, on their bloc printings. */
    public CardPool toCardPool(Map<String, Integer> cards) {
        CardPool pool = new CardPool();
        for (Map.Entry<String, Integer> card : cards.entrySet()) {
            PaperCard paper = toPaperCard(card.getKey());
            if (paper != null) {
                pool.add(paper, card.getValue());
            }
        }
        return pool;
    }

    // A card fits when its colors are within the starter's; colorless cards and lands always fit
    private Predicate<String> starterColors(CareerData data) {
        ColorSet starter = getColors(pools.get(OpponentPool.PRECONS).find(data.getStarterDeck()));
        return card -> {
            CardRules rules = rules(card);
            return rules != null && rules.getColor().hasNoColorsExcept(starter);
        };
    }

    private static CardRules rules(String cardName) {
        return StaticData.instance().getCommonCards().getRules(cardName, false);
    }

    public static Deck toDeck(String name, List<String> main, List<String> sideboard) {
        Deck deck = new Deck(name);
        deck.getMain().addAll(CardPool.fromCardList(main));
        if (!sideboard.isEmpty()) {
            deck.getOrCreate(DeckSection.Sideboard).addAll(CardPool.fromCardList(sideboard));
        }
        return deck;
    }

    public static File getSaveDir() {
        return CareerIO.getDefaultDir();
    }

    public static void save(CareerData data) {
        try {
            CareerIO.save(getSaveDir(), data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Plays the human's current match for real. The match is marked started and saved first, so quitting Forge
     * mid-match counts as a loss; when the human leaves the match screen the result is reported and saved, and a
     * match left unfinished is lost.
     */
    public void playMatch(CareerRun run, Runnable onReported) {
        CareerEventTier tier = run.getCurrentTier();
        OpponentDeck opponent = run.getCurrentOpponent();
        CareerData data = run.getData();
        run.startMatch();
        save(data);

        RegisteredPlayer human = new RegisteredPlayer(toDeck(data.getName(), data.getDeckMain(), data.getDeckSideboard()))
                .setPlayer(GamePlayerUtil.getGuiPlayer());
        RegisteredPlayer ai = new RegisteredPlayer(toDeck(opponent.getName(), opponent.getMain(), opponent.getSideboard()))
                .setPlayer(GamePlayerUtil.createAiPlayer());
        List<RegisteredPlayer> players = new ArrayList<>();
        players.add(human);
        players.add(ai);

        GameRules rules = new GameRules(GameType.Career);
        rules.setGamesPerMatch(tier.getBestOf());

        HostedMatch match = GuiBase.getInterface().hostMatch();
        match.setOnMatchOver(() -> {
            run.reportMatch(match.getMatch() != null && match.getMatch().isWonBy(human.getPlayer()));
            save(data);
            onReported.run();
        });
        match.startMatch(rules, null, players, human, GuiBase.getInterface().getNewGuiGame());
    }
}
