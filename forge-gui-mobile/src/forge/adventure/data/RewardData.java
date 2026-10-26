package forge.adventure.data;

import com.badlogic.gdx.utils.Array;
import forge.ImageKeys;
import forge.StaticData;
import forge.adventure.player.AdventurePlayer;
import forge.adventure.util.*;
import forge.adventure.world.WorldSave;
import forge.card.CardDb;
import forge.card.CardEdition;
import forge.card.MagicColor;
import forge.deck.Deck;
import forge.deck.DeckFormat;
import forge.item.PaperCard;
import forge.item.PaperCardPredicates;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.model.FModel;
import forge.util.IterableUtil;
import forge.util.StreamUtil;

import java.io.Serial;
import java.io.Serializable;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Data class that will be used to read Json configuration files
 * BiomeData
 * contains the information for a "reward"
 * that can be a random card, gold or items.
 * Also used for deck generation and shops
 */
public class RewardData implements Serializable {
    @Serial
    private static final long serialVersionUID = 3158932532013393718L;
    public String type; // TODO convert to enum
    public float probability;
    public int count;
    public int addMaxCount;
    public String cardName;
    public String itemName;
    public String[] itemNames;
    public String[] editions;
    public String[] colors;
    public int startDate;
    public int endDate;
    public String[] rarity;
    public String[] subTypes;
    public String[] cardTypes;
    public String[] superTypes;
    public int[] manaCosts;
    public String[] keyWords;
    public String colorType;
    public String cardText;
    public boolean matchAllSubTypes;
    public boolean matchAllColors;
    public RewardData[] cardUnion;
    public String[] deckNeeds;
    public RewardData[] rotation;
    public Deck cardPack;
    public String sourceDeck;
    public String minDate;

    public RewardData() { }

    public RewardData(RewardData rewardData) {
        if (rewardData == null)
            return;

        type             = rewardData.type;
        probability      = rewardData.probability;
        count            = rewardData.count;
        addMaxCount      = rewardData.addMaxCount;
        cardName         = rewardData.cardName;
        itemName         = rewardData.itemName;
        startDate        = rewardData.startDate;
        endDate          = rewardData.endDate;
        itemNames        = rewardData.itemNames == null ? null : rewardData.itemNames.clone();
        editions         = rewardData.editions == null ? null : rewardData.editions.clone();
        colors           = rewardData.colors == null ? null : rewardData.colors.clone();
        rarity           = rewardData.rarity == null ? null : rewardData.rarity.clone();
        subTypes         = rewardData.subTypes == null ? null : rewardData.subTypes.clone();
        cardTypes        = rewardData.cardTypes == null ? null : rewardData.cardTypes.clone();
        superTypes       = rewardData.superTypes == null ? null : rewardData.superTypes.clone();
        manaCosts        = rewardData.manaCosts == null ? null : rewardData.manaCosts.clone();
        keyWords         = rewardData.keyWords == null ? null : rewardData.keyWords.clone();
        colorType        = rewardData.colorType;
        cardText         = rewardData.cardText;
        matchAllSubTypes = rewardData.matchAllSubTypes;
        matchAllColors   = rewardData.matchAllColors;
        cardUnion        = rewardData.cardUnion == null ? null : rewardData.cardUnion.clone();
        rotation         = rewardData.rotation == null ? null : rewardData.rotation.clone();
        deckNeeds        = rewardData.deckNeeds == null ? null : rewardData.deckNeeds.clone();
        cardPack         = rewardData.cardPack;
        sourceDeck       = rewardData.sourceDeck;
        minDate          = rewardData.minDate;
    }

    private static Iterable<PaperCard> allCards;
    private static Iterable<PaperCard> allEnemyCards;

