package forge.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.trigger.Trigger;
import forge.game.zone.ZoneType;

/**
 * Dragonstorm-style combo planning: the AI chains mana rituals only when the chain ends in something that pays off, and
 * holds the Storm finisher until its copies are enough. Reads the AI's own hand and library and the public state only.
 *
 * <p>Three goals, any of which starts a chain:
 * <ol>
 * <li>G1: the finisher, with enough copies and mana, kills with the dragons of the library (Bogardan Hellkite: 5 as it
 * enters; Hunted Dragon: 6 in the air at once, when no opposing flyer can block it) plus the dragons of the hand that
 * the mana left over pays for.</li>
 * <li>G2: no finisher needed, the dragons of the hand the chain pays for and the creatures of the board kill.</li>
 * <li>G3: the chain pays for a big dragon of the hand that the lands alone can't cast.</li>
 * </ol>
 * Nothing starts while an opponent has open blue mana, unless the AI is forced (late in the game, or in danger).
 */
public final class StormCombo {
    private StormCombo() { }

    /** A ritual (or cantrip) in hand: what it costs and the mana it adds. */
    private record Ritual(Card card, int cost, int gain) { }

    /** A dragon in the hand with what it deals the turn it is cast. */
    private record Dragon(Card card, int cost, int damage) { }

    /** Whether a chain that has reached this much mana, storm count and red mana has done what it is for. */
    private interface Goal {
        boolean met(int mana, int storm, boolean red);
    }

    // ---- the cards

