package forge.ai.premodern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import forge.ai.premodern.AuthorizedView.Mana;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.PremodernOpeningSimulator.Output;
import forge.ai.premodern.PremodernOpeningSimulator.Score;
import forge.ai.premodern.SeatContext.Seat;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;

/** An exact small combat tree for boards and registered pools without spell responses or combat effects. */
final class PremodernCombatSearch {
    private static final Set<String> VANILLA = Set.of("Grizzly Bears", "Hill Giant", "Pearled Unicorn",
            "Scathe Zombies");

    private record Frame(AuthorizedView view, LibrarySample ownWorld, LibrarySample otherWorld, long seed) {}
    private record State(Game game, Player own, Player other) {}

    private static final class Budget {
        private final int maximum;
        private int used;

        private Budget(int maximum) {
            this.maximum = maximum;
        }

        boolean take() {
            if (used == maximum) {
                return false;
            }
            used++;
            return true;
        }
    }

    private PremodernCombatSearch() {}

    static boolean supports(AuthorizedView view, List<Action> actions) {
        Seat self = view.context().seat();
        if (view.context().gameNumber() != 1 || view.active() != self
                || !PhaseType.COMBAT_DECLARE_ATTACKERS.name().equals(view.phase())
                || !view.own().mana().equals(Mana.EMPTY) || !view.opponent().mana().equals(Mana.EMPTY)
                || !plainPool(view.context().own().main()) || !plainPool(view.context().opponent().main())) {
            return false;
        }
        for (SeenObject object : view.objects()) {
            if (object.face().isEmpty()) {
                return false;
            }
            if (object.zone() == Zone.HAND || object.zone() == Zone.LIBRARY) {
                continue;
            }
            var facts = object.battlefield().orElse(null);
            if (object.zone() != Zone.BATTLEFIELD || facts == null || !facts.plainState()
                    || facts.owner() != object.controller() || facts.damage() != 0
                    || !plainName(object.face().orElseThrow().name())) {
                return false;
            }
        }
        for (Seat seat : Seat.values()) {
            Totals totals = seat == self ? view.own() : view.opponent();
            int outside = outside(view, seat).values().stream().mapToInt(Integer::intValue).sum();
            if (totals.handSize() + totals.librarySize() + outside != 60
                    || creatures(view, seat).size() > 1) {
                return false;
            }
        }
        var ownCreature = creatures(view, self);
        return actions.stream().allMatch(action -> action.kind() == Action.Kind.ATTACK && action.x() == 0
                && action.modes().isEmpty() && action.payments().isEmpty()
                && (action.targets().isEmpty() || (ownCreature.size() == 1
                        && !ownCreature.get(0).tapped() && !ownCreature.get(0).battlefield().orElseThrow().sick()
                        && action.targets().equals(List.of(Integer.toString(ownCreature.get(0).rank()))))));
    }

    private static boolean plainPool(Map<String, Integer> pool) {
        return pool.keySet().stream().allMatch(PremodernCombatSearch::plainName);
    }

    private static boolean plainName(String name) {
        return VANILLA.contains(name) || PremodernOpeningSimulator.BASIC_LANDS.contains(name);
    }

    private static List<SeenObject> creatures(AuthorizedView view, Seat seat) {
        return view.objects().stream().filter(object -> object.zone() == Zone.BATTLEFIELD
                && object.controller() == seat && VANILLA.contains(object.face().orElseThrow().name())).toList();
    }

    private static Map<String, Integer> outside(AuthorizedView view, Seat seat) {
        var counts = new TreeMap<String, Integer>();
        for (var object : view.objects()) {
            if (object.zone() == Zone.BATTLEFIELD && object.battlefield().orElseThrow().owner() == seat) {
                counts.merge(object.face().orElseThrow().name(), 1, Integer::sum);
            }
        }
        return counts;
    }

    static Output evaluate(AuthorizedView view, List<Action> actions, long seed, int maximum) {
        Seat own = view.context().seat();
        Seat other = own == Seat.FIRST ? Seat.SECOND : Seat.FIRST;
        var frame = new Frame(view, LibrarySample.draw(view, own, outside(view, own), seed),
                LibrarySample.draw(view, other, outside(view, other), seed ^ Long.MIN_VALUE), seed);
        var budget = new Budget(maximum);
        var scores = new ArrayList<Score>();
        for (Action action : actions) {
            Integer score = search(frame, !action.targets().isEmpty(), budget);
            if (score == null) {
                break;
            }
            scores.add(new Score(action.key(), score));
        }
        return new Output(scores, budget.used, scores.size() == actions.size());
    }

