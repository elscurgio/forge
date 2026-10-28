package forge.game.event;

import forge.game.phase.PhaseType;
import forge.game.player.PlayerView;
import forge.util.TextUtil;

/** Fired when the player holding priority passes it (chose nothing to play). */
public record GameEventPriorityPassed(PlayerView turn, PhaseType phase, PlayerView player, boolean stackEmpty) implements GameEvent {

    @Override
    public <T> T visit(IGameEventVisitor<T> visitor) {
        return visitor.visit(this);
    }

    @Override
    public String toString() {
        return TextUtil.concatWithSpace("Priority passed -", player.toString());
    }
}
