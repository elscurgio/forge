package forge.gamemodes.match.input;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.event.GameEventPriorityPassed;
import forge.game.phase.PhaseHandler;
import forge.gui.control.FControlGamePlayback;
import forge.gui.control.PlaybackSpeed;

public class InputPlaybackControl extends InputSyncronizedBase {
    private static final long serialVersionUID = 7979208993306642072L;

    final FControlGamePlayback control;

    private boolean isPaused = false;
    private boolean isReviewStop = false;

    private final Game game;
    public InputPlaybackControl(final Game game0, final FControlGamePlayback fControlGamePlayback) {
        super(fControlGamePlayback.getController());
        game = game0;
        control = fControlGamePlayback;
        setPause(false);
    }

    @Override
    protected void showMessage() {
        setPause(false);
    }

    //update message based on current turn and paused state
    private int currentTurn;
    public void updateTurnMessage() {
        if (isPaused) {
            showMessage(getTurnPhasePriorityMessage(game));
            currentTurn = 0;
        } else {
            final PhaseHandler ph = game.getPhaseHandler();
            if (currentTurn == ph.getTurn()) { return; }

            currentTurn = ph.getTurn();
            showMessage("Turn " + currentTurn + " (" + ph.getPlayerTurn() + ")");
        }
    }

    private void setPause(final boolean pause) {
        isPaused = pause; 
        if (isPaused) {
            getController().getGui().updateButtons(null, "Resume", "Step", true, true, true);
        } else {
            getController().getGui().updateButtons(null, "Pause", control.getSpeed().nextSpeedText(), true, true, true);
        }
        getController().getGui().setGamePause(isPaused);
    }

    public void pause() {
        if (isPaused) { return; }
        control.pause();
        setPause(true);
    }

    /** AI review mode: the game thread is about to wait until the spectator continues. */
    public void reviewPause(final GameEventPriorityPassed ev) {
        isReviewStop = true;
        showMessage(ev.player() + " passe la priorité - " + ev.phase().nameForUi
                + (ev.stackEmpty() ? "" : " (pile non vide)")
                + "\nCommentaire optionnel dans le champ ci-dessous, puis Continuer.");
        getController().getGui().updateButtons(null, "Continuer", "Fin du tour", true, true, true);
    }

    private void endReviewStop(final boolean toNextTurn) {
        isReviewStop = false;
        currentTurn = 0;
        setPause(isPaused);
        control.reviewContinue(toNextTurn);
    }

    @Override
    protected void onOk() {
        if (isReviewStop) {
            endReviewStop(false);
            return;
        }
        if (isPaused) {
            control.resume();
            setPause(false);
        } else {
            control.pause();
            setPause(true);
        }
    }

    @Override
    protected void onCancel() {
        if (isReviewStop) {
            endReviewStop(true);
            return;
        }
        if (isPaused) {
            control.singleStep();
        }
        else {
            PlaybackSpeed speed = control.getSpeed().nextSpeed();

            control.setSpeed(speed);
            getController().getGui().setGameSpeed(speed);
            setPause(isPaused); // update message
        }
    }

    @Override
    public String getActivateAction(Card card) {
        return null;
    }
}