    static private void initializeAllCards() {
        ConfigData configData = Config.instance().getConfigData();
        RewardData legals = configData.legalCards;

        List<Predicate<PaperCard>> filters = new ArrayList<>();

        if (legals != null)
            filters.add(new CardUtil.CardPredicate(legals, true));
        
        // Filter out by editions and obtainability
        if (configData.allowedEditions != null && configData.allowedEditions.length > 0)
            filters.add(PaperCardPredicates.printedInAnyEditions(configData.allowedEditions));
        else if (configData.restrictedEditions != null && configData.restrictedEditions.length > 0)
            filters.add(PaperCardPredicates.isObtainableNotRestricted(configData.restrictedEditions));
        else
            filters.add(PaperCardPredicates.isObtainableAnyEdition());

        if (Config.instance().getSettingData().excludeAlchemyVariants)
            filters.add(PaperCardPredicates.IS_REBALANCED.negate());

        if (!FModel.getPreferences().getPrefBoolean(FPref.UI_ANTE))
            filters.add(pc -> !pc.getRules().hasKeyword("Remove CARDNAME from your deck before playing if you're not playing for ante."));

        if (!AdventurePlayer.current().isCommanderMode())
            filters.add(pc -> !pc.getRules().getAiHints().getRemNonCommanderDecks());

        filters.add(pc -> !(pc.getRules().isCustom() && pc.getImageKey(false).startsWith(ImageKeys.ADVENTURECARD_PREFIX)));

        Set<String> restrictedCards = new HashSet<>(Arrays.asList(configData.restrictedCards));
        filters.add(pc -> !restrictedCards.contains(pc.getName()));

        // Filter out specific cards.
        allCards = CardUtil.getFullCardPool(false).stream()
                .filter(IterableUtil.and(filters))
                .collect(Collectors.toList());

        //Filter AI cards for enemies.
        allEnemyCards = IterableUtil.filter(allCards, input -> {
            if (input == null) return false;
            return !input.getRules().getAiHints().getRemAIDecks();
        });
    }

    static public Iterable<PaperCard> getAllCards() {
        if (allCards == null)
            initializeAllCards();
        return allCards;
    }

    public static void invalidateCardPool() {
        allCards = null;
        allCardNames = null;
    }

    private static Set<String> allCardNames;

    /** Whether the plane's card pool contains a card of this name, whatever its printing. */
    public static boolean isInCardPool(PaperCard pc) {
        if (allCardNames == null) {
            Set<String> names = new HashSet<>(MagicColor.Constant.BASIC_LANDS);
            for (PaperCard card : getAllCards())
                names.add(card.getName());
            allCardNames = names;
        }
        return allCardNames.contains(pc.getName());
    }

    /**
     * A plane listing its supported commanders plays its own Commander format:
     * its card pool and commanders replace the global Commander legality.
     */
    public static void applyPlaneCommanderLegality() {
        String[] commanders = Config.instance().getConfigData().supportedCommanders;
        if (commanders == null || commanders.length == 0) {
            DeckFormat.setCommanderPoolOverride(null, null);
            return;
        }
        DeckFormat.setCommanderPoolOverride(RewardData::isInCardPool, new HashSet<>(Arrays.asList(commanders)));
    }

    public Array<Reward> generate(boolean isForEnemy, boolean useSeedlessRandom) {
        return generate(isForEnemy, null, useSeedlessRandom);
    }

    public Array<Reward> generate(boolean isForEnemy, boolean useSeedlessRandom, boolean isNoSell) {
        return generate(isForEnemy, null, useSeedlessRandom, isNoSell);
    }

    public Array<Reward> generate(boolean isForEnemy, Iterable<PaperCard> cards, boolean useSeedlessRandom){
        return generate(isForEnemy, cards, useSeedlessRandom, false);
    }

    public Array<Reward> generate(boolean isForEnemy, Iterable<PaperCard> cards, boolean useSeedlessRandom, boolean isNoSell) {
        Random rewardRandom = useSeedlessRandom ? new Random() : WorldSave.getCurrentSave().getWorld().getRandom();
        return restrictToAllowedEditions(generate(isForEnemy, cards, rewardRandom, isNoSell), rewardRandom);
    }

