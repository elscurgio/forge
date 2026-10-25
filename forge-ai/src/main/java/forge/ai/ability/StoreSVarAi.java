package forge.ai.ability;

import forge.ai.AiAbilityDecision;
import forge.ai.AiPlayDecision;
import forge.ai.ComputerUtilMana;
import forge.ai.SpellAbilityAi;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.cost.Cost;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.WrappedAbility;
import forge.util.collect.FCollectionView;
import org.apache.commons.lang3.StringUtils;

public class StoreSVarAi extends SpellAbilityAi {

    @Override
    protected AiAbilityDecision canPlay(Player ai, SpellAbility sa) {
        if (sa.usesTargeting()) {
            // Rhystic Lightning: the damage that follows hits this target, so aim it like a burn spell of that much
            for (SpellAbility sub = sa.getSubAbility(); sub != null; sub = sub.getSubAbility()) {
                if (sub.getApi() == ApiType.DealDamage && "Targeted".equals(sub.getParam("Defined")) && !sub.hasParam("AILogic")) {
                    final Card host = sa.getHostCard();
                    int dmg = AbilityUtils.calculateAmount(host, sub.getParam("NumDmg"), sub);
                    if (sa.hasParam("UnlessCost") && sa.hasParam("SVar") && StringUtils.isNumeric(sa.getParam("UnlessCost"))
                            && ComputerUtilMana.getAvailableManaEstimate(ai.getWeakestOpponent(), false) < Integer.parseInt(sa.getParam("UnlessCost"))) {
                        // the opponent can't pay: the stored value is the unpaid one (Rhystic Lightning deals 4)
                        final String svar = sa.getParam("SVar");
                        final String paid = host.getSVar(svar);
                        host.setSVar(svar, "Number$" + sa.getParam("Expression"));
                        dmg = AbilityUtils.calculateAmount(host, sub.getParam("NumDmg"), sub);
                        host.setSVar(svar, paid);
                    }
                    sa.resetTargets();
                    return DamageDealAi.chooseBurnTargets(ai, sa, dmg)
                            ? new AiAbilityDecision(100, AiPlayDecision.WillPlay) : new AiAbilityDecision(0, AiPlayDecision.TargetingFailed);
                }
            }
        }
        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player aiPlayer, SpellAbility sa, boolean mandatory) {
        if (sa instanceof WrappedAbility) {
            SpellAbility origSa = ((WrappedAbility)sa).getWrappedAbility();
            if (origSa.getHostCard().getName().equals("Maralen of the Mornsong Avatar")) {
                origSa.setXManaCostPaid(2);
            }
        }

        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }

    @Override
    public boolean willPayUnlessCost(Player payer, SpellAbility sa, Cost cost, boolean alreadyPaid, FCollectionView<Player> payers) {
        // Join Forces cards
        if (sa.hasParam("UnlessSwitched") && payers.size() > 1) {
            final Player p = sa.getActivatingPlayer();
            // not me or team mate
            if (!p.sameTeam(payer)) {
                return false;
            }
        }

        return super.willPayUnlessCost(payer, sa, cost, alreadyPaid, payers);
    }
}
