package forge.ai.premodern;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import forge.ai.ComputerUtilMana;
import forge.ai.premodern.AuthorizedView.Mana;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.StackLine;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.PremodernOpeningSimulator.Output;
import forge.ai.premodern.PremodernOpeningSimulator.Score;
import forge.ai.premodern.SeatContext.Seat;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;

/** First stack search: a creature removal spell, a possible counter and the opponent's possible reply. */
final class PremodernStackSearch {
    private static final String REMOVAL = "Swords to Plowshares";
    private static final String COUNTER = "Counterspell";
    private record Frame(AuthorizedView view, LibrarySample own, LibrarySample other, long seed) {}
    private record State(Game game, Player own, Player other, SpellAbility removal) {}

    private PremodernStackSearch() {}

    static boolean supports(AuthorizedView view, List<Action> options) {
        if (view.context().gameNumber() != 1 || view.stack().size() != 1
                || !view.phase().equals(PhaseType.MAIN1.name()) && !view.phase().equals(PhaseType.MAIN2.name())
                || !view.own().mana().equals(Mana.EMPTY) || !view.opponent().mana().equals(Mana.EMPTY)
                || !supportedPool(view.context().own().main()) || !supportedPool(view.context().opponent().main())
                || view.objects().stream().anyMatch(object -> object.face().isEmpty() || !supportedObject(object))) {
            return false;
        }
        StackLine line = view.stack().get(0);
        Seat self = view.context().seat();
        SeenObject removal = byRank(view, line.rank());
        if (line.ability() || line.trigger() || line.opaqueTargets() != 0 || line.cardTargets().size() != 1
                || !line.playerTargets().isEmpty() || !line.stackTargets().isEmpty()
                || removal == null || removal.controller() == self || !name(removal).equals(REMOVAL)
                || view.objects().stream().filter(object -> object.zone() == Zone.STACK).count() != 1) {
            return false;
        }
        SeenObject target = byRank(view, line.cardTargets().get(0));
        if (target == null || target.zone() != Zone.BATTLEFIELD || target.controller() != self) {
            return false;
        }
        for (Seat seat : Seat.values()) {
            var totals = seat == self ? view.own() : view.opponent();
            int outside = outside(view, seat).values().stream().mapToInt(Integer::intValue).sum();
            if (totals.handSize() + totals.librarySize() + outside != 60) {
                return false;
            }
        }
        return options.stream().allMatch(action -> action.kind() == Action.Kind.PASS
                || (action.kind() == Action.Kind.PLAY && isCounter(view, action)
                        && action.x() == 0 && action.modes().isEmpty() && action.payments().isEmpty()
                        && action.targets().equals(List.of(Integer.toString(line.rank())))));
    }

    private static boolean supportedPool(Map<String, Integer> pool) {
        return pool.keySet().stream().allMatch(name -> PremodernCombatSearch.plainName(name)
                || name.equals(REMOVAL) || name.equals(COUNTER));
    }

    private static boolean supportedObject(SeenObject object) {
        if (object.zone() == Zone.BATTLEFIELD) {
            var facts = object.battlefield().orElse(null);
            return facts != null && facts.plainState() && facts.damage() == 0
                    && facts.owner() == object.controller() && PremodernCombatSearch.plainName(name(object));
        }
        return object.zone() == Zone.HAND || object.zone() == Zone.LIBRARY || object.zone() == Zone.STACK;
    }

    private static boolean isCounter(AuthorizedView view, Action action) {
        var card = byRank(view, action.key().rank());
        return card != null && card.zone() == Zone.HAND && card.controller() == view.context().seat()
                && name(card).equals(COUNTER) && action.key().value().equals(COUNTER);
    }

    private static String name(SeenObject object) {
        return object.face().orElseThrow().name();
    }

    private static SeenObject byRank(AuthorizedView view, int rank) {
        return view.objects().stream().filter(object -> object.rank() == rank).findFirst().orElse(null);
    }

    private static Map<String, Integer> outside(AuthorizedView view, Seat seat) {
        var counts = new TreeMap<String, Integer>();
        for (var object : view.objects()) {
            if (object.controller() == seat && (object.zone() == Zone.BATTLEFIELD || object.zone() == Zone.STACK)) {
                counts.merge(name(object), 1, Integer::sum);
            }
        }
        return counts;
    }

