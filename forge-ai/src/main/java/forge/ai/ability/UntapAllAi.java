package forge.ai.ability;

import forge.ai.AiAbilityDecision;
import forge.ai.AiPlayDecision;
import forge.ai.ComputerUtilCard;
import forge.ai.SpellAbilityAi;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardLists;
import forge.game.card.CardPredicates;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AbilitySub;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

public class UntapAllAi extends SpellAbilityAi {
    @Override
    protected AiAbilityDecision canPlay(Player aiPlayer, SpellAbility sa) {
        final Card source = sa.getHostCard();
        if ("SwapTapped".equals(sa.getParam("AILogic"))) {
            return swapTapped(aiPlayer, sa);
        }

        final AbilitySub abSub = sa.getSubAbility();
        if (abSub != null) {
        	if (ApiType.AddPhase == abSub.getApi() 
        			&& source.getGame().getPhaseHandler().getPhase().isBefore(PhaseType.COMBAT_END)) {
        		return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        	}
            CardCollectionView list = CardLists.filter(aiPlayer.getGame().getCardsIn(ZoneType.Battlefield), CardPredicates.TAPPED);
            final String valid = sa.getParamOrDefault("ValidCards", "");
            list = CardLists.getValidCards(list, valid, source.getController(), source, sa);
            // don't untap if only opponent benefits
            if (list.anyMatch(CardPredicates.isControlledByAnyOf(aiPlayer.getYourTeam()))) {
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            } else {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        }
        return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
    }

    /**
     * AILogic$ SwapTapped (Breaking Wave: untap the tapped creatures, tap the untapped ones). At the beginning of the
     * opponent's combat it taps their attackers; before the AI's attack it taps their blockers and frees its own
     * tapped attackers. Only when the creatures it taps are worth more than the AI's own creatures it taps too.
     */
    private static AiAbilityDecision swapTapped(final Player ai, final SpellAbility sa) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (!ai.getGame().getStack().isEmpty()) {
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        final Player opp = ai.getWeakestOpponent();
        final CardCollection theirUntapped = CardLists.filter(opp.getCreaturesInPlay(), CardPredicates.UNTAPPED);
        final CardCollection ourUntapped = CardLists.filter(ai.getCreaturesInPlay(), CardPredicates.UNTAPPED);
        final boolean worthIt = !theirUntapped.isEmpty()
                && ComputerUtilCard.evaluateCreatureList(theirUntapped) > ComputerUtilCard.evaluateCreatureList(ourUntapped);
        boolean timing;
        if (ph.isPlayerTurn(opp)) {
            // tap their attackers before they attack
            timing = ph.is(PhaseType.COMBAT_BEGIN);
        } else {
            // free our tapped attackers and tap their blockers
            timing = ph.is(PhaseType.MAIN1) && CardLists.count(ai.getCreaturesInPlay(),
                    c -> c.isTapped() && !c.hasSickness()) > 0;
        }
        return timing && worthIt ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player aiPlayer, SpellAbility sa, boolean mandatory) {
        Card source = sa.getHostCard();

        if (sa.hasParam("ValidCards")) {
            String valid = sa.getParam("ValidCards");
            CardCollectionView list = CardLists.filter(aiPlayer.getGame().getCardsIn(ZoneType.Battlefield), CardPredicates.TAPPED);
            list = CardLists.getValidCards(list, valid, source.getController(), source, sa);
            return (mandatory || !list.isEmpty()) ? new AiAbilityDecision(100, AiPlayDecision.WillPlay) : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        return mandatory ? new AiAbilityDecision(100, AiPlayDecision.WillPlay) : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
    }
}
