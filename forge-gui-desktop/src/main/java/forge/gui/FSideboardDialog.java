package forge.gui;

import forge.deck.CardPool;
import forge.game.card.CardView;
import forge.item.PaperCard;
import forge.itemmanager.CardManager;
import forge.itemmanager.ItemManagerConfig;
import forge.itemmanager.ItemManagerContainer;
import forge.itemmanager.ItemManagerModel;
import forge.itemmanager.views.ImageView;
import forge.toolbox.FButton;
import forge.toolbox.FLabel;
import forge.util.Localizer;
import forge.view.FDialog;
import net.miginfocom.swing.MigLayout;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Sideboarding between games, shown like the deck editor: the main deck above, the sideboard below, both as card
 * images. Double-clicking a card moves it to the other side.
 */
@SuppressWarnings("serial")
public class FSideboardDialog extends FDialog {
    private final CardPool initialMain;
    private final CardPool initialSideboard;
    private final CardManager mainManager;
    private final CardManager sideboardManager;
    private final CardDetailPanel cardDetail = new CardDetailPanel();
    private final CardPicturePanel cardPicture = new CardPicturePanel();
    private List<PaperCard> result = null;

    /** The main deck the player confirmed. */
    public static List<PaperCard> show(final String title, final List<PaperCard> sideboard, final List<PaperCard> main) {
        final FSideboardDialog dialog = new FSideboardDialog(title, pool(sideboard), pool(main));
        dialog.setVisible(true);
        dialog.dispose();
        return dialog.result;
    }

    private FSideboardDialog(final String title, final CardPool sideboard, final CardPool main) {
        final Localizer localizer = Localizer.getInstance();
        this.initialMain = main;
        this.initialSideboard = sideboard;
        this.setTitle(title);
        this.mainManager = createManager();
        this.sideboardManager = createManager();
        this.mainManager.setItemActivateCommand(() -> move(mainManager, sideboardManager));
        this.sideboardManager.setItemActivateCommand(() -> move(sideboardManager, mainManager));
        reset();

        final FButton btnReset = new FButton(localizer.getMessage("lblReset"));
        btnReset.addActionListener(e -> reset());
        final FButton btnOk = new FButton(localizer.getMessage("lblOK"));
        btnOk.addActionListener(e -> {
            result = mainManager.getPool().toFlatList();
            setVisible(false);
        });
        this.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

        final GraphicsDevice gd = this.getGraphicsConfiguration().getDevice();
        final int width = (int) (gd.getDisplayMode().getWidth() * 0.8);
        final int height = (int) (gd.getDisplayMode().getHeight() * 0.85);
        this.setPreferredSize(new Dimension(width, height));
        this.setSize(width, height);

        cardPicture.setOpaque(false);
        final JPanel cardPanel = new JPanel(new MigLayout("insets 0, gap 0, wrap"));
        cardPanel.setOpaque(false);
        cardPanel.add(cardDetail, "w 225px, h 240px, gapbottom 10px");
        cardPanel.add(cardPicture, "w 225px, h 350px");

        final JPanel managers = new JPanel(new MigLayout("insets 0, gap 0, wrap, fill"));
        managers.setOpaque(false);
        managers.add(new ItemManagerContainer(mainManager), "push, grow, h 60%, gapbottom 10px");
        managers.add(new ItemManagerContainer(sideboardManager), "push, grow, h 40%");

        this.add(managers, "push, grow, gapright 10px, gapbottom 10px");
        this.add(cardPanel, "aligny top, wrap");
        this.add(new FLabel.Builder().text(localizer.getMessage("lblSideboardDoubleClick")).build(), "span 2, split 3, growx, pushx");
        this.add(btnReset, "w 140px!, h 26px!, gapright 5px");
        this.add(btnOk, "w 120px!, h 26px!");

        mainManager.setup(ItemManagerConfig.DECK_VIEWER);
        sideboardManager.setup(ItemManagerConfig.DECK_VIEWER);
        updateCaptions();
        this.setDefaultFocus(btnOk);
    }

    private CardManager createManager() {
        final CardManager manager = new CardManager(null, false, false, false) {
            @Override // show the hovered card in the dialog, as the deck viewer does
            protected ImageView<PaperCard> createImageView(final ItemManagerModel<PaperCard> model0) {
                return new ImageView<PaperCard>(this, model0, false) {
                    @Override
                    protected void showHoveredItem(final PaperCard item) {
                        showCard(item);
                    }
                };
            }
        };
        manager.addSelectionListener(e -> showCard(manager.getSelectedItem()));
        return manager;
    }

    private void showCard(final PaperCard item) {
        final CardView card = item == null ? null : CardView.getCardForUi(item);
        if (card == null) {
            return;
        }
        cardDetail.setCard(card, true, false);
        cardPicture.setCard(card.getState(false), true, false);
    }

    private void move(final CardManager from, final CardManager to) {
        for (final PaperCard card : new ArrayList<>(from.getSelectedItems())) {
            from.removeItem(card, 1);
            to.addItem(card, 1);
        }
        updateCaptions();
    }

    private void reset() {
        mainManager.setPool(new CardPool(initialMain));
        sideboardManager.setPool(new CardPool(initialSideboard));
        updateCaptions();
    }

    private void updateCaptions() {
        final Localizer localizer = Localizer.getInstance();
        mainManager.setCaption(localizer.getMessage("ttMain") + " (" + mainManager.getPool().countAll() + ")");
        sideboardManager.setCaption(localizer.getMessage("lblSideboard") + " (" + sideboardManager.getPool().countAll() + ")");
    }

    private static CardPool pool(final List<PaperCard> cards) {
        final CardPool pool = new CardPool();
        for (final PaperCard card : cards) {
            pool.add(card);
        }
        return pool;
    }
}
