package forge.screens.match;

import forge.game.GameView;

/**
 * The end-of-game screen for a career match: no "start new match", since replaying a lost match would undo its
 * result. The result itself is reported when the player quits the match.
 */
public class CareerWinLose extends ControlWinLose {
    public CareerWinLose(final ViewWinLose view0, final GameView game0, final CMatchUI matchUI) {
        super(view0, game0, matchUI);
    }

    @Override
    public boolean populateCustomPanel() {
        getView().getBtnRestart().setVisible(false);
        return false;
    }

    @Override
    public void actionOnRestart() {
    }
}
