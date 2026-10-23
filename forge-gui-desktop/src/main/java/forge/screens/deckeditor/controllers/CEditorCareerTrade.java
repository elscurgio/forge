package forge.screens.deckeditor.controllers;

import java.util.Map.Entry;

import forge.deck.CardPool;
import forge.deck.DeckBase;
import forge.game.GameType;
import forge.gamemodes.career.CareerRun;
import forge.gamemodes.career.CareerSession;
import forge.gui.framework.DragCell;
import forge.gui.framework.FScreen;
import forge.item.PaperCard;
import forge.itemmanager.CardManager;
import forge.itemmanager.ItemManagerConfig;
import forge.screens.deckeditor.views.VAllDecks;
import forge.screens.deckeditor.views.VCardCatalog;
import forge.screens.deckeditor.views.VCurrentDeck;
import forge.screens.deckeditor.views.VDeckgen;
import forge.screens.deckeditor.views.VProbabilities;
import forge.screens.match.controllers.CDetailPicture;
import forge.toolbox.FOptionPane;
import forge.util.Localizer;

/**
 * The career's trade binder in Forge's card screens: the binder's rares on the left, the collection on the right, both
 * with pictures. Adding a binder rare spends one joker on its playset.
 *
 * <br><br><i>(C at beginning of class name denotes a control class.)</i>
 */
public final class CEditorCareerTrade extends ACEditorBase<PaperCard, DeckBase> {
    private final Localizer localizer = Localizer.getInstance();
    private final CareerRun run;
    private final CareerSession session;
    private final Runnable onClose;
    private DragCell allDecksParent = null;
    private DragCell deckGenParent = null;
    private DragCell probsParent = null;

    // Labels this screen changes and gives back on leaving
    private String catalogTabLabel = null;
    private String deckTabLabel = "";
    private String addLabel = "";

    /** @param onClose refreshes the Career screen once the trade binder is left */
    public CEditorCareerTrade(CareerRun run, CareerSession session, Runnable onClose, CDetailPicture cDetailPicture0) {
        super(FScreen.CAREER_TRADE, cDetailPicture0, GameType.Career);
        this.run = run;
        this.session = session;
        this.onClose = onClose;

        CardManager catalogManager = new CardManager(cDetailPicture0, false, true, false);
        CardManager deckManager = new CardManager(cDetailPicture0, false, true, false);
        catalogManager.setAlwaysNonUnique(true);
        deckManager.setAlwaysNonUnique(true);
        setCatalogManager(catalogManager);
        setDeckManager(deckManager);
    }

    @Override
    protected CardLimit getCardLimit() {
        return CardLimit.None;
    }

    /** Buys the playset of the selected binder rare for one joker. */
    @Override
    protected void onAddItems(Iterable<Entry<PaperCard, Integer>> items, boolean toAlternate) {
        if (toAlternate || !items.iterator().hasNext()) {
            return;
        }
        if (run.getData().getProgress().getJokers() == 0) {
            FOptionPane.showMessageDialog(localizer.getMessage("lblCareerNoJoker"));
            return;
        }
        run.buy(items.iterator().next().getKey().getName());
        CareerSession.save(run.getData());
        resetTables();
    }

    @Override
    protected void onRemoveItems(Iterable<Entry<PaperCard, Integer>> items, boolean toAlternate) {
    }

    @Override
    protected void buildAddContextMenu(EditorContextMenuBuilder cmb) {
        cmb.addMoveItems(localizer.getMessage("lblCareerTradeFor"), null);
    }

    @Override
    protected void buildRemoveContextMenu(EditorContextMenuBuilder cmb) {
    }

    @Override
    public void resetTables() {
        CardPool binder = new CardPool();
        for (String card : run.getBinder().getCards()) {
            PaperCard paper = session.toPaperCard(card);
            if (paper != null) {
                binder.add(paper, CareerRun.PLAYSET);
            }
        }
        getCatalogManager().setPool(binder);
        getCatalogManager().setCaption(localizer.getMessage("lblCareerBinderJokers", run.getData().getProgress().getJokers()));
        getDeckManager().setPool(session.toCardPool(run.getData().getCollection()));
    }

    @Override
    public DeckController<DeckBase> getDeckController() {
        return null;
    }

    @Override
    public void update() {
        // The Limited editor's columns: the Quest ones need Quest data (new cards, decks using a card)
        getCatalogManager().setup(ItemManagerConfig.SEALED_POOL);
        getDeckManager().setup(ItemManagerConfig.SEALED_POOL);

        resetUI();

        catalogTabLabel = VCardCatalog.SINGLETON_INSTANCE.getTabLabel().getText();
        VCardCatalog.SINGLETON_INSTANCE.getTabLabel().setText(localizer.getMessage("lblCareerBinder"));
        deckTabLabel = VCurrentDeck.SINGLETON_INSTANCE.getTabLabel().getText();
        VCurrentDeck.SINGLETON_INSTANCE.getTabLabel().setText(localizer.getMessage("lblCareerSpareCards"));
        addLabel = getBtnAdd().getText();
        getBtnAdd().setText(localizer.getMessage("lblCareerTradeFor"));

        getBtnAdd4().setVisible(false);
        getBtnRemove().setVisible(false);
        getBtnRemove4().setVisible(false);
        getBtnAddBasicLands().setVisible(false);
        VCurrentDeck.SINGLETON_INSTANCE.getPnlHeader().setVisible(false);

        deckGenParent = removeTab(VDeckgen.SINGLETON_INSTANCE);
        allDecksParent = removeTab(VAllDecks.SINGLETON_INSTANCE);
        probsParent = removeTab(VProbabilities.SINGLETON_INSTANCE);

        resetTables();
    }

    @Override
    public boolean canSwitchAway(boolean isClosing) {
        return true;
    }

    // Called when switching away and again when the tab closes: only the first call gives the changes back
    @Override
    public void resetUIChanges() {
        if (catalogTabLabel != null) {
            VCardCatalog.SINGLETON_INSTANCE.getTabLabel().setText(catalogTabLabel);
            VCurrentDeck.SINGLETON_INSTANCE.getTabLabel().setText(deckTabLabel);
            getBtnAdd().setText(addLabel);
            catalogTabLabel = null;
        }
        getBtnRemove().setVisible(true);
        VCurrentDeck.SINGLETON_INSTANCE.getPnlHeader().setVisible(true);

        if (deckGenParent != null) {
            deckGenParent.addDoc(VDeckgen.SINGLETON_INSTANCE);
            deckGenParent = null;
        }
        if (allDecksParent != null) {
            allDecksParent.addDoc(VAllDecks.SINGLETON_INSTANCE);
            allDecksParent = null;
        }
        if (probsParent != null) {
            probsParent.addDoc(VProbabilities.SINGLETON_INSTANCE);
            probsParent = null;
        }
        onClose.run();
    }
}
