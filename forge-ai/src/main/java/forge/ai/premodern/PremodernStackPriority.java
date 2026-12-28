package forge.ai.premodern;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import forge.ai.PlayerControllerAi;
import forge.ai.premodern.AuthorizedView.Mana;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/** Binds the stack worker's Counterspell and pass alternatives without invoking standard candidate generation. */
public final class PremodernStackPriority {
    private static final String COUNTER = "Counterspell";

    public record BoundChoice(Action.Kind kind, Optional<SpellAbility> spell) {}

    private final PlayerControllerAi controller;
    private final SpellAbility target;
    private final Decision decision;
    private final Map<Action.Key, Card> sources;

    private PremodernStackPriority(PlayerControllerAi controller, SpellAbility target, Decision decision,
                                   Map<Action.Key, Card> sources) {
        this.controller = controller;
        this.target = target;
        this.decision = decision;
        this.sources = Map.copyOf(sources);
    }

    public static Optional<PremodernStackPriority> prepare(PlayerControllerAi controller) {
        var player = controller.getPlayer();
        var game = player.getGame();
        var phase = game.getPhaseHandler();
        if (controller.getPremodernSeatContext().isEmpty() || phase.getPriorityPlayer() != player
                || (phase.getPhase() != PhaseType.MAIN1 && phase.getPhase() != PhaseType.MAIN2)
                || game.getStack().size() != 1) {
            return Optional.empty();
        }
        var view = controller.snapshotPremodernView();
        if (view.objects().stream().anyMatch(object -> object.faceDown() || object.face().isEmpty()
                || object.zone() == Zone.EXILE || object.zone() == Zone.GRAVEYARD)
                || game.getPlayers().stream().anyMatch(seat -> !seat.getCardsIn(ZoneType.Command).isEmpty())) {
            return Optional.empty();
        }
        var target = game.getStack().peekAbility();
        if (view.stack().size() != 1 || !view.own().mana().equals(Mana.EMPTY) || !target.isSpell()
                || target.getActivatingPlayer() == player) {
            return Optional.empty();
        }
        var stackLine = view.stack().get(0);
        boolean visibleRemoval = view.objects().stream().anyMatch(object -> object.rank() == stackLine.rank()
                && object.face().map(face -> face.name().equals("Swords to Plowshares")).orElse(false));
        if (!visibleRemoval) {
            return Optional.empty();
        }

        Card firstCounter = null;
        for (Card card : player.getCardsIn(ZoneType.Hand)) {
            if (card.isFaceDown() || card.getOwner() != player) {
                return Optional.empty();
            }
            if (card.isBasicLand()) {
                continue;
            }
            if (!COUNTER.equals(card.getName())) {
                return Optional.empty();
            }
            if (firstCounter == null) {
                firstCounter = card;
            }
        }
        var options = new ArrayList<Action>();
        Map<Action.Key, Card> bindings = new LinkedHashMap<>();
        options.add(new Action(new Action.Key("pass", 0), Action.Kind.PASS, List.of(), 0, List.of(), List.of()));
        if (firstCounter != null) {
            if (!hasTwoBlue(view)) {
                // Another payment path could exist. This binder cannot certify a forced pass.
                return Optional.empty();
            }
            var source = view.objects().stream().filter(object -> object.zone() == Zone.HAND
                    && object.controller() == view.context().seat()
                    && object.face().map(face -> face.name().equals(COUNTER)).orElse(false)).findFirst();
            if (source.isEmpty()) {
                return Optional.empty();
            }
            var option = new Action(new Action.Key(COUNTER, source.get().rank()), Action.Kind.PLAY,
                    List.of(), 0, List.of(Integer.toString(stackLine.rank())), List.of());
            options.add(option);
            bindings.put(option.key(), firstCounter);
        }
        return Optional.of(new PremodernStackPriority(controller, target, new Decision(view, options), bindings));
    }

    private static boolean hasTwoBlue(AuthorizedView view) {
        return view.objects().stream().filter(object -> object.zone() == Zone.BATTLEFIELD
                && object.controller() == view.context().seat() && !object.tapped()
                && object.face().map(face -> face.name().equals("Island")).orElse(false)
                && object.battlefield().map(facts -> facts.plainState()).orElse(false)).count() >= 2;
    }

    private static Optional<SpellAbility> candidate(Card card, PlayerControllerAi controller, SpellAbility target) {
        var player = controller.getPlayer();
        var spell = card.getFirstSpellAbility().copy(card, player, false, true);
        if (!spell.canTargetSpellAbility(target)) {
            return Optional.empty();
        }
        spell.getTargets().add(target);
        return spell.canPlay() ? Optional.of(spell) : Optional.empty();
    }

    public Decision decision() {
        return decision;
    }

    public Optional<BoundChoice> revalidate(Decision.Selection selection) {
        var action = decision.resolve(selection);
        var player = controller.getPlayer();
        var game = player.getGame();
        if (game.getPhaseHandler().getPriorityPlayer() != player || game.getStack().peekAbility() != target) {
            return Optional.empty();
        }
        var current = controller.snapshotPremodernView();
        if (!decision.view().equals(current)) {
            return Optional.empty();
        }
        if (action.kind() == Action.Kind.PASS) {
            return Optional.of(new BoundChoice(Action.Kind.PASS, Optional.empty()));
        }
        Card card = sources.get(action.key());
        if (card.getZone() != player.getZone(ZoneType.Hand) || !hasTwoBlue(current)) {
            return Optional.empty();
        }
        return candidate(card, controller, target).map(spell -> new BoundChoice(Action.Kind.PLAY, Optional.of(spell)));
    }
}
