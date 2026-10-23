package forge.screens.home.career;

import javax.swing.JPanel;
import javax.swing.SwingConstants;

import forge.gui.framework.DragCell;
import forge.gui.framework.DragTab;
import forge.gui.framework.EDocID;
import forge.screens.home.EMenuGroup;
import forge.screens.home.IVSubmenu;
import forge.screens.home.VHomeUI;
import forge.toolbox.FButton;
import forge.toolbox.FComboBox;
import forge.toolbox.FLabel;
import forge.toolbox.FScrollPane;
import forge.toolbox.FSkin;
import forge.toolbox.FTextArea;
import forge.util.Localizer;
import net.miginfocom.swing.MigLayout;

/**
 * The Career screen: pick or start a career, then enter events, play matches, open boosters, trade and edit the deck.
 *
 * <br><br><i>(V at beginning of class name denotes a view class.)</i>
 */
public enum VSubmenuCareer implements IVSubmenu<CSubmenuCareer> {
    SINGLETON_INSTANCE;

    private final Localizer localizer = Localizer.getInstance();
    private final DragTab tab = new DragTab(localizer.getMessage("lblCareer"));
    private DragCell parentCell;

    private final FLabel lblTitle = new FLabel.Builder().text(localizer.getMessage("lblCareer"))
            .fontAlign(SwingConstants.CENTER).fontSize(16).opaque(true).build();
    private final FComboBox<String> cbxCareers = new FComboBox<>();
    private final FButton btnLoad = new FButton(localizer.getMessage("lblCareerLoad"));
    private final FButton btnNew = new FButton(localizer.getMessage("lblCareerNew"));
    private final FButton btnDelete = new FButton(localizer.getMessage("lblCareerDelete"));

    private final FTextArea txtStatus = new FTextArea();
    private final FButton btnEnter = new FButton(localizer.getMessage("lblCareerEnter"));
    private final FButton btnPlay = new FButton(localizer.getMessage("lblCareerPlayMatch"));
    private final FButton btnBooster = new FButton(localizer.getMessage("lblCareerOpenBooster"));
    private final FButton btnTrade = new FButton(localizer.getMessage("lblCareerTrade"));
    private final FButton btnDeck = new FButton(localizer.getMessage("lblCareerEditDeck"));
    private final FTextArea txtEvent = new FTextArea();

    VSubmenuCareer() {
        lblTitle.setBackground(FSkin.getColor(FSkin.Colors.CLR_THEME2));
        txtStatus.setEditable(false);
        txtEvent.setEditable(false);
    }

    @Override
    public void populate() {
        final JPanel container = VHomeUI.SINGLETON_INSTANCE.getPnlDisplay();
        container.removeAll();
        container.setLayout(new MigLayout("insets 0, gap 0, wrap 1"));

        // Each row is its own panel so its columns do not have to line up with the others
        JPanel pnlCareers = new JPanel(new MigLayout("insets 0, gap 1%"));
        pnlCareers.setOpaque(false);
        pnlCareers.add(cbxCareers, "w 40%!, h 30px!");
        pnlCareers.add(btnLoad, "w 19%!, h 30px!");
        pnlCareers.add(btnNew, "w 19%!, h 30px!");
        pnlCareers.add(btnDelete, "w 19%!, h 30px!");

        // Three per row so the labels fit at Forge's smallest window width
        JPanel pnlActions = new JPanel(new MigLayout("insets 0, gap 1% 6px, wrap 3"));
        pnlActions.setOpaque(false);
        for (FButton button : new FButton[] {btnEnter, btnPlay, btnBooster, btnTrade, btnDeck}) {
            pnlActions.add(button, "w 32%!, h 30px!");
        }

        container.add(lblTitle, "w 98%!, h 30px!, gap 1% 0 15px 15px");
        container.add(pnlCareers, "w 98%!, gap 1% 0 0 10px");
        container.add(txtStatus, "w 98%!, gap 1% 0 0 10px");
        container.add(pnlActions, "w 98%!, gap 1% 0 0 6px");
        container.add(new FScrollPane(txtEvent, true), "w 98%!, h 100%, pushy, gap 1% 0 6px 15px");

        if (container.isShowing()) {
            container.validate();
            container.repaint();
        }
    }

    public FComboBox<String> getCbxCareers() { return cbxCareers; }
    public FButton getBtnLoad() { return btnLoad; }
    public FButton getBtnNew() { return btnNew; }
    public FButton getBtnDelete() { return btnDelete; }
    public FTextArea getTxtStatus() { return txtStatus; }
    public FButton getBtnEnter() { return btnEnter; }
    public FButton getBtnPlay() { return btnPlay; }
    public FButton getBtnBooster() { return btnBooster; }
    public FButton getBtnTrade() { return btnTrade; }
    public FButton getBtnDeck() { return btnDeck; }
    public FTextArea getTxtEvent() { return txtEvent; }

    @Override
    public EMenuGroup getGroupEnum() { return EMenuGroup.CAREER; }

    @Override
    public String getMenuTitle() { return localizer.getMessage("lblCareer"); }

    @Override
    public EDocID getItemEnum() { return EDocID.HOME_CAREER; }

    @Override
    public EDocID getDocumentID() { return EDocID.HOME_CAREER; }

    @Override
    public DragTab getTabLabel() { return tab; }

    @Override
    public CSubmenuCareer getLayoutControl() { return CSubmenuCareer.SINGLETON_INSTANCE; }

    @Override
    public void setParentCell(final DragCell cell0) { parentCell = cell0; }

    @Override
    public DragCell getParentCell() { return parentCell; }
}
