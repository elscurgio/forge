package forge.ai.ability;

import forge.ai.AiAbilityDecision;
import forge.ai.AiAttackController;
import forge.ai.SpellAbilityAi;
import forge.game.combat.CombatUtil;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.PlayerActionConfirmMode;
import forge.game.spellability.SpellAbility;

import java.util.Map;

public class SkipPhaseAi extends SpellAbilityAi {
    @Override
    protected AiAbilityDecision canPlay(Player aiPlayer, SpellAbility sa) {
        return targetPlayer(aiPlayer, sa, false);
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player aiPlayer, SpellAbility sa, boolean mandatory) {
        return targetPlayer(aiPlayer, sa, mandatory);
    }

    @Override
    public boolean confirmAction(Player player, SpellAbility sa, PlayerActionConfirmMode mode, String message, Map<String, Object> params) {
        return true;
    }
    
    /** "Skips their next ... this turn": the phase is still to come in the opponent's turn, and a combat would matter. */
    private static boolean skipsAPhaseToCome(Player ai, Player opp, SpellAbility sa) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        final PhaseType skipped = PhaseType.smartValueOf(sa.getParam("Phase"));
        if (!ph.isPlayerTurn(opp) || skipped == null || !ph.getPhase().isBefore(skipped)) {
            return false;
        }
        return skipped != PhaseType.COMBAT_BEGIN || opp.getCreaturesInPlay().anyMatch(c -> CombatUtil.canAttack(c, ai));
    }

    private AiAbilityDecision targetPlayer(Player ai, SpellAbility sa, boolean mandatory) {
        if (sa.usesTargeting()) {
            final Player opp = AiAttackController.choosePreferredDefenderPlayer(ai);
            sa.resetTargets();
            if (sa.canTarget(opp)) {
                if (!mandatory && "NextThisTurn".equals(sa.getParam("Duration")) && !skipsAPhaseToCome(ai, opp, sa)) {
                    // Moment of Silence: only on the opponent's turn, before a combat they could fight
                    return new AiAbilityDecision(0, forge.ai.AiPlayDecision.CantPlayAi);
                }
                sa.getTargets().add(opp);
            }
            else if (mandatory && sa.canTarget(ai)) {
                sa.getTargets().add(ai); 
            }
            else {
                return new AiAbilityDecision(0, forge.ai.AiPlayDecision.CantPlayAi);
            }
        }
        return new AiAbilityDecision(100, forge.ai.AiPlayDecision.WillPlay);
    }
}
