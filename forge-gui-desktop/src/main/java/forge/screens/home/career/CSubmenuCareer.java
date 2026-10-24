package forge.screens.home.career;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.ButtonGroup;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import forge.Singletons;
import forge.gamemodes.career.CareerData;
import forge.gamemodes.career.CareerEvent;
import forge.gamemodes.career.CareerEventTier;
import forge.gamemodes.career.CareerIO;
import forge.gamemodes.career.CareerRun;
import forge.gamemodes.career.CareerSession;
import forge.gamemodes.career.OpponentDeck;
import forge.gui.SOverlayUtils;
import forge.gui.framework.FScreen;
import forge.gui.framework.ICDoc;
import forge.screens.deckeditor.CDeckEditorUI;
import forge.screens.deckeditor.controllers.CEditorCareer;
import forge.screens.deckeditor.controllers.CEditorCareerTrade;
import forge.toolbox.FOptionPane;
import forge.toolbox.FRadioButton;
import forge.util.Localizer;
import net.miginfocom.swing.MigLayout;

/**
 * Controls the Career screen. Every change to the career is saved straight away, the match result included.
 *
 * <br><br><i>(C at beginning of class name denotes a control class.)</i>
 */
public enum CSubmenuCareer implements ICDoc {
    SINGLETON_INSTANCE;

    private static final int MIN_DECK = 60;
    private static final int MAX_SIDEBOARD = 15;

    private final VSubmenuCareer view = VSubmenuCareer.SINGLETON_INSTANCE;
    private final Localizer localizer = Localizer.getInstance();
    private CareerSession session;
    private CareerRun run;
    private boolean choosingRare = false;

    @Override
    public void register() {
    }

    @Override
    public void initialize() {
        view.getBtnLoad().addActionListener(e -> load());
        view.getBtnNew().addActionListener(e -> newCareer());
        view.getBtnDelete().addActionListener(e -> delete());
        view.getBtnEnter().addActionListener(e -> enter());
        view.getBtnPlay().addActionListener(e -> play());
        view.getBtnTrade().addActionListener(e -> trade());
        view.getBtnDeck().addActionListener(e -> editDeck());
    }

    @Override
    public void update() {
        refreshCareerList();
        refresh();
    }

    private void refreshCareerList() {
        view.getCbxCareers().removeAllItems();
        for (File file : CareerIO.list(CareerSession.getSaveDir())) {
            String name = file.getName();
            view.getCbxCareers().addItem(name.substring(0, name.length() - CareerIO.SUFFIX_DATA.length()));
        }
        if (run != null) {
            view.getCbxCareers().setSelectedItem(run.getData().getName());
        }
    }

    private void load() {
        String name = (String) view.getCbxCareers().getSelectedItem();
        if (name == null) {
            return;
        }
        try {
            CareerData data = CareerIO.load(CareerIO.getFile(CareerSession.getSaveDir(), name));
            session = CareerSession.forBloc(data.getBlocName());
            run = session.open(data);
            save();
        } catch (IOException | RuntimeException e) {
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerLoadError", e.getMessage()));
        }
        refresh();
    }

    private void delete() {
        String name = (String) view.getCbxCareers().getSelectedItem();
        if (name == null || !FOptionPane.showConfirmDialog(localizer.getMessage("lblCareerDeleteConfirm", name),
                localizer.getMessage("lblCareerDelete"))) {
            return;
        }
        try {
            CareerIO.delete(CareerSession.getSaveDir(), name);
        } catch (IOException e) {
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerDeleteError", e.getMessage()));
            return;
        }
        if (run != null && run.getData().getName().equals(name)) {
            run = null;
            session = null;
        }
        refreshCareerList();
        refresh();
    }

    private void newCareer() {
        Map<String, Boolean> blocs = CareerSession.listBlocs();
        List<String> blocNames = new ArrayList<>(blocs.keySet());
        List<String> options = new ArrayList<>();
        String firstPlayable = null;
        for (String bloc : blocNames) {
            options.add(blocs.get(bloc) ? bloc : localizer.getMessage("lblCareerBlocNoData", bloc));
            if (firstPlayable == null && blocs.get(bloc)) {
                firstPlayable = bloc;
            }
        }
        String chosen = FOptionPane.showInputDialog(localizer.getMessage("lblCareerChooseBloc"),
                localizer.getMessage("lblCareerNew"), null, firstPlayable, options);
        if (chosen == null) {
            return;
        }
        String bloc = blocNames.get(options.indexOf(chosen));
        if (!blocs.get(bloc)) {
            FOptionPane.showMessageDialog(localizer.getMessage("lblCareerBlocUnavailable"));
            return;
        }
        CareerSession blocSession = CareerSession.forBloc(bloc);

        OpponentDeck starter = CareerStarterDialog.choose(blocSession, blocSession.getStarterDecks());
        if (starter == null) {
            return;
        }

        String name = FOptionPane.showInputDialog(localizer.getMessage("lblCareerName"), localizer.getMessage("lblCareerNew"));
        if (name == null || name.trim().isEmpty()) {
            return;
        }
        name = name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (CareerIO.getFile(CareerSession.getSaveDir(), name).exists()) {
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerNameTaken", name));
            return;
        }

        session = blocSession;
        run = session.open(session.newCareer(name, starter));
        save();
        refreshCareerList();
        refresh();
    }

