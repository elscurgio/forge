package forge.screens.home.career;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.swing.JPanel;

import forge.gamemodes.career.CareerSession;
import forge.item.PaperCard;
import forge.toolbox.FOptionPane;
import forge.util.Localizer;
import net.miginfocom.swing.MigLayout;

/** After a match win: the rares offered, as images, and the one the player takes as a playset. */
final class CareerRareChoiceDialog {
    private CareerRareChoiceDialog() {
    }

    /** The rare chosen; the dialog cannot be dismissed without one, so the choice is never lost. */
    static String choose(CareerSession session, List<String> rares) {
        Localizer localizer = Localizer.getInstance();
        List<PaperCard> cards = new ArrayList<>();
        for (String rare : rares) {
            PaperCard paper = session.toPaperCard(rare);
            if (paper != null) {
                cards.add(paper);
            }
        }
        if (cards.isEmpty()) {
            return rares.get(0);
        }
        CareerCardGallery gallery = new CareerCardGallery(cards.size(), 146, 204);
        gallery.setCards(cards);
        JPanel panel = new JPanel(new MigLayout("insets 0, gap 8"));
        panel.setOpaque(false);
        panel.add(gallery, "h 470!");

        FOptionPane.showOptionDialog(localizer.getMessage("lblCareerRareChoice"), localizer.getMessage("lblCareerRareChoiceTitle"),
                null, panel, Collections.singletonList(localizer.getMessage("lblCareerRareChoose")), 0);
        PaperCard chosen = gallery.getSelected();
        gallery.dispose();
        return chosen == null ? cards.get(0).getName() : chosen.getName();
    }
}
