package forge.screens.deckeditor.controllers;

import java.util.HashMap;
import java.util.List;
import java.util.Map.Entry;
import java.util.function.Consumer;

import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.GameType;
import forge.gui.framework.DragCell;
import forge.gui.framework.FScreen;
import forge.item.PaperCard;
import forge.itemmanager.CardManager;
import forge.itemmanager.ItemManagerConfig;
import forge.screens.deckeditor.views.VAllDecks;
import forge.screens.deckeditor.views.VCurrentDeck;
import forge.screens.deckeditor.views.VDeckgen;
import forge.screens.match.controllers.CDetailPicture;
import forge.util.Localizer;
import forge.util.storage.StorageBase;

/**
 * Sideboarding between the games of a match in Forge's deck editor: the catalog is the sideboard, the deck is the
 * main deck, and cards only move between the two. Leaving the editor hands the main deck to the waiting match.
 *
 * <br><br><i>(C at beginning of class name denotes a control class.)</i>
 */
public final class CEditorSideboard extends CDeckEditor<Deck> {
    private final Deck deck;
    private final Consumer<List<PaperCard>> onDone;
    private final DeckController<Deck> controller;
    private DragCell allDecksParent = null;
    private DragCell deckGenParent = null;
    private boolean done = false;

    /** @param onDone receives the main deck once the editor is left */
    public CEditorSideboard(String title, List<PaperCard> sideboard, List<PaperCard> main,
            Consumer<List<PaperCard>> onDone, CDetailPicture cDetailPicture0) {
        super(FScreen.DECK_EDITOR_SIDEBOARD, cDetailPicture0, GameType.Constructed);
        this.onDone = onDone;
        this.deck = new Deck(title);
        this.deck.getMain().add(main);
        this.deck.getOrCreate(DeckSection.Sideboard).add(sideboard);

        CardManager catalogManager = new CardManager(cDetailPicture0, false, false, false);
        CardManager deckManager = new CardManager(cDetailPicture0, false, false, false);
        catalogManager.setCaption(Localizer.getInstance().getMessage("lblSideboard"));
        catalogManager.setAlwaysNonUnique(true);
        deckManager.setAlwaysNonUnique(true);
        setCatalogManager(catalogManager);
        setDeckManager(deckManager);

        controller = new DeckController<>(new StorageBase<>(title, null, new HashMap<>()), this, Deck::new);
    }

    @Override
    protected CardLimit getCardLimit() {
        return CardLimit.None;
    }

    @Override
    protected void onAddItems(Iterable<Entry<PaperCard, Integer>> items, boolean toAlternate) {
        move(items, deck.getOrCreate(DeckSection.Sideboard), deck.getMain());
        getCatalogManager().removeItems(items);
        getDeckManager().addItems(items);
    }

    @Override
    protected void onRemoveItems(Iterable<Entry<PaperCard, Integer>> items, boolean toAlternate) {
        move(items, deck.getMain(), deck.getOrCreate(DeckSection.Sideboard));
        getDeckManager().removeItems(items);
        getCatalogManager().addItems(items);
    }

    private static void move(Iterable<Entry<PaperCard, Integer>> items, CardPool from, CardPool to) {
        for (Entry<PaperCard, Integer> item : items) {
            from.remove(item.getKey(), item.getValue());
            to.add(item.getKey(), item.getValue());
        }
    }

    @Override
    protected void buildAddContextMenu(EditorContextMenuBuilder cmb) {
        cmb.addMoveItems(Localizer.getInstance().getMessage("lblAdd"), Localizer.getInstance().getMessage("lbltodeck"));
    }

    @Override
    protected void buildRemoveContextMenu(EditorContextMenuBuilder cmb) {
        cmb.addMoveItems(Localizer.getInstance().getMessage("lblRemove"), Localizer.getInstance().getMessage("lblfromdeck"));
    }

    @Override
    public void resetTables() {
        sectionMode = DeckSection.Main;
        getCatalogManager().setPool(new CardPool(deck.getOrCreate(DeckSection.Sideboard)));
        getDeckManager().setPool(new CardPool(deck.getMain()));
    }

    @Override
    public DeckController<Deck> getDeckController() {
        return controller;
    }

    @Override
    public void update() {
        getCatalogManager().setup(ItemManagerConfig.DECK_EDITOR);
        getDeckManager().setup(ItemManagerConfig.DECK_EDITOR);

        resetUI();
        // only the match's deck: nothing to save, create or open
        VCurrentDeck.SINGLETON_INSTANCE.getBtnSave().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getBtnSaveAs().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getBtnNew().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getBtnOpen().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getBtnImport().setVisible(false);
        getBtnAddBasicLands().setVisible(false);
        getCbxSection().setVisible(false);

        deckGenParent = removeTab(VDeckgen.SINGLETON_INSTANCE);
        allDecksParent = removeTab(VAllDecks.SINGLETON_INSTANCE);

        controller.setModel(deck);
    }

    @Override
    public boolean canSwitchAway(boolean isClosing) {
        return true;
    }

    // Called when switching away and again when the tab closes: the match resumes on the first call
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
        if (!done) {
            done = true;
            onDone.accept(deck.getMain().toFlatList());
        }
    }
}
