package forge.ai.premodern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import forge.ai.PlayerControllerAi;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

/** Live bindings for the one-attacker declaration supported by the first combat worker. */
public final class PremodernCombatDecision {
    private final PlayerControllerAi controller;
    private final Combat combat;
    private final Card attacker;
    private final Player defender;
    private final Decision decision;

    private PremodernCombatDecision(PlayerControllerAi controller, Combat combat, Card attacker,
                                   Player defender, Decision decision) {
        this.controller = controller;
        this.combat = combat;
        this.attacker = attacker;
        this.defender = defender;
        this.decision = decision;
    }

    public static Optional<PremodernCombatDecision> prepare(PlayerControllerAi controller, Combat combat) {
        var player = controller.getPlayer();
        var game = player.getGame();
        if (controller.getPremodernSeatContext().isEmpty() || game.getCombat() != combat
                || game.getPhaseHandler().getPhase() != PhaseType.COMBAT_DECLARE_ATTACKERS
                || game.getPhaseHandler().getPlayerTurn() != player || !combat.getAttackers().isEmpty()) {
            return Optional.empty();
        }

        var view = controller.snapshotPremodernView();
        if (view.objects().stream().anyMatch(object -> object.faceDown() || object.face().isEmpty()
                || object.zone() != Zone.HAND && object.zone() != Zone.LIBRARY && object.zone() != Zone.BATTLEFIELD)
                || game.getPlayers().stream().anyMatch(seat -> !seat.getCardsIn(ZoneType.Command).isEmpty())) {
            return Optional.empty();
        }
        var candidates = player.getCreaturesInPlay();
        if (candidates.size() != 1) {
            return Optional.empty();
        }
        Card attacker = candidates.getFirst();
        if (attacker.isFaceDown() || attacker.isPhasedOut()) {
            return Optional.empty();
        }
        var visible = view.objects().stream().filter(object -> object.zone() == Zone.BATTLEFIELD
                && object.controller() == view.context().seat()
                && object.face().map(face -> face.name().equals(attacker.getName())).orElse(false)).toList();
        if (visible.size() != 1) {
            return Optional.empty();
        }
        Player defender = game.getPlayers().stream().filter(seat -> seat != player).findFirst().orElseThrow();
        var choices = new ArrayList<Action>();
        if (legal(combat, Map.of())) {
            choices.add(option("hold", 0, List.of()));
        }
        if (canAttack(combat, attacker, defender)) {
            int rank = visible.get(0).rank();
            choices.add(option("attack", rank, List.of(Integer.toString(rank))));
        }
        if (choices.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new PremodernCombatDecision(controller, combat, attacker, defender, new Decision(view, choices)));
    }

    private static Action option(String value, int rank, List<String> attackers) {
        return new Action(new Action.Key(value, rank), Action.Kind.ATTACK, List.of(), 0, attackers, List.of());
    }

    private static boolean legal(Combat combat, Map<Card, GameEntity> assignments) {
        var constraints = combat.getAttackConstraints();
        int violations = constraints.countViolations(assignments);
        return violations >= 0 && violations <= constraints.getLegalAttackers().getRight();
    }

    private static boolean canAttack(Combat combat, Card attacker, Player defender) {
        return CombatUtil.canAttack(attacker, defender)
                && CombatUtil.getAttackCost(attacker.getGame(), attacker, defender) == null
                && legal(combat, Map.of(attacker, defender));
    }

    public Decision decision() {
        return decision;
    }

    /** The declaration hook still owns tapping, costs, triggers and final resolution. */
    public boolean apply(Decision.Selection selection) {
        var action = decision.resolve(selection);
        if (attacker.getGame().getCombat() != combat || !combat.getAttackers().isEmpty()
                || !decision.view().equals(controller.snapshotPremodernView())) {
            return false;
        }
        if (action.targets().isEmpty()) {
            return legal(combat, Map.of());
        }
        if (!canAttack(combat, attacker, defender)) {
            return false;
        }
        combat.addAttacker(attacker, defender);
        return combat.isAttacking(attacker, defender);
    }
}
