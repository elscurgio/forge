package forge.screens.home.career;

import java.util.List;

import javax.swing.JPanel;

import forge.gui.CardPicturePanel;
import forge.item.PaperCard;
import forge.toolbox.special.CardImageGrid;
import net.miginfocom.swing.MigLayout;

/**
 * Card thumbnails beside a large picture of the selected one: how every Career screen that is not a deck editor
 * shows cards, so a card is always recognised by its image rather than its name.
 */
final class CareerCardGallery extends JPanel {
    private static final long serialVersionUID = 1L;

    private final CardImageGrid grid;
    private final CardPicturePanel picture = new CardPicturePanel();
    private PaperCard selected = null;

    CareerCardGallery(int columns, int thumbWidth, int thumbHeight) {
        super(new MigLayout("insets 0, gap 8, fill"));
        setOpaque(false);
        grid = new CardImageGrid(columns, thumbWidth, thumbHeight);
        picture.setOpaque(false);
        grid.addSelectionListener(card -> {
            if (card != null) {
                selected = card;
                picture.setItem(card);
            }
        });
        add(grid.getComponent(), "w " + (columns * grid.getCellWidth() + 20) + "!, growy, pushy");
        add(picture, "w 320!, growy, pushy");
    }

    /** Shows these cards and selects the first, so the large picture is never empty. */
    void setCards(List<PaperCard> cards) {
        grid.setItems(cards);
        if (!cards.isEmpty()) {
            grid.setSelected(cards.get(0));
            selected = cards.get(0);
            picture.setItem(cards.get(0));
        }
    }

    /** The card last selected, or null before any. */
    PaperCard getSelected() { return selected; }

    void dispose() {
        grid.dispose();
    }
}
