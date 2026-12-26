package forge.gamemodes.match.premodern;

import forge.ai.LobbyPlayerAi;
import forge.ai.PlayerControllerAi;
import forge.ai.premodern.Registration;
import forge.ai.premodern.SeatContext;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.sideboard.PremodernSideboard;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.model.FModel;
import forge.player.LobbyPlayerHuman;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/** The two registrations in declaration order, independent of the order used by the match. */
public final class PremodernMatchPreparation {
    public record SeatRegistration(Seat seat, RegisteredPlayer player, Registration registration) {}

    private static final Pattern GUIDE_LINE = Pattern.compile(".{1,90}(?:\\s|$)|.{1,90}");
    private final List<SeatRegistration> seats;
    // RegisteredPlayer uses object identity. Weak keys release finished matches when their seats are collected.
    private static final Set<RegisteredPlayer> CLAIMED_SEATS = Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<Seat, PremodernSideboard> sideboards = new EnumMap<>(Seat.class);

    private PremodernMatchPreparation(final List<SeatRegistration> seats) {
        this.seats = List.copyOf(seats);
        for (final SeatRegistration seat : seats) {
            if (seat.player().getPlayer() instanceof LobbyPlayerAi) {
                sideboards.put(seat.seat(), new PremodernSideboard(seat.seat(), seat.registration(), seat.player(),
                        PremodernMatchPreparation::validateTarget));
            }
        }
    }

    private static void validateTarget(final Deck target) {
        final var format = FModel.getFormats().get("Premodern");
        if (format == null || !format.isDeckLegal(target)) {
            throw new IllegalArgumentException("Illegal Premodern sideboard target");
        }
    }

    public static boolean supports(final GameType type, final boolean hasVariants, final boolean ante,
                                   final int seats, final boolean hasAi) {
        return type == GameType.Constructed && !hasVariants && !ante && seats == 2 && hasAi;
    }

    public static synchronized PremodernMatchPreparation bind(final String declaration, final List<RegisteredPlayer> players,
                                                 final Supplier<? extends PremodernCatalog> catalogSource) {
        if (players.size() != 2 || players.get(0) == players.get(1)
                || players.stream().noneMatch(player -> player.getPlayer() instanceof LobbyPlayerAi)
                || players.stream().anyMatch(player -> !(player.getPlayer() instanceof LobbyPlayerAi)
                                                      && !(player.getPlayer() instanceof LobbyPlayerHuman))) {
            throw new IllegalArgumentException("Premodern requires two distinct local seats and at least one AI");
        }
        final int firstTeam = players.get(0).getTeamNumber();
        if (firstTeam >= 0 && firstTeam == players.get(1).getTeamNumber()) {
            throw new IllegalArgumentException("Premodern seats must be opponents");
        }
        final List<String> ids = Arrays.stream(declaration.split(",", -1)).map(String::strip).toList();
        if (ids.size() != 2 || ids.stream().anyMatch(id -> !id.matches("[a-z0-9-]+"))) {
            throw new IllegalArgumentException("forge.premodern.match requires two comma-separated profile identifiers");
        }
        requireUnclaimedSeats(players);
        final PremodernCatalog catalog = catalogSource.get();
        final List<SeatRegistration> seats = new ArrayList<>(2);
        for (final Seat seat : Seat.values()) {
            final int index = seat.ordinal();
            final RegisteredPlayer player = players.get(index);
            final String id = ids.get(index);
            final Deck deck = player.getDeck();
            final Registration registration;
            try {
                registration = catalog.bind(id, new Deck(deck, deck.getName()));
            } catch (final IllegalArgumentException ex) {
                throw new IllegalArgumentException("Premodern seat " + (index + 1) + " (" + id + ") - " + ex.getMessage(), ex);
            }
            if (registration == null || !registration.profile().id().equals(id)) {
                throw new IllegalArgumentException("Premodern seat " + (index + 1) + " is missing profile " + id);
            }
            seats.add(new SeatRegistration(seat, player, registration));
        }
        return new PremodernMatchPreparation(seats);
    }

    public List<SeatRegistration> seats() {
        return seats;
    }

    public void validateScope(final GameRules rules) {
        if (!supports(rules.getGameType(), rules.hasAppliedVariants(), rules.useAnte(), seats.size(), true)) {
            throw new IllegalArgumentException("Premodern requires local 1v1 Constructed without variants or ante");
        }
    }

    public void publish(final Consumer<List<Registration>> publish) {
        // Only restartMatch may reuse these players, after restoring both original decks.
        claimSeats(seats.stream().map(SeatRegistration::player).toList());
        publish.accept(seats.stream().map(SeatRegistration::registration).toList());
    }

    private static synchronized void claimSeats(final List<RegisteredPlayer> players) {
        requireUnclaimedSeats(players);
        CLAIMED_SEATS.addAll(players);
    }

    private static void requireUnclaimedSeats(final List<RegisteredPlayer> players) {
        if (players.stream().anyMatch(CLAIMED_SEATS::contains)) {
            throw new IllegalStateException("This Premodern registration already belongs to a match");
        }
    }

    /** Format both declarations for the scrollable lobby view. No live game is needed. */
    public static List<String> declarationLines(final List<Registration> registrations) {
        final List<String> lines = new ArrayList<>();
        for (int i = 0; i < registrations.size(); i++) {
            final Registration registration = registrations.get(i);
            lines.add("Seat " + (i + 1) + " · " + registration.profile().id());
            appendCards(lines, "Main (60)", registration.main());
            appendCards(lines, "Sideboard (15)", registration.sideboard());
            lines.add("");
            lines.add("Guide");
            registration.profile().primer().lines().forEach(line -> {
                if (line.length() <= 90) {
                    lines.add(line);
                } else {
                    GUIDE_LINE.matcher(line).results().map(MatchResult::group).forEach(lines::add);
                }
            });
            lines.add("");
            new TreeMap<>(registration.profile().plans()).forEach((opponent, plan) -> {
                lines.add("Published sideboard plan vs " + opponent);
                appendCards(lines, "In", plan.in());
                appendCards(lines, "Out", plan.out());
                lines.add("");
            });
        }
        return List.copyOf(lines);
    }

    private static void appendCards(final List<String> lines, final String section, final Map<String, Integer> counts) {
        lines.add(section);
        counts.forEach((name, count) -> lines.add(count + " " + name));
    }

    public void attachTo(final Game game) {
        final int gameNumber = game.getMatch().getOutcomes().size() + 1;
        for (final Player player : game.getRegisteredPlayers()) {
            if (player.getController() instanceof PlayerControllerAi controller) {
                final SeatRegistration own = seats.stream()
                        .filter(seat -> seat.player() == player.getRegisteredPlayer()).findFirst().orElseThrow();
                final SeatRegistration opponent = seats.get(1 - own.seat().ordinal());
                controller.attachPremodernSeatContext(new SeatContext(own.seat(), own.registration(),
                        opponent.registration(), gameNumber, List.of()), sideboards.get(own.seat()));
            }
        }
    }
}