    private static Integer search(Frame frame, boolean attack, Budget budget) {
        var model = reconstruct(frame);
        Card defender = creature(model.other());
        boolean canBlock = attack && defender != null
                && CombatUtil.canBlock(creature(model.own()), defender);
        int worst = Integer.MAX_VALUE;
        for (boolean blocked : canBlock ? List.of(false, true) : List.of(false)) {
            if (!budget.take()) {
                return null;
            }
            var first = reconstruct(frame);
            fight(first.own(), first.other(), attack, blocked);
            int bestForOpponent = score(first);
            if (!first.game().isGameOver()) {
                advance(first, frame.view().turn());
                Card returning = creature(first.other());
                if (returning != null && CombatUtil.canAttack(returning, first.own())) {
                    Card ownBlocker = creature(first.own());
                    boolean canBlockReturn = ownBlocker != null && CombatUtil.canBlock(returning, ownBlocker);
                    int bestDefense = Integer.MIN_VALUE;
                    for (boolean blockReturn : canBlockReturn ? List.of(false, true) : List.of(false)) {
                        if (!budget.take()) {
                            return null;
                        }
                        var reply = reconstruct(frame);
                        fight(reply.own(), reply.other(), attack, blocked);
                        if (!budget.take()) {
                            return null;
                        }
                        advance(reply, frame.view().turn());
                        fight(reply.other(), reply.own(), true, blockReturn);
                        bestDefense = Math.max(bestDefense, score(reply));
                    }
                    bestForOpponent = Math.min(bestForOpponent, bestDefense);
                }
            }
            worst = Math.min(worst, bestForOpponent);
        }
        return worst;
    }

    private static State reconstruct(Frame frame) {
        MyRandom.setRandom(new Random(frame.seed()));
        var game = PremodernOpeningSimulator.createGame();
        var own = game.getPlayers().get(1);
        var other = game.getPlayers().get(0);
        PremodernOpeningSimulator.fill(own, frame.ownWorld(), frame.view().own().life());
        PremodernOpeningSimulator.fill(other, frame.otherWorld(), frame.view().opponent().life());
        for (var object : frame.view().objects()) {
            if (object.zone() != Zone.BATTLEFIELD) {
                continue;
            }
            var controller = object.controller() == frame.view().context().seat() ? own : other;
            var card = PremodernOpeningSimulator.add(controller, object.face().orElseThrow().name(), ZoneType.Battlefield);
            var facts = object.battlefield().orElseThrow();
            if (card.getNetPower() != facts.power() || card.getNetToughness() != facts.toughness()) {
                throw new IllegalArgumentException("Visible permanent does not match the combat model");
            }
            card.setSickness(facts.sick());
            card.setTapped(object.tapped());
        }
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, own, frame.view().turn());
        return new State(game, own, other);
    }

    private static Card creature(Player player) {
        return player.getCreaturesInPlay().stream().findFirst().orElse(null);
    }

    private static void fight(Player attacking, Player defending, boolean attack, boolean block) {
        if (!attack) {
            return;
        }
        Card attacker = creature(attacking);
        if (attacker == null || !CombatUtil.canAttack(attacker, defending)) {
            throw new IllegalArgumentException("Illegal attack in reconstructed combat");
        }
        var combat = new Combat(attacking);
        attacking.getGame().getPhaseHandler().setCombat(combat);
        combat.addAttacker(attacker, defending);
        if (!CombatUtil.validateAttackers(combat)) {
            throw new IllegalArgumentException("Illegal declaration in reconstructed combat");
        }
        attacker.setTapped(true);
        if (block) {
            Card blocker = creature(defending);
            if (blocker == null || !CombatUtil.canBlock(attacker, blocker, combat)) {
                throw new IllegalArgumentException("Illegal block in reconstructed combat");
            }
            combat.addBlocker(attacker, blocker);
        }
        combat.setBlocked(attacker, block);
        combat.orderBlockersForDamageAssignment();
        combat.orderAttackersForDamageAssignment();
        if (combat.assignCombatDamage(false)) {
            combat.dealAssignedDamage();
        }
        attacking.getGame().getAction().checkStateEffects(false);
    }

    private static void advance(State state, int turn) {
        for (Card card : state.game().getCardsIn(ZoneType.Battlefield)) {
            card.setDamage(0);
            if (card.getController() == state.other()) {
                card.setTapped(false);
                card.setSickness(false);
            }
        }
        state.game().getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, state.other(), turn + 1);
    }

    private static int score(State state) {
        if (state.own().getLife() <= 0) {
            return -10_000;
        }
        if (state.other().getLife() <= 0) {
            return 10_000;
        }
        return 10 * (state.own().getLife() - state.other().getLife())
                + state.own().getCreaturesInPlay().size() - state.other().getCreaturesInPlay().size();
    }
}
