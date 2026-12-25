package forge.ai.premodern;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** One perspective per game. Seat labels follow registration order, even in a mirror. */
public record SeatContext(Seat seat, Registration own, Registration opponent,
                          int gameNumber, List<PublicPlay> history) {
    public enum Seat { FIRST, SECOND }

    /** A past public fact, never evidence of a card's current location. */
    public record PublicPlay(int game, int turn, Seat actor, String cardName) {
        public PublicPlay {
            Objects.requireNonNull(actor);
            if (game < 1 || turn < 0 || cardName.isBlank()) {
                throw new IllegalArgumentException("Invalid public play");
            }
        }
    }

    public SeatContext {
        Objects.requireNonNull(seat);
        Objects.requireNonNull(own);
        Objects.requireNonNull(opponent);
        history = List.copyOf(history);
        if (gameNumber < 1 || history.stream().anyMatch(play -> play.game() >= gameNumber)) {
            throw new IllegalArgumentException("Expected public history from earlier games only");
        }
    }

    public Optional<String> initialRole() {
        return Optional.ofNullable(own.profile().versus().get(opponent.profile().id()));
    }
}
