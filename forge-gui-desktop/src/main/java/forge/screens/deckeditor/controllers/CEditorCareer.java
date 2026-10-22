package forge.screens.deckeditor.controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import forge.StaticData;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.GameType;
import forge.gamemodes.career.CareerData;
import forge.gamemodes.career.CareerEditions;
import forge.gamemodes.career.CareerRun;
import forge.gamemodes.career.CareerSession;
import forge.gui.UiCommand;
import forge.gui.framework.FScreen;
import forge.item.PaperCard;
import forge.itemmanager.CardManager;
import forge.itemmanager.ItemManagerConfig;
import forge.screens.deckeditor.AddBasicLandsDialog;
import forge.screens.deckeditor.SEditorIO;
import forge.screens.deckeditor.views.VAllDecks;
import forge.screens.deckeditor.views.VCurrentDeck;
import forge.screens.deckeditor.views.VDeckgen;
import forge.gui.framework.DragCell;
import forge.screens.match.controllers.CDetailPicture;
import forge.util.ItemPool;
import forge.util.storage.StorageBase;

/**
 * Forge's deck editor on a career's single deck: the catalog is the collection the deck does not use, and basic
 * lands come unlimited from the bloc's first set. Saving writes the deck back into the career on bloc printings.
 *
 * <br><br><i>(C at beginning of class name denotes a control class.)</i>
 */
public final class CEditorCareer extends CDeckEditor<Deck> {
    private final CareerRun run;
    private final CareerSession session;
    private final Runnable onClose;
    private final DeckController<Deck> controller;
    private DragCell allDecksParent = null;
    private DragCell deckGenParent = null;

    /** @param onClose refreshes the Career screen once the editor is left */
    public CEditorCareer(CareerRun run, CareerSession session, Runnable onClose, CDetailPicture cDetailPicture0) {
        super(FScreen.DECK_EDITOR_CAREER, cDetailPicture0, GameType.Career);
        this.run = run;
        this.session = session;
        this.onClose = onClose;

        CardManager catalogManager = new CardManager(cDetailPicture0, false, true, false);
        CardManager deckManager = new CardManager(cDetailPicture0, false, true, false);
        catalogManager.setCaption(run.getData().getName());
        catalogManager.setAlwaysNonUnique(true);
        deckManager.setAlwaysNonUnique(true);
        setCatalogManager(catalogManager);
        setDeckManager(deckManager);

        controller = new DeckController<>(new CareerDeckStorage(), this, Deck::new);

        getBtnAddBasicLands().setCommand((UiCommand) () -> {
            Deck deck = controller.getModel();
            if (deck == null) {
                return;
            }
            String landSet = session.getEditions().getSetCodes().get(0);
            CardPool landsToAdd = new AddBasicLandsDialog(deck, StaticData.instance().getEditions().get(landSet)).show();
            if (landsToAdd != null) {
                onAddItems(landsToAdd, false);
            }
        });
    }

    @Override
    protected CardLimit getCardLimit() {
        return CardLimit.Default;
    }

    @Override
    protected void onAddItems(Iterable<Entry<PaperCard, Integer>> items, boolean toAlternate) {
        CEditorConstructed.onAddItems(this, items, toAlternate);
    }

    @Override
    protected void onRemoveItems(Iterable<Entry<PaperCard, Integer>> items, boolean toAlternate) {
        CEditorConstructed.onRemoveItems(this, items, toAlternate);
        // Basic lands are not owned: taken out of the deck, they go nowhere
        ItemPool<PaperCard> basics = new ItemPool<>(PaperCard.class);
        for (Entry<PaperCard, Integer> item : items) {
            if (item.getKey().getRules().getType().isBasicLand()) {
                basics.add(item.getKey(), item.getValue());
            }
        }
        getCatalogManager().removeItems(basics);
    }

    @Override
    protected void buildAddContextMenu(EditorContextMenuBuilder cmb) {
        CEditorConstructed.buildAddContextMenu(cmb, sectionMode, gameType);
    }

    @Override
    protected void buildRemoveContextMenu(EditorContextMenuBuilder cmb) {
        CEditorConstructed.buildRemoveContextMenu(cmb, sectionMode, gameType, false);
    }

    @Override
    public void resetTables() {
        setEditorMode(sectionMode == null ? DeckSection.Main : sectionMode);
    }