    /** The Storm spell of the AI's hand that fetches dragons, if any. */
    public static Card finisher(final Player ai) {
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            if (c.hasKeyword(Keyword.STORM) && c.getFirstSpellAbility() != null
                    && c.getFirstSpellAbility().getApi() == ApiType.ChangeZone
                    && "Library".equals(c.getFirstSpellAbility().getParam("Origin"))) {
                return c;
            }
        }
        return null;
    }

    /** Damage a dragon deals as it enters the battlefield (Bogardan Hellkite: 5), 0 for the others. */
    static int enterDamage(final Card c) {
        if (!c.getType().hasSubtype("Dragon")) {
            return 0;
        }
        int best = 0;
        for (final Trigger t : c.getTriggers()) {
            if (!"ChangesZone".equals(t.getMode().toString()) || !"Battlefield".equals(t.getParam("Destination"))
                    || !"Card.Self".equals(t.getParam("ValidCard")) || !t.hasParam("Execute")) {
                continue;
            }
            final String svar = c.getSVar(t.getParam("Execute"));
            if (svar.contains("DB$ DealDamage") && svar.contains("NumDmg$ ")) {
                final String n = svar.substring(svar.indexOf("NumDmg$ ") + 8).split("[ |]")[0];
                if (n.matches("\\d+")) {
                    best = Math.max(best, Integer.parseInt(n));
                }
            }
        }
        return best;
    }

    /** Whether an opponent has an untapped creature that can block a flyer. */
    static boolean flyingBlockerOpen(final Player ai) {
        for (final Player opp : ai.getOpponents()) {
            for (final Card c : opp.getCreaturesInPlay()) {
                if (!c.isTapped() && (c.hasKeyword(Keyword.FLYING) || c.hasKeyword(Keyword.REACH))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * What a dragon deals the turn it comes: its enter damage, or its power if it flies with haste and no opposing flyer
     * can block it.
     */
    static int value(final Card c, final Player owner) {
        int v = enterDamage(c);
        if (c.getType().hasSubtype("Dragon") && c.hasKeyword(Keyword.HASTE) && c.hasKeyword(Keyword.FLYING)
                && !flyingBlockerOpen(owner)) {
            v = Math.max(v, c.getNetPower() > 0 ? c.getNetPower() : c.getCurrentPower());
        }
        return v;
    }

    /** What each dragon in the AI's library deals the turn it comes, biggest first. */
    static List<Integer> dragonDamage(final Player ai) {
        final List<Integer> out = new ArrayList<>();
        for (final Card c : ai.getCardsIn(ZoneType.Library)) {
            final int d = value(c, ai);
            if (d > 0) {
                out.add(d);
            }
        }
        out.sort(Collections.reverseOrder());
        return out;
    }

    /** The dragon of the list that deals the most the turn it comes, or null if none deals any. */
    public static Card bestDamageDragon(final Iterable<Card> list) {
        Card best = null;
        int damage = 0;
        for (final Card c : list) {
            final int d = value(c, c.getController() != null ? c.getController() : c.getOwner());
            if (d > damage) {
                best = c;
                damage = d;
            }
        }
        return best;
    }

    private static List<Dragon> handDragons(final Player ai) {
        final List<Dragon> out = new ArrayList<>();
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            final int d = value(c, ai);
            if (d > 0 && !c.isLand()) {
                out.add(new Dragon(c, c.getCMC(), d));
            }
        }
        out.sort((a, b) -> Integer.compare(b.damage, a.damage));
        return out;
    }

    /** Damage of the dragons of the hand that this much mana pays for, biggest first. */
    private static int afford(final List<Dragon> hand, final int mana) {
        int left = mana, total = 0;
        for (final Dragon d : hand) {
            if (d.cost <= left) {
                left -= d.cost;
                total += d.damage;
            }
        }
        return total;
    }

    /**
     * Power of the creatures that would get through: flyers when no opposing flyer can block, and the ground creatures
     * left once the opponent has blocked the biggest ones.
     */
    private static int boardDamage(final Player ai) {
        int blockers = 0;
        for (final Player opp : ai.getOpponents()) {
            for (final Card c : opp.getCreaturesInPlay()) {
                if (!c.isTapped()) {
                    blockers++;
                }
            }
        }
        final boolean flyersBlocked = flyingBlockerOpen(ai);
        final List<Integer> ground = new ArrayList<>();
        int total = 0;
        for (final Card c : ai.getCreaturesInPlay()) {
            if (c.isTapped() || c.isSick() || c.hasKeyword(Keyword.DEFENDER)) {
                continue;
            }
            if (c.hasKeyword(Keyword.FLYING) && !flyersBlocked) {
                total += c.getNetPower();
            } else {
                ground.add(c.getNetPower());
            }
        }
        ground.sort(Collections.reverseOrder());
        for (int i = blockers; i < ground.size(); i++) {
            total += ground.get(i);
        }
        return total;
    }

    /**
     * Whether this damage, the damage already on the stack, the Storm copies still to resolve (each fetches a dragon)
     * and the flyers that attack unblocked kill the opponent: then the damage goes to the face, not to creatures.
     */
    public static boolean lethalWithPending(final Player ai, final int damage) {
        int pending = 0, copies = 0;
        for (final SpellAbilityStackInstance si : ai.getGame().getStack()) {
            if (!ai.equals(si.getActivatingPlayer())) {
                continue;
            }
            final SpellAbility s = si.getSpellAbility();
            if (s.getApi() == ApiType.DealDamage && s.hasParam("NumDmg")) {
                pending += AbilityUtils.calculateAmount(s.getHostCard(), s.getParam("NumDmg"), s);
            } else if (s.getApi() == ApiType.ChangeZone && s.getHostCard() != null
                    && s.getHostCard().hasKeyword(Keyword.STORM)) {
                copies++;
            }
        }
        pending += damage(dragonDamage(ai), copies);
        int flyers = 0;
        for (final Card c : ai.getCreaturesInPlay()) {
            if (!c.isTapped() && !c.isSick() && c.hasKeyword(Keyword.FLYING) && !flyingBlockerOpen(ai)) {
                flyers += c.getNetPower();
            }
        }
        return damage + pending + flyers >= opponentLife(ai);
    }

    private static int opponentLife(final Player ai) {
        int life = Integer.MAX_VALUE;
        for (final Player o : ai.getOpponents()) {
            life = Math.min(life, o.getLife());
        }
        return life;
    }

    /** Damage of the {@code resolutions} best dragons of the library. */
    private static int damage(final List<Integer> dragons, final int resolutions) {
        int total = 0;
        for (int i = 0; i < Math.min(resolutions, dragons.size()); i++) {
            total += dragons.get(i);
        }
        return total;
    }

    // ---- the mana

    private static List<Ritual> rituals(final Player ai, final Card finisher) {
        final List<Ritual> out = new ArrayList<>();
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            if (c.equals(finisher) || c.isLand()) {
                continue;
            }
            final SpellAbility sa = c.getFirstSpellAbility();
            if (sa == null || sa.getApi() != ApiType.Mana || !"ManaRitual".equals(sa.getParam("AILogic"))) {
                continue;
            }
            int gain = 0;
            for (SpellAbility part = sa; part != null; part = part.getSubAbility()) {
                if (part.getApi() == ApiType.Mana) {
                    gain += AbilityUtils.calculateAmount(c, part.getParamOrDefault("Amount", "1"), part)
                            * part.getParamOrDefault("Produced", "").split(" ").length;
                }
            }
            out.add(new Ritual(c, c.getCMC(), gain));
        }
        return out;
    }

    /** Storage counters on the AI's lands: each one is a mana for {1} (the activation), colors W/U or U/B. */
    static int storedMana(final Player ai) {
        int total = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            final int counters = c.getCounters(CounterEnumType.STORAGE);
            if (c.isLand() && counters > 1) {
                total += counters - 1;
            }
        }
        return total;
    }

    /** All the mana the chain can start from: sources, the pool and the stored mana. */
    private static int manaNow(final Player ai) {
        return ComputerUtilMana.getAvailableManaEstimate(ai) + storedMana(ai);
    }

    /** Whether red mana is already there: in the pool or from an untapped source. */
    private static boolean redNow(final Player ai) {
        if (ai.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.RED) > 0) {
            return true;
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            for (final SpellAbility ma : c.getManaAbilities()) {
                if (ma.getManaPart() != null && ma.getManaPart().canProduce("R", ma)
                        && !(c.isTapped() && ma.getPayCosts().hasTapCost())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int stormNow(final Player ai) {
        return ai.getGame().getStack().getSpellsCastThisTurn().size();
    }

    // ---- the window

    /** The opponents' untapped sources of blue mana: the AI can't know none of them is a counterspell. */
    public static List<Card> openBlueSources(final Player ai) {
        final List<Card> out = new ArrayList<>();
        for (final Player opp : ai.getOpponents()) {
            for (final Card c : opp.getCardsIn(ZoneType.Battlefield)) {
                if (c.isTapped()) {
                    continue;
                }
                for (final SpellAbility ma : c.getManaAbilities()) {
                    if (ma.getManaPart() != null && ma.getManaPart().canProduce("U", ma)) {
                        out.add(c);
                        break;
                    }
                }
            }
        }
        return out;
    }

    static boolean opponentHasOpenBlue(final Player ai) {
        return !openBlueSources(ai).isEmpty();
    }

    /** The plan B: in danger of dying or late in the game, the AI goes whatever the opponent may hold. */
    static boolean forced(final Player ai) {
        return ai.getTurn() >= 8 || ComputerUtil.aiLifeInDanger(ai, false, 0);
    }

    /** The chain may start: no open blue mana across the table, or no time to wait. */
    static boolean windowOpen(final Player ai) {
        return !opponentHasOpenBlue(ai) || forced(ai);
    }

    // ---- the search

    /** The goals together, for a library of {@code library} damaging dragons. */
    private static Goal goal(final Player ai, final Card finisher, final List<Integer> library, final int life) {
        final List<Dragon> hand = handDragons(ai);
        final int board = boardDamage(ai);
        final int finisherCost = finisher == null ? Integer.MAX_VALUE : finisher.getCMC();
        final int now = manaNow(ai);
        final boolean main2 = ai.getGame().getPhaseHandler().is(PhaseType.MAIN2);
        final boolean forced = forced(ai);
        return (mana, storm, red) -> {
            if (!red) {
                return false;
            }
            // plan B: late in the game or in danger, the finisher is enough, kill or not
            if (forced && finisher != null && mana >= finisherCost) {
                return true;
            }
            // G1: the finisher and its copies
            if (finisher != null && mana >= finisherCost
                    && damage(library, storm + 1) + afford(hand, mana - finisherCost) + board >= life) {
                return true;
            }
            // G2: the dragons of the hand and the board
            final int direct = afford(hand, mana);
            if (direct > 0 && direct + board >= life) {
                return true;
            }
            // G3: a dragon the lands alone can't cast (a creature without haste comes in the second main phase)
            for (final Dragon d : hand) {
                if (d.cost <= mana && d.cost > now && (main2 || d.card.hasKeyword(Keyword.HASTE))) {
                    return true;
                }
            }
            return false;
        };
    }

    /** Whether some order of the remaining rituals reaches the goal. */
    private static boolean search(final List<Ritual> left, final int mana, final int storm, final boolean red, final Goal goal) {
        if (goal.met(mana, storm, red)) {
            return true;
        }
        for (int i = 0; i < left.size(); i++) {
            final Ritual r = left.get(i);
            if (mana < r.cost) {
                continue;
            }
            final List<Ritual> rest = new ArrayList<>(left);
            rest.remove(i);
            // every ritual of the deck adds red
            if (search(rest, mana - r.cost + r.gain, storm + 1, true, goal)) {
                return true;
            }
        }
        return false;
    }

    /** Whether casting this ritual first can still lead to a goal. */
    public static boolean ritualFeedsKill(final Player ai, final SpellAbility ritualSa) {
        if (!windowOpen(ai)) {
            return false;
        }
        final Card finisher = finisher(ai);
        final List<Ritual> all = rituals(ai, finisher);
        final int mana = manaNow(ai);
        final Goal goal = goal(ai, finisher, dragonDamage(ai), opponentLife(ai));
        for (int i = 0; i < all.size(); i++) {
            final Ritual r = all.get(i);
            if (!r.card.equals(ritualSa.getHostCard()) || mana < r.cost) {
                continue;
            }
            final List<Ritual> rest = new ArrayList<>(all);
            rest.remove(i);
            return search(rest, mana - r.cost + r.gain, stormNow(ai) + 1, true, goal);
        }
        return false;
    }

    /** Whether the rituals in hand, the lands and the mana sources reach a goal now. */
    public static boolean planActive(final Player ai) {
        if (!windowOpen(ai)) {
            return false;
        }
        final Card finisher = finisher(ai);
        return search(rituals(ai, finisher), manaNow(ai), stormNow(ai), redNow(ai),
                goal(ai, finisher, dragonDamage(ai), opponentLife(ai)));
    }

    /** A land of the AI with storage counters whose mana the chain can use (X = all the counters). */
    public static boolean useStorage(final Player ai, final SpellAbility sa) {
        final Card host = sa.getHostCard();
        final int counters = host.getCounters(CounterEnumType.STORAGE);
        if (!host.isLand() || counters < 2 || !planActive(ai)) {
            return false;
        }
        sa.setXManaCostPaid(counters);
        return true;
    }

    // ---- Gigadrowse

    /**
     * Whether the chain would reach a goal on the AI's next turn if no blue mana were open: the reason to tap the
     * opponent's lands now. The AI's own mana untaps, so what it spends on this turn's Gigadrowse is free.
     */
    public static boolean readyNextTurn(final Player ai) {
        final Card finisher = finisher(ai);
        return search(rituals(ai, finisher), ComputerUtilMana.getAvailableManaEstimate(ai) + storedMana(ai), 0,
                redNow(ai), goal(ai, finisher, dragonDamage(ai), opponentLife(ai)));
    }

    /** What Gigadrowse is for: tapping the blue sources that open the window. Null when it should stay in hand. */
    public static Card gigadrowseTarget(final Player ai) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        final Player turn = ph.getPlayerTurn();
        if (turn.isOpponentOf(ai) && ph.is(PhaseType.END_OF_TURN)) {
            final List<Card> blue = openBlueSources(ai);
            if (!blue.isEmpty() && readyNextTurn(ai)) {
                final List<Card> claimed = new ArrayList<>();
                claimed.add(blue.get(0));
                CLAIMED.put(ai, claimed); // a new Gigadrowse: its copies take the other sources
                return blue.get(0);
            }
            return null;
        }
        if (turn.isOpponentOf(ai) && ph.is(PhaseType.COMBAT_BEGIN) && facingLethalAttack(ai)) {
            Card best = null;
            for (final Card c : turn.getCreaturesInPlay()) {
                if (!c.isTapped() && !c.isSick() && (best == null || c.getNetPower() > best.getNetPower())) {
                    best = c;
                }
            }
            return best;
        }
        return null;
    }

    /** The sources the Gigadrowse being cast has chosen so far: the copies are made before any is on the stack. */
    private static final java.util.Map<Player, List<Card>> CLAIMED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The blue source for a copy of Gigadrowse: one that the original and the other copies don't tap yet. */
    public static Card gigadrowseCopyTarget(final Player ai) {
        final List<Card> claimed = CLAIMED.computeIfAbsent(ai, p -> new ArrayList<>());
        for (final Card c : openBlueSources(ai)) {
            if (!claimed.contains(c)) {
                claimed.add(c);
                return c;
            }
        }
        return null;
    }

    /** How many copies of Gigadrowse: one per blue source after the first at their end of turn, none otherwise. */
    public static int gigadrowseCopies(final Player ai) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (ph.getPlayerTurn().isOpponentOf(ai) && ph.is(PhaseType.END_OF_TURN)) {
            return Math.max(0, openBlueSources(ai).size() - 1);
        }
        return 0;
    }

    /** Whether the opponent's untapped creatures, less as many as the AI can block, kill it. */
    private static boolean facingLethalAttack(final Player ai) {
        int blockers = 0;
        for (final Card c : ai.getCreaturesInPlay()) {
            if (!c.isTapped()) {
                blockers++;
            }
        }
        final List<Integer> powers = new ArrayList<>();
        for (final Player opp : ai.getOpponents()) {
            for (final Card c : opp.getCreaturesInPlay()) {
                if (!c.isTapped() && !c.isSick()) {
                    powers.add(c.getNetPower());
                }
            }
        }
        powers.sort(Collections.reverseOrder());
        int total = 0;
        for (int i = blockers; i < powers.size(); i++) {
            total += powers.get(i);
        }
        return total >= ai.getLife();
    }

    // ---- the cantrips

    /** Cheap library-digging spells in hand: one more spell for the count, at the price of a dragon taken into the hand. */
    static List<Card> cantrips(final Player ai) {
        final List<Card> out = new ArrayList<>();
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            final SpellAbility sa = c.getFirstSpellAbility();
            if (!c.isPermanent() && c.getCMC() >= 1 && c.getCMC() <= 2 && sa != null && sa.isSpell()
                    && sa.getApi() == ApiType.Dig) {
                out.add(c);
            }
        }
        out.sort((a, b) -> Integer.compare(a.getCMC(), b.getCMC()));
        return out;
    }

    private static int blueSources(final Player ai) {
        int n = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            for (final SpellAbility ma : c.getManaAbilities()) {
                if (ma.getManaPart() != null && ma.getManaPart().canProduce("U", ma) && !c.isTapped()) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    /**
     * The fewest cantrips, cast before the rituals, that reach a goal; -1 if there is none. A cantrip counts as one more
     * spell, costs its mana and, to be safe, takes the best dragon of the library into the hand.
     */
    static int cantripsNeeded(final Player ai) {
        if (!windowOpen(ai)) {
            return -1;
        }
        final Card finisher = finisher(ai);
        final List<Ritual> rituals = rituals(ai, finisher);
        final List<Card> cantrips = cantrips(ai);
        final List<Integer> dragons = dragonDamage(ai);
        final int mana = manaNow(ai), life = opponentLife(ai);
        int cost = 0;
        for (int n = 0; n <= Math.min(cantrips.size(), blueSources(ai)); n++) {
            if (n > 0) {
                cost += cantrips.get(n - 1).getCMC();
            }
            if (n > dragons.size() || mana < cost) {
                break;
            }
            if (search(rituals, mana - cost, stormNow(ai) + n, redNow(ai),
                    goal(ai, finisher, dragons.subList(n, dragons.size()), life))) {
                return n;
            }
        }
        return -1;
    }

    /** Whether the cantrip must be cast now, in the first main phase, before the rituals. */
    public static boolean castCantripFirst(final Player ai, final SpellAbility sa) {
        return cantrips(ai).contains(sa.getHostCard()) && cantripsNeeded(ai) > 0;
    }

    /**
     * On the AI's own turn, with a chain that reaches a goal: whether paying for this spell (a counterspell in response)
     * would leave the chain short, so that the AI lets the other spell resolve.
     */
    public static boolean spellBreaksChain(final Player ai, final SpellAbility sa) {
        if (!ai.getGame().getPhaseHandler().isPlayerTurn(ai) || !planActive(ai)) {
            return false;
        }
        final Card finisher = finisher(ai);
        final int cost = sa.getHostCard().getCMC();
        return !search(rituals(ai, finisher), manaNow(ai) - cost, stormNow(ai) + 1, redNow(ai),
                goal(ai, finisher, dragonDamage(ai), opponentLife(ai)));
    }

    // ---- what the AI holds back

    /**
     * While a chain reaches a goal, nothing else is cast with the mana: a spell that is neither part of the chain nor the
     * finisher nor a dragon of the hand would eat the mana the goal needs.
     */
    public static boolean reservedForCombo(final Player ai, final SpellAbility sa) {
        if (sa.isLandAbility() || sa.isManaAbility() || !windowOpen(ai)) {
            return false;
        }
        final Card host = sa.getHostCard();
        final Card finisher = finisher(ai);
        if (host.equals(finisher) || value(host, ai) > 0) {
            return false;
        }
        for (final Ritual r : rituals(ai, finisher)) {
            if (r.card.equals(host)) {
                return false;
            }
        }
        return cantripsNeeded(ai) >= 0 && !castCantripFirst(ai, sa);
    }

    /**
     * Whether the AI should keep this Storm finisher in hand: a kill is possible, but not with the mana and the storm
     * count it has now, or an opponent may hold a counterspell. Not when forced.
     */
    public static boolean holdFinisher(final Player ai, final SpellAbility sa) {
        final Card host = sa.getHostCard();
        if (!host.hasKeyword(Keyword.STORM) || !host.equals(finisher(ai))) {
            return false;
        }
        if (forced(ai)) {
            return false;
        }
        final List<Integer> dragons = dragonDamage(ai);
        final List<Dragon> hand = handDragons(ai);
        final int life = opponentLife(ai), board = boardDamage(ai);
        if (dragons.isEmpty() || damage(dragons, dragons.size()) + afford(hand, Integer.MAX_VALUE) + board < life) {
            return false; // no kill in the library: cast it for the best creature, as before
        }
        final int left = Math.max(0, manaNow(ai) - host.getCMC());
        return damage(dragons, stormNow(ai) + 1) + afford(hand, left) + board < life || !windowOpen(ai);
    }
}