    /**
     * With allowedEditions set, every card reward gets a printing from those editions and
     * cards outside the plane's pool are dropped; in boosters they are replaced instead.
     */
    private static Array<Reward> restrictToAllowedEditions(Array<Reward> rewards, Random random) {
        String[] allowedEditions = Config.instance().getConfigData().allowedEditions;
        if (allowedEditions == null || allowedEditions.length == 0)
            return rewards;
        Array<Reward> ret = new Array<>();
        for (Reward reward : rewards) {
            if (reward.getType() == Reward.Type.Card) {
                PaperCard card = reward.getCard();
                if (!isInCardPool(card)) {
                    System.err.println("Reward outside the plane's card pool dropped: " + card.getName());
                    continue;
                }
                PaperCard printing = CardUtil.ensureAllowedEdition(card);
                if (printing != card) {
                    if (card.hasNoSellValue() && !printing.hasNoSellValue())
                        printing = printing.getNoSellVersion();
                    reward = new Reward(printing, reward.isNoSell());
                }
            } else if (reward.getType() == Reward.Type.CardPack && reward.getDeck() != null) {
                replaceOutOfPoolCards(reward.getDeck(), random);
            }
            ret.add(reward);
        }
        return ret;
    }

    /** Swaps each booster card outside the pool (banned, ante) for a pool card of the same edition and rarity. */
    private static void replaceOutOfPoolCards(Deck pack, Random random) {
        List<PaperCard> outOfPool = new ArrayList<>();
        for (Map.Entry<PaperCard, Integer> entry : pack.getMain())
            if (!isInCardPool(entry.getKey()))
                outOfPool.add(entry.getKey());
        for (PaperCard card : outOfPool) {
            int amount = pack.getMain().count(card);
            pack.getMain().remove(card, amount);
            CardEdition edition = FModel.getMagicDb().getEditions().get(card.getEdition());
            if (edition == null)
                continue;
            List<String> candidates = new ArrayList<>();
            for (CardEdition.EditionEntry entry : edition.getObtainableCards())
                if (entry.rarity() == card.getRarity() && !MagicColor.Constant.BASIC_LANDS.contains(entry.name())
                        && allCardNames.contains(entry.name()))
                    candidates.add(entry.name());
            for (int i = 0; i < amount && !candidates.isEmpty(); i++) {
                PaperCard replacement = FModel.getMagicDb().getCommonCards().getCard(
                        candidates.get(random.nextInt(candidates.size())), edition.getCode());
                if (replacement != null)
                    pack.getMain().add(card.hasNoSellValue() ? replacement.getNoSellVersion() : replacement);
            }
        }
    }

