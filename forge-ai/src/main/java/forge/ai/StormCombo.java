package forge.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import forge.game.Game;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.Trigger;
import forge.game.zone.ZoneType;

/**
 * Storm finishers (Dragonstorm): the AI builds the storm count with mana rituals only when the whole chain ends in a
 * kill, and holds the finisher until the copies it will make are enough. Reads the AI's own hand and library and the
 * public state only.
 *
 * <p>The kill is counted in dragons that deal damage when they enter (Bogardan Hellkite: 5): each resolution of the
 * finisher puts one of them onto the battlefield.
 */
public final class StormCombo {
    private StormCombo() { }

    /** A ritual in hand: what it costs and the mana it adds. */
    private record Ritual(Card card, int cost, int gain) { }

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

    /** Damage of each dragon in the AI's library that deals damage as it enters, biggest first. */
    static List<Integer> dragonDamage(final Player ai) {
        final List<Integer> out = new ArrayList<>();
        for (final Card c : ai.getCardsIn(ZoneType.Library)) {
            final int d = enterDamage(c);
            if (d > 0) {
                out.add(d);
            }
        }
        out.sort(Collections.reverseOrder());
        return out;
    }

    /** The dragon of the list that deals the most damage as it enters, or null if none deals any. */
    public static Card bestDamageDragon(final Iterable<Card> list) {
        Card best = null;
        int damage = 0;
        for (final Card c : list) {
            final int d = enterDamage(c);
            if (d > damage) {
                best = c;
                damage = d;
            }
        }
        return best;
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

    /** Whether some order of the remaining rituals ends with mana for the finisher and enough copies to kill. */
    private static boolean search(final List<Ritual> left, final int mana, final int storm, final int finisherCost,
            final List<Integer> dragons, final int life, final boolean red) {
        if (red && mana >= finisherCost && damage(dragons, storm + 1) >= life) {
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
            if (search(rest, mana - r.cost + r.gain, storm + 1, finisherCost, dragons, life, true)) {
                return true;
            }
        }
        return false;
    }

    /** Whether an opponent has an untapped source of blue mana: the AI can't know it is not a counterspell. */
    static boolean opponentHasOpenBlue(final Player ai) {
        for (final Player opp : ai.getOpponents()) {
            for (final Card c : opp.getCardsIn(ZoneType.Battlefield)) {
                if (c.isTapped()) {
                    continue;
                }
                for (final SpellAbility ma : c.getManaAbilities()) {
                    if (ma.getManaPart() != null && ma.getManaPart().canProduce("U", ma)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The plan B: in danger of dying or late in the game, the AI goes whatever the opponent may hold. */
    static boolean forced(final Player ai) {
        return ai.getTurn() >= 8 || ComputerUtil.aiLifeInDanger(ai, false, 0);
    }

    /** The chain may start: no open blue mana across the table, or no time to wait. */
    static boolean windowOpen(final Player ai) {
        return !opponentHasOpenBlue(ai) || forced(ai);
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
     * The fewest cantrips, cast before the rituals, that make a chain ending in a kill; -1 if there is none. A cantrip
     * counts as one more spell, costs its mana and, to be safe, takes the best dragon of the library into the hand.
     */
    static int cantripsNeeded(final Player ai) {
        final Card finisher = finisher(ai);
        if (finisher == null || !windowOpen(ai)) {
            return -1;
        }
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
            if (search(rituals, mana - cost, stormNow(ai) + n, finisher.getCMC(), dragons.subList(n, dragons.size()), life,
                    redNow(ai))) {
                return n;
            }
        }
        return -1;
    }

    /** Whether the cantrip must be cast now, in the first main phase, before the rituals. */
    public static boolean castCantripFirst(final Player ai, final SpellAbility sa) {
        return cantrips(ai).contains(sa.getHostCard()) && cantripsNeeded(ai) > 0;
    }

    private static int stormNow(final Player ai) {
        final Game game = ai.getGame();
        return game.getStack().getSpellsCastThisTurn().size();
    }

    /** Whether casting this ritual first can still lead to a kill with the finisher. */
    public static boolean ritualFeedsKill(final Player ai, final SpellAbility ritualSa) {
        final Card finisher = finisher(ai);
        if (finisher == null || !windowOpen(ai)) {
            return false;
        }
        final List<Integer> dragons = dragonDamage(ai);
        final int life = opponentLife(ai);
        final List<Ritual> all = rituals(ai, finisher);
        final int mana = manaNow(ai);
        for (int i = 0; i < all.size(); i++) {
            final Ritual r = all.get(i);
            if (!r.card.equals(ritualSa.getHostCard()) || mana < r.cost) {
                continue;
            }
            final List<Ritual> rest = new ArrayList<>(all);
            rest.remove(i);
            return search(rest, mana - r.cost + r.gain, stormNow(ai) + 1, finisher.getCMC(), dragons, life, true);
        }
        return false;
    }

    /** Whether the rituals in hand, the lands and the mana sources make a chain that ends in a kill now. */
    public static boolean planActive(final Player ai) {
        final Card finisher = finisher(ai);
        if (finisher == null || !windowOpen(ai)) {
            return false;
        }
        return search(rituals(ai, finisher), manaNow(ai), stormNow(ai), finisher.getCMC(),
                dragonDamage(ai), opponentLife(ai), redNow(ai));
    }

    /**
     * While a chain of rituals ends in a kill, nothing else is cast with the mana: a spell that is neither part of the
     * chain nor the finisher would eat the mana the finisher needs.
     */
    public static boolean reservedForCombo(final Player ai, final SpellAbility sa) {
        if (sa.isLandAbility() || sa.isManaAbility()) {
            return false;
        }
        final Card finisher = finisher(ai);
        if (finisher == null || !windowOpen(ai)) {
            return false;
        }
        final Card host = sa.getHostCard();
        if (host.equals(finisher)) {
            return false;
        }
        final List<Ritual> all = rituals(ai, finisher);
        for (final Ritual r : all) {
            if (r.card.equals(host)) {
                return false;
            }
        }
        return cantripsNeeded(ai) >= 0 && !castCantripFirst(ai, sa);
    }

    /**
     * Whether the AI should keep this Storm finisher in hand: a kill is possible with the library's dragons, but not with
     * the mana and the storm count it has now.
     */
    public static boolean holdFinisher(final Player ai, final SpellAbility sa) {
        final Card host = sa.getHostCard();
        if (!host.hasKeyword(Keyword.STORM) || !host.equals(finisher(ai))) {
            return false;
        }
        final List<Integer> dragons = dragonDamage(ai);
        final int life = opponentLife(ai);
        if (dragons.isEmpty() || damage(dragons, dragons.size()) < life) {
            return false; // no kill in the library: cast it for the best creature, as before
        }
        return damage(dragons, stormNow(ai) + 1) < life || !windowOpen(ai);
    }
}