    // Every tier is listed; those without an invitation are greyed out with the result that earns it
    private void enter() {
        if (!isDeckLegal()) {
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerDeckInvalid", MIN_DECK, MAX_SIDEBOARD));
            return;
        }
        List<CareerEventTier> tiers = run.getTiers();
        JPanel panel = new JPanel(new MigLayout("insets 0, gap 4, wrap 1"));
        panel.setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        Map<FRadioButton, CareerEventTier> options = new LinkedHashMap<>();
        for (int i = 0; i < tiers.size(); i++) {
            CareerEventTier tier = tiers.get(i);
            boolean invited = run.canEnter(tier);
            CareerEventTier previous = i == 0 ? null : tiers.get(i - 1);
            FRadioButton option = new FRadioButton(invited || previous == null
                    ? localizer.getMessage("lblCareerEventOption", tier.getName())
                    : localizer.getMessage("lblCareerEventLocked", tier.getName(), previous.getQualifyWins(), previous.getName()));
            option.setEnabled(invited);
            option.setSelected(invited && group.getSelection() == null);
            group.add(option);
            options.put(option, tier);
            panel.add(option);
        }
        List<String> buttons = Arrays.asList(localizer.getMessage("lblOK"), localizer.getMessage("lblCancel"));
        if (FOptionPane.showOptionDialog(localizer.getMessage("lblCareerChooseEvent"),
                localizer.getMessage("lblCareerEnter"), null, panel, buttons, 0) != 0) {
            return;
        }
        for (Map.Entry<FRadioButton, CareerEventTier> option : options.entrySet()) {
            if (option.getKey().isSelected()) {
                run.enter(option.getValue());
                save();
                refresh();
                return;
            }
        }
    }

    private void play() {
        if (!isDeckLegal()) {
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerDeckInvalid", MIN_DECK, MAX_SIDEBOARD));
            return;
        }
        int eventsBefore = run.getData().getHistory().size();
        int invitationBefore = run.getData().getProgress().getHighestInvitation();
        SwingUtilities.invokeLater(() -> {
            SOverlayUtils.startGameOverlay();
            SOverlayUtils.showOverlay();
        });
        session.playMatch(run, () -> SwingUtilities.invokeLater(() -> afterMatch(eventsBefore, invitationBefore)));
        SwingUtilities.invokeLater(SOverlayUtils::hideOverlay);
    }

    private void afterMatch(int eventsBefore, int invitationBefore) {
        // The rare earned by a win comes first, then what the event paid if it is over
        chooseRares();
        List<CareerData.EventRecord> history = run.getData().getHistory();
        if (history.size() > eventsBefore) {
            CareerData.EventRecord last = history.get(history.size() - 1);
            String message = localizer.getMessage("lblCareerEventFinished", last.getSwissWins(), last.getSwissLosses(),
                    last.getSwissWins() + 1);
            int invitation = run.getData().getProgress().getHighestInvitation();
            if (invitation > invitationBefore) {
                message += "\n" + localizer.getMessage("lblCareerInvited", run.getTiers().get(invitation).getName());
            }
            if (last.isChampion()) {
                message = localizer.getMessage("lblCareerChampionTitle", last.getTierName()) + "\n" + message;
            }
            FOptionPane.showMessageDialog(message, last.getTierName());
        }
        refresh();
    }

    // A rare offered after a win is taken before anything else; it is saved, so a reload offers it again.
    // Leaving the match refreshes the screen and reports the match at once: while the dialog is open, a second call
    // must not open another one over it
    private void chooseRares() {
        if (choosingRare || run == null || run.getData().getRareChoice().isEmpty()) {
            return;
        }
        choosingRare = true;
        try {
            List<String> offered = new ArrayList<>(run.getData().getRareChoice());
            run.chooseRare(CareerRareChoiceDialog.choose(session, offered));
            save();
        } finally {
            choosingRare = false;
        }
    }

    private boolean isDeckLegal() {
        int main = 0, side = 0;
        for (String line : run.getData().getDeckMain()) {
            main += CareerRun.cardCount(line);
        }
        for (String line : run.getData().getDeckSideboard()) {
            side += CareerRun.cardCount(line);
        }
        return main >= MIN_DECK && side <= MAX_SIDEBOARD;
    }

    private void trade() {
        Singletons.getControl().setCurrentScreen(FScreen.CAREER_TRADE);
        CDeckEditorUI.SINGLETON_INSTANCE.setEditorController(new CEditorCareerTrade(run, session, this::refresh,
                CDeckEditorUI.SINGLETON_INSTANCE.getCDetailPicture()));
    }

