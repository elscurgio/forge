package forge.ai;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import forge.card.MagicColor;
import forge.game.Game;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardLists;
import forge.game.card.CardPredicates;
import forge.game.combat.CombatUtil;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.staticability.StaticAbility;

/**
 * Color tricks for "becomes the color of your choice" and "becomes [color]" effects (Tidal Visionary, Rainbow Crow,
 * Metathran Transport, AILogic$ ColorTrick):
 * <ul>
 * <li>dodge: an opponent's spell on the stack targets the AI's creature only because of its color (Slay: a green
 * creature) - give the creature a color that makes the target illegal;</li>
 * <li>evade: before the AI attacks, give the opponent's best blocker the color its attacker can't be blocked by
 * (protection from that color, or "can't be blocked by blue creatures").</li>
 * </ul>
 */
public final class ColorTricks {
    private ColorTricks() { }

    /** A planned trick: the creature to recolor and its new color. */
    public record Trick(Card creature, String color) { }

    /** The color decided when the ability was put on the stack, read back when it resolves. */
    private static final Map<Card, String> PLANNED = new ConcurrentHashMap<>();

    public static void remember(Card host, String color) {
        PLANNED.put(host, color);
    }

    public static String takePlanned(Card host) {
        return PLANNED.remove(host);
    }

    /** The AI's creature an opponent's spell on top of the stack targets because of its color, or null. */
    public static Card threatenedByColor(final Player ai) {
        final Game game = ai.getGame();
        final SpellAbility top = game.getStack().isEmpty() ? null : game.getStack().peekAbility();
        if (top == null || !top.getActivatingPlayer().isOpponentOf(ai) || !top.usesTargeting()
                || !mentionsColor(top.getParamOrDefault("ValidTgts", ""))) {
            return null;
        }
        for (GameObject o : top.getTargets()) {
            if (o instanceof Card c && c.getController().equals(ai) && c.isCreature()) {
                return c;
            }
        }
        return null;
    }

    /** A color among the allowed ones (null: any of WUBRG) that the spell on top of the stack can't target. */
    public static String dodgeColor(final Player ai, final Card creature, final String allowed) {
        final SpellAbility top = ai.getGame().getStack().peekAbility();
        final String valid = top.getParamOrDefault("ValidTgts", "");
        for (byte color : MagicColor.WUBRG) {
            String name = MagicColor.toLongString(color);
            if ((allowed == null || allowed.equalsIgnoreCase(name)) && !anyOptionAllows(valid, name)) {
                return name;
            }
        }
        if (allowed != null && "Colorless".equalsIgnoreCase(allowed) && !anyOptionAllows(valid, "colorless")) {
            return "Colorless";
        }
        return null;
    }

    /**
     * Before the AI's attack: an opponent's untapped creature that could block one of the AI's attackers, and the color
     * (among the allowed ones, null: any) that would keep it from blocking.
     */
    public static Trick evasion(final Player ai, final String allowed) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (!ph.isPlayerTurn(ai) || !(ph.is(PhaseType.MAIN1) || ph.is(PhaseType.COMBAT_BEGIN))) {
            return null;
        }
        final Player opp = ai.getWeakestOpponent();
        for (Card attacker : CardLists.filter(ai.getCreaturesInPlay(), c -> CombatUtil.canAttack(c, opp))) {
            for (byte color : MagicColor.WUBRG) {
                String name = MagicColor.toLongString(color);
                if (allowed != null && !allowed.equalsIgnoreCase(name) || !unblockableBy(attacker, name)) {
                    continue;
                }
                CardCollection blockers = CardLists.filter(opp.getCreaturesInPlay(), CardPredicates.UNTAPPED,
                        b -> CombatUtil.canBlock(attacker, b) && !b.getColor().hasAnyColor(color));
                Card best = ComputerUtilCard.getBestCreatureAI(blockers);
                if (best != null) {
                    return new Trick(best, name);
                }
            }
        }
        return null;
    }

    private static boolean unblockableBy(final Card attacker, final String color) {
        if (attacker.hasKeyword("Protection from " + color.toLowerCase())) {
            return true;
        }
        for (StaticAbility st : attacker.getStaticAbilities()) {
            if ("CantBlockBy".equals(st.getParam("Mode")) && st.getParamOrDefault("ValidBlocker", "")
                    .matches("(?i).*Creature\\." + color + "\\b.*")) {
                return true;
            }
        }
        return false;
    }

    private static boolean mentionsColor(final String valid) {
        for (byte color : MagicColor.WUBRG) {
            if (valid.toLowerCase().contains(MagicColor.toLongString(color).toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    /** Whether some comma-separated option of a ValidTgts string accepts a creature of this color, other properties aside. */
    private static boolean anyOptionAllows(final String valid, final String color) {
        for (String option : valid.split(",")) {
            boolean ok = true;
            for (String part : option.split("[.+]")) {
                String p = part.toLowerCase();
                for (byte c : MagicColor.WUBRG) {
                    String name = MagicColor.toLongString(c).toLowerCase();
                    if (p.equals(name) && !color.equalsIgnoreCase(name)) {
                        ok = false;
                    } else if (p.equals("non" + name) && color.equalsIgnoreCase(name)) {
                        ok = false;
                    }
                }
            }
            if (ok) {
                return true;
            }
        }
        return false;
    }
}
