package forge.ai.ability;

import forge.ai.*;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardLists;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

public class ChooseNumberAi extends SpellAbilityAi {

    @Override
    protected AiAbilityDecision checkApiLogic(Player aiPlayer, SpellAbility sa) {
        String aiLogic = sa.getParamOrDefault("AILogic", "");

        if (aiLogic.isEmpty()) {
            return new AiAbilityDecision(0, AiPlayDecision.MissingLogic);
        } else if (aiLogic.equals("SweepManaValue")) {
            int number = bestManaValueToSweep(aiPlayer, sa);
            if (number < 0) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            CardCollection opp = sweptBy(aiPlayer, sa, number, true), own = sweptBy(aiPlayer, sa, number, false);
            CardCollection oppAll = sweptBy(aiPlayer, sa, -1, true);
            boolean bestGoes = !opp.isEmpty() && value(ComputerUtilCard.getBestAI(oppAll)) <= value(ComputerUtilCard.getBestAI(opp));
            if (opp.size() - own.size() < 2 && !bestGoes) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            // the sub-abilities read the number (Count$ChosenNumber) when the AI checks them
            sa.getHostCard().setChosenNumber(number);
        } else if (aiLogic.equals("LowestLoseLife")) {
            // Goblin Game: a finisher, when the opponent is low and the AI can outbid them with life to spare
            int opp = aiPlayer.getWeakestOpponent().getLife();
            if (opp > 8 || aiPlayer.getLife() - 4 < opp) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        } else if (aiLogic.equals("SweepCreatures")) {
            int maxChoiceLimit = AbilityUtils.calculateAmount(sa.getHostCard(), sa.getParam("Max"), sa);
            int ownCreatureCount = aiPlayer.getCreaturesInPlay().size();
            int oppMaxCreatureCount = 0;
            Player refOpp = null;
            for (Player opp : aiPlayer.getOpponents()) {
                int oppCreatureCount = Math.max(oppMaxCreatureCount, opp.getCreaturesInPlay().size());
                if (oppCreatureCount > oppMaxCreatureCount) {
                    oppMaxCreatureCount = oppCreatureCount;
                    refOpp = opp;
                }
            }

            if (refOpp == null) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }

            int evalAI = ComputerUtilCard.evaluateCreatureList(aiPlayer.getCreaturesInPlay());
            int evalOpp = ComputerUtilCard.evaluateCreatureList(refOpp.getCreaturesInPlay());

            if (aiPlayer.getLifeLostLastTurn() + aiPlayer.getLifeLostThisTurn() == 0 && evalAI > evalOpp) {
                // we're not pressured and our stuff seems better, don't do it yet
                return new AiAbilityDecision(0, AiPlayDecision.AnotherTime);
            }

            if (ownCreatureCount > oppMaxCreatureCount + 2 || ownCreatureCount < Math.min(oppMaxCreatureCount, maxChoiceLimit)) {
                // we have more creatures than the opponent, or we have less than the opponent but more than the max choice limit
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            } else {
                // we have less creatures than the opponent and less than the max choice limit
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        }

        if (sa.usesTargeting()) {
            sa.resetTargets();
            Player opp = AiAttackController.choosePreferredDefenderPlayer(aiPlayer);
            if (sa.canTarget(opp)) {
                sa.getTargets().add(opp);
            } else {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        }
        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }

    /**
     * For "destroy all [cards] with mana value N" (Void, AILogic$ SweepManaValue): the N that destroys the most opponent
     * value over the AI's own, from the permanents on the battlefield only; -1 when no number comes out ahead.
     */
    public static int bestManaValueToSweep(Player ai, SpellAbility sa) {
        int best = -1, bestScore = 0;
        for (Card c : sweptBy(ai, sa, -1, true)) {
            int number = c.getCMC();
            int score = totalValue(sweptBy(ai, sa, number, true)) - totalValue(sweptBy(ai, sa, number, false));
            if (score > bestScore) {
                bestScore = score;
                best = number;
            }
        }
        return best;
    }

    /** The permanents the sweep would destroy for this number (any number when -1), the opponents' or the AI's. */
    private static CardCollection sweptBy(Player ai, SpellAbility sa, int number, boolean opponents) {
        SpellAbility destroy = sa.findSubAbilityByType(ApiType.DestroyAll);
        String valid = destroy == null ? "Creature" : destroy.getParam("ValidCards").replace(".cmcEQX", "");
        CardCollectionView pool = opponents ? ai.getOpponents().getCardsIn(ZoneType.Battlefield) : ai.getCardsIn(ZoneType.Battlefield);
        CardCollection cards = CardLists.getValidCards(pool, valid.split(","), ai, sa.getHostCard(), sa);
        if (number >= 0) {
            cards = CardLists.filter(cards, c -> c.getCMC() == number);
        }
        return cards;
    }

    private static int totalValue(CardCollection cards) {
        int total = 0;
        for (Card c : cards) {
            total += value(c);
        }
        return total;
    }

    private static int value(Card c) {
        return c == null ? 0 : c.isCreature() ? ComputerUtilCard.evaluateCreature(c) : 40 + 15 * c.getCMC();
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player ai, SpellAbility sa, boolean mandatory) {
        if (mandatory) {
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }
        return canPlay(ai, sa);
    }
}