    static Output evaluate(AuthorizedView view, List<Action> options, long seed, int budget) {
        Seat own = view.context().seat();
        Seat other = own == Seat.FIRST ? Seat.SECOND : Seat.FIRST;
        var frame = new Frame(view, LibrarySample.draw(view, own, outside(view, own), seed),
                LibrarySample.draw(view, other, outside(view, other), seed ^ Long.MIN_VALUE), seed);
        var scores = new ArrayList<Score>();
        int used = 0;
        for (var action : options) {
            var state = reconstruct(frame);
            SpellAbility ownCounter = null;
            if (action.kind() == Action.Kind.PLAY) {
                ownCounter = castCounter(state.own(), state.removal());
                if (ownCounter == null) {
                    break;
                }
            }
            int resolutions = resolve(state, budget - used);
            used += resolutions;
            if (!state.game().getStack().isEmpty()) {
                break;
            }
            int worst = score(state);
            if (ownCounter != null && frame.other().hand().contains(COUNTER)) {
                var reply = reconstruct(frame);
                var answer = castCounter(reply.own(), reply.removal());
                if (answer == null) {
                    throw new IllegalStateException("Payment changed when replaying the same hypothesis");
                }
                if (castCounter(reply.other(), answer) != null) {
                    used += resolve(reply, budget - used);
                    if (!reply.game().getStack().isEmpty()) {
                        break;
                    }
                    worst = Math.min(worst, score(reply));
                }
            }
            scores.add(new Score(action.key(), worst));
        }
        return new Output(scores, used, scores.size() == options.size());
    }

    private static State reconstruct(Frame frame) {
        MyRandom.setRandom(new Random(frame.seed()));
        Game game = PremodernOpeningSimulator.createGame();
        var own = game.getPlayers().get(1);
        var other = game.getPlayers().get(0);
        PremodernOpeningSimulator.fill(own, frame.own(), frame.view().own().life());
        PremodernOpeningSimulator.fill(other, frame.other(), frame.view().opponent().life());
        Map<Integer, Card> cards = new HashMap<>();
        for (var object : frame.view().objects()) {
            if (object.zone() != Zone.BATTLEFIELD) {
                continue;
            }
            var player = object.controller() == frame.view().context().seat() ? own : other;
            Card permanent = PremodernOpeningSimulator.add(player, name(object), ZoneType.Battlefield);
            var facts = object.battlefield().orElseThrow();
            if (permanent.getNetPower() != facts.power() || permanent.getNetToughness() != facts.toughness()) {
                throw new IllegalArgumentException("Visible permanent does not match the stack model");
            }
            permanent.setTapped(object.tapped());
            permanent.setSickness(facts.sick());
            cards.put(object.rank(), permanent);
        }
        Player active = frame.view().active() == frame.view().context().seat() ? own : other;
        game.getPhaseHandler().devModeSet(PhaseType.valueOf(frame.view().phase()), active, frame.view().turn());
        game.getPhaseHandler().setPriority(other);
        var removal = PremodernOpeningSimulator.add(other, REMOVAL, ZoneType.Hand).getFirstSpellAbility();
        removal.setActivatingPlayer(other);
        var target = cards.get(frame.view().stack().get(0).cardTargets().get(0));
        if (!removal.canTarget(target)) {
            throw new IllegalArgumentException("Removal target is not legal in the reconstructed game");
        }
        removal.getTargets().add(target);
        push(game, removal);
        game.getPhaseHandler().setPriority(own);
        return new State(game, own, other, removal);
    }

    private static SpellAbility castCounter(Player payer, SpellAbility target) {
        Card card = payer.getCardsIn(ZoneType.Hand).stream().filter(c -> c.getName().equals(COUNTER))
                .findFirst().orElse(null);
        if (card == null) {
            return null;
        }
        var game = payer.getGame();
        game.getPhaseHandler().setPriority(payer);
        var counter = card.getFirstSpellAbility();
        counter.setActivatingPlayer(payer);
        if (!counter.canTargetSpellAbility(target) || !counter.canPlay()) {
            return null;
        }
        counter.getTargets().add(target);
        if (!ComputerUtilMana.payManaCost(counter.getPayCosts(), payer, counter, false)) {
            return null;
        }
        push(game, counter);
        return counter;
    }

    private static void push(Game game, SpellAbility spell) {
        var card = game.getAction().moveToStack(spell.getHostCard(), spell);
        spell.setHostCard(card);
        game.getStack().add(spell);
        if (game.getStack().peekAbility() != spell) {
            throw new IllegalStateException("Expected spell on the reconstructed stack");
        }
    }

    private static int resolve(State state, int budget) {
        int spent = 0;
        while (spent < budget && !state.game().getStack().isEmpty()) {
            state.game().getStack().resolveStack();
            state.game().getAction().checkStateEffects(false);
            spent++;
        }
        return spent;
    }

    private static int score(State state) {
        return 10 * (state.own().getCreaturesInPlay().size() - state.other().getCreaturesInPlay().size())
                + state.own().getLife() - state.other().getLife();
    }
}
