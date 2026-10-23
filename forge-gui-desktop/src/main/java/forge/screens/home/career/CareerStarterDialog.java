package forge.screens.home.career;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;

import forge.StaticData;
import forge.card.CardEdition;
import forge.card.ColorSet;
import forge.gamemodes.career.CareerSession;
import forge.gamemodes.career.OpponentDeck;
import forge.item.PaperCard;
import forge.toolbox.CardFaceSymbols;
import forge.toolbox.FLabel;
import forge.toolbox.FList;
import forge.toolbox.FOptionPane;
import forge.toolbox.FScrollPane;
import forge.util.Localizer;
import net.miginfocom.swing.MigLayout;

/**
 * Chooses the starter deck of a new career. Each precon shows its colors and set; the selected one shows its
 * featured cards, its rarest and costliest spells.
 */
final class CareerStarterDialog {
    private static final int FEATURED = 3;
    private static final int SYMBOL = 18;

    private CareerStarterDialog() {
    }

    /** The chosen precon, or null when the player cancels. */
    static OpponentDeck choose(CareerSession session, List<OpponentDeck> starters) {
        Localizer localizer = Localizer.getInstance();
        DefaultListModel<OpponentDeck> model = new DefaultListModel<>();
        starters.forEach(model::addElement);
        FList<OpponentDeck> list = new FList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new StarterRenderer(session));
        CareerCardGallery gallery = new CareerCardGallery(FEATURED, 146, 204);
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) {
                gallery.setCards(featured(session, list.getSelectedValue()));
            }
        });
        list.setSelectedIndex(0);

        JPanel panel = new JPanel(new MigLayout("insets 0, gap 8"));
        panel.setOpaque(false);
        panel.add(new FScrollPane(list, true), "w 300!, h 470!");
        panel.add(gallery, "h 470!");

        List<String> buttons = Arrays.asList(localizer.getMessage("lblOK"), localizer.getMessage("lblCancel"));
        int choice = FOptionPane.showOptionDialog(localizer.getMessage("lblCareerChooseStarter"),
                localizer.getMessage("lblCareerNew"), null, panel, buttons, 0);
        gallery.dispose();
        return choice == 0 ? list.getSelectedValue() : null;
    }

    private static String editionName(String code) {
        CardEdition edition = StaticData.instance().getEditions().get(code);
        return edition == null ? code : edition.getName() + " (" + code + ")";
    }

    private static List<PaperCard> featured(CareerSession session, OpponentDeck deck) {
        List<PaperCard> cards = new ArrayList<>();
        for (String card : session.getFeaturedCards(deck, FEATURED)) {
            PaperCard paper = session.toPaperCard(card);
            if (paper != null) {
                cards.add(paper);
            }
        }
        return cards;
    }

    /** A precon's name, then its color symbols and set on a second line. */
    private static final class StarterRenderer extends JPanel implements ListCellRenderer<OpponentDeck> {
        private static final long serialVersionUID = 1L;

        private final CareerSession session;
        private final FLabel name = new FLabel.Builder().fontSize(14).build();
        private final FLabel set = new FLabel.Builder().fontSize(11).build();
        private ColorSet colors = ColorSet.fromMask(0);

        StarterRenderer(CareerSession session) {
            super(new MigLayout("insets 4 6 4 6, gap 0, wrap 1"));
            this.session = session;
            setBorder(BorderFactory.createEmptyBorder());
            add(name);
            add(set, "gapleft " + (5 * SYMBOL + 6) + ", h " + SYMBOL + "!");
            setPreferredSize(new Dimension(280, 50));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends OpponentDeck> source, OpponentDeck deck,
                int index, boolean isSelected, boolean cellHasFocus) {
            name.setText(deck.getName());
            set.setText(deck.getSetCode() == null ? "" : editionName(deck.getSetCode()));
            colors = session.getColors(deck);
            setOpaque(true);
            setBackground(isSelected ? source.getSelectionBackground() : source.getBackground());
            name.setForeground(isSelected ? source.getSelectionForeground() : source.getForeground());
            set.setForeground(isSelected ? source.getSelectionForeground() : source.getForeground());
            return this;
        }

        @Override
        protected void paintChildren(Graphics g) {
            super.paintChildren(g);
            CardFaceSymbols.drawColorSet(g, colors, 6, getHeight() - SYMBOL - 4, SYMBOL, false);
        }
    }
}