    private Array<Reward> generate(boolean isForEnemy, Iterable<PaperCard> cards, Random rewardRandom, boolean isNoSell) {
        boolean allCardVariants = Config.instance().getSettingData().useAllCardVariants;
        //Keep using same generation method for shop rewards, but fully randomize loot drops by not using the instance pre-seeded by the map

        if (allCards==null)
            initializeAllCards();
        Array<Reward> ret=new Array<>();

        if (probability == 0 || rewardRandom.nextFloat() <= probability) {
            if(type == null || type.isEmpty())
                type="randomCard";
            int maxCount = Math.round(addMaxCount * Current.player().getDifficulty().rewardMaxFactor);
            int addedCount = (maxCount > 0 ? rewardRandom.nextInt(maxCount) : 0);

            switch(type) {
                case "Union":
                    HashSet<PaperCard> pool = new HashSet<>();
                    for (RewardData r : cardUnion) {
                        if (r.cardName != null && !r.cardName.isEmpty() ) {
                            PaperCard pc;
                            if (allCardVariants) {
                                CardDb.CardRequest req = CardDb.CardRequest.fromString(r.cardName);
                                pc = (req.edition != null)
                                    ? CardUtil.getCardByNameAndEdition(req.cardName, req.edition)
                                    : CardUtil.getCardByName(req.cardName);
                            } else {
                                pc = StaticData.instance().getCommonCards().getCard(r.cardName);
                            }
                            if (pc != null)
                                pool.add(pc);
                        } else if (r.sourceDeck != null && !r.sourceDeck.isEmpty() ) {
                            pool.addAll(CardUtil.getDeck(r.sourceDeck, false, false, "", false, false).getAllCardsInASinglePool().toFlatList());
                        } else {
                            pool.addAll(CardUtil.getPredicateResult(allCards, r));
                        }
                    }
                    ArrayList<PaperCard> finalPool = new ArrayList<>(pool);

                    if (finalPool.size() > 0){
                        for (int i = 0; i < count; i++) {
                            if (allCardVariants) {
                                PaperCard cardTemplate = finalPool.get(rewardRandom.nextInt(finalPool.size()));
                                if (cardTemplate != null) {
                                    PaperCard finalCard = CardUtil.getCardByName(cardTemplate.getCardName());
                                    if (finalCard != null)
                                        ret.add(new Reward(finalCard, isNoSell));
                                }
                            } else {
                                PaperCard card = finalPool.get(rewardRandom.nextInt(finalPool.size()));
                                if (card != null)
                                    ret.add(new Reward(card, isNoSell));
                            }
                        }
                    }
                    break;
                case "card":
                case "randomCard":
                    if (cardName != null && !cardName.isEmpty()) {
                        if (allCardVariants) {
                            CardDb.CardRequest request = CardDb.CardRequest.fromString(cardName);
                            PaperCard card = (request.edition != null)
                                ? CardUtil.getCardByNameAndEdition(request.cardName, request.edition)
                                : CardUtil.getCardByName(request.cardName);
                            if (card != null) {
                                for (int i = 0; i < count + addedCount; i++) {
                                    PaperCard finalCard = CardUtil.getCardByNameAndEdition(request.cardName, card.getEdition());
                                    if (finalCard != null)
                                        ret.add(new Reward(finalCard, isNoSell));
                                }
                            }
                        } else {
                            for (int i = 0; i < count + addedCount; i++) {
                                PaperCard card = StaticData.instance().getCommonCards().getCard(cardName);
                                if (card != null)
                                    ret.add(new Reward(card, isNoSell));
                                else
                                    System.err.println("Missing card: " + cardName);
                            }
                        }
                    } else if (sourceDeck != null && !sourceDeck.isEmpty()) {
                        for( PaperCard card : CardUtil.generateCards(CardUtil.getDeck(sourceDeck, false, false, "", false, false).getAllCardsInASinglePool().toFlatList() ,this, count+addedCount, rewardRandom)) {
                            if (card != null)
                                ret.add(new Reward(card, isNoSell));
                        }
                    } else {
                        for (PaperCard card : CardUtil.generateCards(isForEnemy ? allEnemyCards:allCards,this, count + addedCount, rewardRandom)) {
                            if (card != null)
                                ret.add(new Reward(card, isNoSell));
                        }
                    }
                    break;
                case "item":
                    if(itemNames!=null) {
                        for (int i = 0; i < count + addedCount; i++) {
                            String itemName = itemNames[rewardRandom.nextInt(itemNames.length)];
                            ItemData itemData = ItemListData.getItem(itemName);
                            if (itemData != null)
                                ret.add(new Reward(itemData));
                            else
                                System.err.println("Missing item: " + itemName);
                        }
                    } else if (itemName != null && !itemName.isEmpty()) {
                        for (int i = 0; i < count + addedCount; i++) {
                            ItemData itemData = ItemListData.getItem(itemName);
                            if (itemData != null)
                                ret.add(new Reward(itemData));
                            else
                                System.err.println("Missing item: " + itemName);
                        }
                    }
                    break;
                case "cardPackShop": {
                    if (colors == null) {
                        CardEdition.Collection editions = FModel.getMagicDb().getEditions();
                        Predicate<CardEdition> filter = CardEdition.Predicates.CAN_MAKE_BOOSTER;
                        List<CardEdition> allEditions = new ArrayList<>();
                        StreamUtil.stream(editions)
                            .filter(filter)
                            .filter(CardEdition::hasBoosterTemplate)
                            .forEach(allEditions::add);
                        ConfigData configData = Config.instance().getConfigData();

                        if (this.editions != null && this.editions.length > 0) {
                            Set<String> allowed = new HashSet<>(Arrays.asList(this.editions));
                            if (configData.allowedEditions != null && configData.allowedEditions.length > 0)
                                allowed.retainAll(Arrays.asList(configData.allowedEditions));
                            allEditions.removeIf(q -> !allowed.contains(q.getCode()));
                        } else if (configData.allowedEditions != null && configData.allowedEditions.length > 0) {
                            // restricted cards are swapped out of the packs instead of removing their editions
                            Set<String> allowed = new HashSet<>(Arrays.asList(configData.allowedEditions));
                            allEditions.removeIf(q -> !allowed.contains(q.getCode()));
                        } else {
                            for (String restricted : configData.restrictedEditions) {
                                allEditions.removeIf(q -> q.getCode().equals(restricted));
                            }
                            for (String restrictedCard : configData.restrictedCards) {
                                allEditions.removeIf(cardEdition -> cardEdition.getObtainableCards().stream().anyMatch(
                                    o -> o.name().equals(restrictedCard)));
                            }
                            endDate = endDate == 0 ? 9999 : endDate;
                            allEditions.removeIf(q -> q.getDate().getYear()+1900 < startDate || q.getDate().getYear()+1900 > endDate);
                        }
                        for (int i = 0; i < count + addedCount && !allEditions.isEmpty(); i++) {
                            ret.add(new Reward(AdventureEventController.instance().generateBooster(
                                allEditions.get(rewardRandom.nextInt(allEditions.size())).getCode())));
                        }
                    } else {
                        for (int i = 0; i < count + addedCount; i++) {
                            ret.add(new Reward(AdventureEventController.instance().generateBoosterByColor(colors[0])));
                        }
                    }
                    break;
                }
                case "landSketchbookShop":
                    Array<ItemData> sketchbookItems = ItemListData.getSketchBooks();
                    for (int i = 0; i < count + addedCount; i++) {
                        ItemData item = sketchbookItems.get(rewardRandom.nextInt(sketchbookItems.size));
                        if (item != null)
                            ret.add(new Reward(item));
                    }
                    break;
                case "cardPack":
                    if (cardPack!=null) {
                        if (isNoSell) {
                            cardPack.getTags().add("noSell");
                        }
                        ret.add(new Reward(cardPack, isNoSell));
                    }
                    break;
                case "deckCard":
                    if (cards == null)
                        return ret;
                    for (PaperCard card : CardUtil.generateCards(cards,this, count + addedCount + Current.player().bonusDeckCards(), rewardRandom)) {
                        if (card != null)
                            ret.add(new Reward(card, isNoSell));
                    }
                    break;
                case "gold":
                    ret.add(new Reward(count + addedCount));
                    break;
                case "life":
                    ret.add(new Reward(Reward.Type.Life, count + addedCount));
                    break;
                case "mana": //backwards compatibility for reward data
                case "shards":
                    ret.add(new Reward(Reward.Type.Shards, count + addedCount));
                    break;
            }
        }
        return ret;
    }

