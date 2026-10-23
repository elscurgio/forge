package forge.ai;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import forge.card.MagicColor;
import forge.card.mana.ManaCost;
import forge.card.mana.ManaCostShard;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardLists;
import forge.game.card.CardPredicates;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * Mana fixing with "target land becomes [basic type]" (Dream Thrush, Kavu Recluse, AILogic$ LandTypeFix): in its main
 * phase, when a spell in hand misses one color that the total mana would cover, turn one of the AI's lands with a
 * color to spare into the basic type of the missing color.
 */
public final class LandTypeFix {
    private LandTypeFix() { }

    /** A planned fix: the land to change and its new basic type. */
    public record Fix(Card land, String type) { }

    private static final Map<Card, String> PLANNED = new ConcurrentHashMap<>();

    public static void remember(Card host, String type) {
        PLANNED.put(host, type);
    }

    public static String takePlanned(Card host) {
        return PLANNED.remove(host);
    }

    /** The fix that lets a spell in hand be cast, among the allowed basic types; null when none does. */
    public static Fix plan(final Player ai, final Collection<String> allowedTypes, final Card host) {
        if (!ai.getGame().getPhaseHandler().isPlayerTurn(ai) || !ai.getGame().getPhaseHandler().is(PhaseType.MAIN1)
                && !ai.getGame().getPhaseHandler().is(PhaseType.MAIN2)) {
            return null;
        }
        final CardCollection lands = CardLists.filter(ai.getLandsInPlay(), CardPredicates.UNTAPPED);
        for (Card spellCard : ai.getCardsIn(ZoneType.Hand)) {
            SpellAbility spell = spellCard.getFirstSpellAbility();
            if (spellCard.isLand() || spell == null || spell.getPayCosts().getTotalMana() == null) {
                continue;
            }
            spell.setActivatingPlayer(ai);
            ManaCost cost = spell.getPayCosts().getTotalMana();
            if (cost.getCMC() > lands.size() || ComputerUtilMana.canPayManaCost(spell, ai, 0, false)) {
                continue;
            }
            for (byte color : MagicColor.WUBRG) {
                String type = MagicColor.Constant.BASIC_LANDS.get(indexOf(color));
                int need = cost.getShardCount(ManaCostShard.valueOf(color));
                if (need == 0 || !allowedTypes.contains(type) || producers(lands, color) >= need) {
                    continue;
                }
                // a land whose colors the spell doesn't need, or has to spare
                for (Card land : lands) {
                    if (land.equals(host) || land.getType().hasSubtype(type) || !spareLand(land, lands, cost)) {
                        continue;
                    }
                    return new Fix(land, type);
                }
            }
        }
        return null;
    }

    private static int indexOf(byte color) {
        for (int i = 0; i < MagicColor.WUBRG.length; i++) {
            if (MagicColor.WUBRG[i] == color) {
                return i;
            }
        }
        return 0;
    }

    private static int producers(CardCollection lands, byte color) {
        return CardLists.count(lands, l -> ComputerUtilMana.getAIPlayableMana(l).stream()
                .anyMatch(m -> m.canProduce(MagicColor.toShortString(color))));
    }

    /** Whether the cost can lose this land's colors: each color it makes is unneeded or produced beyond the need. */
    private static boolean spareLand(Card land, CardCollection lands, ManaCost cost) {
        for (byte color : MagicColor.WUBRG) {
            boolean makes = ComputerUtilMana.getAIPlayableMana(land).stream().anyMatch(m -> m.canProduce(MagicColor.toShortString(color)));
            if (makes && producers(lands, color) <= cost.getShardCount(ManaCostShard.valueOf(color))) {
                return false;
            }
        }
        return true;
    }
}
