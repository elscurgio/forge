package forge.screens.home.career;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.swing.JPanel;

import forge.StaticData;
import forge.card.CardEdition;
import forge.gamemodes.career.CareerRun;
import forge.item.PaperCard;
import forge.toolbox.FButton;
import forge.toolbox.FLabel;
import forge.toolbox.FOptionPane;
import forge.toolbox.FSpinner;
import forge.util.Localizer;
import forge.view.FDialog;
import net.miginfocom.swing.MigLayout;

/**
 * Opens boosters in bulk: the player splits the reserve among the bloc's sets once, then sees every card opened in
 * one gallery. Boosters left out stay in the reserve.
 */
final class CareerBoosterDialog {
    private CareerBoosterDialog() {
    }

    /** How many boosters of each set to open, or null when the player cancels. */
    static Map<String, Integer> chooseSplit(List<String> setCodes, int reserve, Random rng) {
        Localizer localizer = Localizer.getInstance();
        Map<String, FSpinner> spinners = new LinkedHashMap<>();
        FLabel total = new FLabel.Builder().build();

        JPanel panel = new JPanel(new MigLayout("insets 0, gap 8, wrap 2"));
        panel.setOpaque(false);
        for (String set : setCodes) {
            FSpinner spinner = new FSpinner.Builder().minValue(0).maxValue(reserve).initialValue(0).build();
            spinner.addChangeListener(e -> total.setText(totalText(spinners, reserve)));
            spinners.put(set, spinner);
            panel.add(new FLabel.Builder().text(setName(set)).build());
            panel.add(spinner, "w 70px!");
        }
        FButton random = new FButton(localizer.getMessage("lblCareerRandomSplit"));
        random.addActionListener(e -> fill(spinners, CareerRun.randomSplit(setCodes, reserve, rng)));
        panel.add(random, "span 2, gaptop 6");
        panel.add(total, "span 2");
        fill(spinners, CareerRun.randomSplit(setCodes, reserve, rng));

        List<String> buttons = Arrays.asList(localizer.getMessage("lblCareerOpen"), localizer.getMessage("lblCancel"));
        while (true) {
            int choice = FOptionPane.showOptionDialog(localizer.getMessage("lblCareerChooseSplit", reserve),
                    localizer.getMessage("lblCareerOpenBooster"), null, panel, buttons, 0);
            if (choice != 0) {
                return null;
            }
            int count = count(spinners);
            if (count > 0 && count <= reserve) {
                Map<String, Integer> split = new LinkedHashMap<>();
                for (Map.Entry<String, FSpinner> set : spinners.entrySet()) {
                    split.put(set.getKey(), (Integer) set.getValue().getValue());
                }
                return split;
            }
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerSplitInvalid", reserve));
        }
    }

    /** Every card just opened, rarest first, with a large picture of the selected one. */
    static void showOpened(String title, List<PaperCard> cards) {
        FDialog dialog = new FDialog();
        dialog.setTitle(title);
        CareerCardGallery gallery = new CareerCardGallery(6, 146, 204);
        gallery.setCards(cards);
        FButton close = new FButton(Localizer.getInstance().getMessage("lblClose"));
        close.addActionListener(e -> dialog.setVisible(false));
        dialog.add(gallery, "w 1350!, h 620!, wrap");
        dialog.add(close, "w 150!, h 30!, ax c, gaptop 6");
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
        gallery.dispose();
        dialog.dispose();
    }

    private static void fill(Map<String, FSpinner> spinners, Map<String, Integer> split) {
        for (Map.Entry<String, FSpinner> set : spinners.entrySet()) {
            set.getValue().setValue(split.get(set.getKey()));
        }
    }

    private static int count(Map<String, FSpinner> spinners) {
        int total = 0;
        for (FSpinner spinner : spinners.values()) {
            total += (Integer) spinner.getValue();
        }
        return total;
    }

    private static String totalText(Map<String, FSpinner> spinners, int reserve) {
        return Localizer.getInstance().getMessage("lblCareerSplitTotal", count(spinners), reserve);
    }

    static String setName(String code) {
        CardEdition edition = StaticData.instance().getEditions().get(code);
        return edition == null ? code : edition.getName() + " (" + code + ")";
    }
}