    private void setEditorMode(DeckSection section) {
        sectionMode = section == DeckSection.Sideboard ? DeckSection.Sideboard : DeckSection.Main;
        getCatalogManager().setPool(getRemainingCardPool());
        getDeckManager().setPool(controller.getModel().getOrCreate(sectionMode));
        controller.updateCaptions();
    }

    // The collection less every copy the deck and its sideboard already hold
    private CardPool getRemainingCardPool() {
        CardPool cards = getInitialCatalog();
        cards.removeAll(controller.getModel().getMain());
        cards.removeAll(controller.getModel().getOrCreate(DeckSection.Sideboard));
        return cards;
    }

    @Override
    protected CardPool getInitialCatalog() {
        return session.toCardPool(run.getData().getCollection());
    }

    @Override
    public Boolean isSectionImportable(DeckSection section) {
        return section == DeckSection.Main || section == DeckSection.Sideboard;
    }

    @Override
    public DeckController<Deck> getDeckController() {
        return controller;
    }

    @Override
    public void update() {
        // The Limited editor's columns: the Quest ones need Quest data (new cards, decks using a card)
        getCatalogManager().setup(ItemManagerConfig.SEALED_POOL);
        getDeckManager().setup(ItemManagerConfig.DECK_EDITOR);

        resetUI();
        VCurrentDeck.SINGLETON_INSTANCE.getBtnSave().setVisible(true);
        // One deck per career: no other deck to create, copy or open
        VCurrentDeck.SINGLETON_INSTANCE.getBtnSaveAs().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getBtnNew().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getBtnOpen().setVisible(false);

        getCbxSection().removeAllItems();
        getCbxSection().addItem(DeckSection.Main);
        getCbxSection().addItem(DeckSection.Sideboard);
        getCbxSection().addActionListener(e -> {
            Object section = getCbxSection().getSelectedItem();
            if (section != null) {
                setEditorMode((DeckSection) section);
            }
        });
        getCbxSection().setVisible(true);

        deckGenParent = removeTab(VDeckgen.SINGLETON_INSTANCE);
        allDecksParent = removeTab(VAllDecks.SINGLETON_INSTANCE);

        controller.load(null, run.getData().getName());
    }

    @Override
    public boolean canSwitchAway(boolean isClosing) {
        return SEditorIO.confirmSaveChanges(FScreen.DECK_EDITOR_CAREER, isClosing);
    }

    // Called when switching away and again when the tab closes: only the first call puts the tabs back
    @Override
    public void resetUIChanges() {
        if (deckGenParent != null) {
            deckGenParent.addDoc(VDeckgen.SINGLETON_INSTANCE);
            deckGenParent = null;
        }
        if (allDecksParent != null) {
            allDecksParent.addDoc(VAllDecks.SINGLETON_INSTANCE);
            allDecksParent = null;
        }
        onClose.run();
    }

    /** The career's one deck, under the career's name; saving it rewrites the career's deck lines and saves. */
    private final class CareerDeckStorage extends StorageBase<Deck> {
        CareerDeckStorage() {
            super(run.getData().getName(), null, new HashMap<>());
            CareerData data = run.getData();
            map.put(data.getName(), CareerSession.toDeck(data.getName(), data.getDeckMain(), data.getDeckSideboard()));
        }

        @Override
        public void add(Deck deck) {
            CareerData data = run.getData();
            CareerEditions editions = session.getEditions();
            List<String> main = toLines(deck.getMain(), editions);
            List<String> sideboard = toLines(deck.getOrCreate(DeckSection.Sideboard), editions);
            data.getDeckMain().clear();
            data.getDeckMain().addAll(main);
            data.getDeckSideboard().clear();
            data.getDeckSideboard().addAll(sideboard);
            CareerSession.save(data);
            map.clear();
            map.put(deck.getName(), deck);
        }

        @Override
        public void add(String name, Deck deck) {
            add(deck);
        }

        private List<String> toLines(CardPool cards, CareerEditions editions) {
            Map<String, Integer> byName = new LinkedHashMap<>();
            for (Entry<PaperCard, Integer> card : cards) {
                byName.merge(card.getKey().getName(), card.getValue(), Integer::sum);
            }
            List<String> lines = new ArrayList<>();
            for (Entry<String, Integer> card : byName.entrySet()) {
                lines.add(editions.toBlockPrinting(card.getValue() + " " + card.getKey()));
            }
            return lines;
        }
    }
}
