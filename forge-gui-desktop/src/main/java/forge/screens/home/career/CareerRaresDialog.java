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

/** The rare playsets just received, after a match win or from rare boosters, shown as images. */
final class CareerRaresDialog {
    private static final int COLUMNS = 5;

    private CareerRaresDialog() {
    }

    static void show(CareerSession session, List<String> rares) {
        Localizer localizer = Localizer.getInstance();
        List<PaperCard> cards = new ArrayList<>();
        for (String rare : rares) {
            PaperCard paper = session.toPaperCard(rare);
            if (paper != null) {
                cards.add(paper);
            }
        }
        if (cards.isEmpty()) {
            return;
        }
        CareerCardGallery gallery = new CareerCardGallery(Math.min(COLUMNS, cards.size()), 146, 204);
        gallery.setCards(cards);
        JPanel panel = new JPanel(new MigLayout("insets 0, gap 8"));
        panel.setOpaque(false);
        panel.add(gallery, "h 470!");

        FOptionPane.showOptionDialog(localizer.getMessage("lblCareerRaresReceived", cards.size()),
                localizer.getMessage("lblCareerRaresTitle"), null, panel,
                Collections.singletonList(localizer.getMessage("lblOK")), 0);
        gallery.dispose();
    }
}