    static public List<PaperCard> generateAllCards(Iterable<RewardData> dataList, boolean isForEnemy) {
        return rewardsToCards(generateAll(dataList, isForEnemy));
    }
    static public Iterable<Reward> generateAll(Iterable<RewardData> dataList, boolean isForEnemy) {
        Array<Reward> ret = new Array<Reward>();
        for (RewardData data : dataList)
            ret.addAll(data.generate(isForEnemy, false));
        return ret;
    }
    static public List<PaperCard> rewardsToCards(Iterable<Reward> dataList) {
        ArrayList<PaperCard> ret = new ArrayList<PaperCard>();

        boolean allCardVariants = Config.instance().getSettingData().useAllCardVariants;

        if (allCardVariants) {
            String basicLandEdition = "";
            for (Reward data : dataList) {
                PaperCard card = data.getCard();
                if (card.isVeryBasicLand()) {
                    // ensure that all basic lands share the same edition so the deck doesn't look odd
                    if (basicLandEdition.isEmpty()) {
                        basicLandEdition = card.getEdition();
                    }
                    ret.add(CardUtil.getCardByNameAndEdition(card.getName(), basicLandEdition));
                } else {
                    ret.add(card);
                }
            }
        } else {
            for (Reward data : dataList) {
                ret.add(data.getCard());
            }
        }
        return ret;
    }
}
