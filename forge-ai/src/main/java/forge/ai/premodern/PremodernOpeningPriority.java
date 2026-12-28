package forge.ai.premodern;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import forge.ai.PlayerControllerAi;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.LandAbility;
import forge.game.zone.ZoneType;

/** Forge-side bindings for an opening decision with only basic lands available from the hand. */
public final class PremodernOpeningPriority {
    public record BoundChoice(Action.Kind kind, Optional<LandAbility> land) {}

    private final PlayerControllerAi controller;
    private final Decision decision;
    private final Map<Action.Key, Card> lands;

    private PremodernOpeningPriority(PlayerControllerAi controller, Decision decision,
                                     Map<Action.Key, Card> lands) {
        this.controller = controller;
        this.decision = decision;
        this.lands = Map.copyOf(lands);
    }

    public static Optional<PremodernOpeningPriority> prepare(PlayerControllerAi controller) {
        var player = controller.getPlayer();
        var game = player.getGame();
        var phase = game.getPhaseHandler();
        if (controller.getPremodernSeatContext().isEmpty() || phase.getPriorityPlayer() != player
                || phase.getTurn() != 1 || phase.getPhase() != PhaseType.MAIN1 || phase.getPlayerTurn() != player) {
            return Optional.empty();
        }

        var view = controller.snapshotPremodernView();
        if (view.context().gameNumber() != 1 || view.objects().stream().anyMatch(object -> object.zone() != Zone.HAND)) {
            return Optional.empty();
        }
        for (var seat : game.getPlayers()) {
            if (!seat.getCardsIn(ZoneType.Command).isEmpty()) {
                return Optional.empty();
            }
        }

        // Bind only the controlled seat's own hand, after constructing the authorized view.
        Map<String, ArrayDeque<Card>> byName = new HashMap<>();
        for (Card card : player.getCardsIn(ZoneType.Hand)) {
            if (card.getOwner() != player || card.isFaceDown() || !card.isBasicLand()) {
                return Optional.empty();
            }
            byName.computeIfAbsent(card.getName(), key -> new ArrayDeque<>()).add(card);
        }

        var choices = new ArrayList<Action>();
        Map<Action.Key, Card> lands = new HashMap<>();
        choices.add(option("pass", 0, Action.Kind.PASS));
        var offeredNames = new HashSet<String>();
        for (var object : view.objects()) {
            if (object.controller() != view.context().seat()) {
                continue;
            }
            String name = object.face().orElseThrow().name();
            var copies = byName.get(name);
            if (copies == null || copies.isEmpty()) {
                return Optional.empty();
            }
            Card land = copies.removeFirst();
            // In this opening-only domain, identical basic lands have the same legal effect.
            if (player.canPlayLand(land, false, null) && offeredNames.add(name)) {
                var choice = option(name, object.rank(), Action.Kind.PLAY);
                choices.add(choice);
                lands.put(choice.key(), land);
            }
        }
        if (byName.values().stream().anyMatch(copies -> !copies.isEmpty())) {
            return Optional.empty();
        }
        return Optional.of(new PremodernOpeningPriority(controller, new Decision(view, choices), lands));
    }

    private static Action option(String key, int rank, Action.Kind kind) {
        return new Action(new Action.Key(key, rank), kind, List.of(), 0,
                List.of(), List.of());
    }

    public Decision decision() {
        return decision;
    }

    /** Explicit pass is distinct from a stale choice. Forge consumes the returned ability. */
    public Optional<BoundChoice> revalidate(Decision.Selection selection) {
        var option = decision.resolve(selection);
        var player = controller.getPlayer();
        if (player.getGame().getPhaseHandler().getPriorityPlayer() != player
                || !decision.view().equals(controller.snapshotPremodernView())) {
            return Optional.empty();
        }
        if (option.kind() == Action.Kind.PASS) {
            return Optional.of(new BoundChoice(Action.Kind.PASS, Optional.empty()));
        }
        Card land = lands.get(option.key());
        if (land.getZone() != player.getZone(ZoneType.Hand) || !player.canPlayLand(land, false, null)) {
            return Optional.empty();
        }
        var play = new LandAbility(land, land.getCurrentState());
        play.setActivatingPlayer(player);
        return Optional.of(new BoundChoice(Action.Kind.PLAY, Optional.of(play)));
    }
}