    private void editDeck() {
        Singletons.getControl().setCurrentScreen(FScreen.DECK_EDITOR_CAREER);
        CDeckEditorUI.SINGLETON_INSTANCE.setEditorController(new CEditorCareer(run, session, this::refresh,
                CDeckEditorUI.SINGLETON_INSTANCE.getCDetailPicture()));
    }

    private void save() {
        try {
            CareerSession.save(run.getData());
        } catch (RuntimeException e) {
            FOptionPane.showErrorDialog(localizer.getMessage("lblCareerSaveError", e.getMessage()));
        }
    }

    // Preselects the first choice, so OK works without opening the list
    private static String first(List<String> options) {
        return options.isEmpty() ? null : options.get(0);
    }

    private void refresh() {
        chooseRares();
        boolean loaded = run != null;
        CareerData data = loaded ? run.getData() : null;
        boolean inEvent = loaded && data.getCurrentEvent() != null;

        view.getBtnEnter().setEnabled(loaded && !inEvent && !data.getProgress().isChampion());
        view.getBtnPlay().setEnabled(inEvent);
        // The binder belongs between events: it is refilled when each one ends
        view.getBtnTrade().setEnabled(loaded && !inEvent);
        view.getBtnDeck().setEnabled(loaded);

        if (!loaded) {
            view.getTxtStatus().setText(localizer.getMessage("lblCareerNone"));
            view.getTxtEvent().setText("");
            return;
        }
        view.getTxtStatus().setText(statusText(data));
        view.getTxtEvent().setText(eventText(data));
        view.getTxtEvent().setCaretPosition(0);
    }

    private String statusText(CareerData data) {
        int main = 0, side = 0;
        for (String line : data.getDeckMain()) {
            main += CareerRun.cardCount(line);
        }
        for (String line : data.getDeckSideboard()) {
            side += CareerRun.cardCount(line);
        }
        StringBuilder text = new StringBuilder();
        text.append(localizer.getMessage("lblCareerBloc", data.getBlocName())).append('\n');
        text.append(localizer.getMessage("lblCareerStarter", data.getStarterDeck())).append('\n');
        text.append(localizer.getMessage("lblCareerInvitation",
                run.getTiers().get(data.getProgress().getHighestInvitation()).getName())).append('\n');
        text.append(localizer.getMessage("lblCareerJokers", data.getProgress().getJokers())).append('\n');
        text.append(localizer.getMessage("lblCareerEvents", data.getProgress().getEventsPlayed())).append('\n');
        text.append(localizer.getMessage("lblCareerDeckCount", main, side));
        if (data.getProgress().isChampion()) {
            text.append('\n').append(localizer.getMessage("lblCareerChampion", data.getProgress().getScore()));
        }
        return text.toString();
    }

    private String eventText(CareerData data) {
        StringBuilder text = new StringBuilder();
        CareerData.CurrentEvent current = data.getCurrentEvent();
        if (current != null) {
            CareerEvent event = current.getEvent();
            CareerEventTier tier = run.getCurrentTier();
            if (event.getPhase() == CareerEvent.Phase.TOP8) {
                text.append(localizer.getMessage("lblCareerCurrentTop8", tier.getName())).append('\n');
            } else {
                text.append(localizer.getMessage("lblCareerCurrentEvent", tier.getName(),
                        event.getHumanMatch().getRound(), tier.getRounds())).append('\n');
            }
            text.append(localizer.getMessage("lblCareerRecord", event.getSwissWins(CareerEvent.HUMAN),
                    event.getSwissLosses(CareerEvent.HUMAN))).append('\n');
            text.append(localizer.getMessage("lblCareerOpponent", run.getCurrentOpponent().getName())).append("\n\n");

            text.append(localizer.getMessage("lblCareerStandings")).append('\n');
            List<Integer> standings = event.getStandings();
            for (int i = 0; i < Math.min(16, standings.size()); i++) {
                int seat = standings.get(i);
                String who = seat == CareerEvent.HUMAN ? localizer.getMessage("lblCareerYou") : event.getDeck(seat);
                text.append(i + 1).append(". ").append(who).append("  ").append(event.getSwissWins(seat))
                        .append('-').append(event.getSwissLosses(seat)).append('\n');
            }
            text.append('\n');
        }

        text.append(localizer.getMessage("lblCareerHistory")).append('\n');
        List<CareerData.EventRecord> history = data.getHistory();
        for (int i = history.size() - 1; i >= 0; i--) {
            CareerData.EventRecord record = history.get(i);
            text.append(i + 1).append(". ").append(record.getTierName()).append("  ").append(record.getSwissWins())
                    .append('-').append(record.getSwissLosses()).append(record.isChampion() ? "  *" : "").append('\n');
        }
        return text.toString();
    }
}
