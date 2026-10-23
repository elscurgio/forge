package forge.ai.ability;

import com.google.common.collect.Iterables;
import forge.ai.*;
import forge.card.CardType;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.*;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.PlayerPredicates;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.Aggregates;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ChooseTypeAi extends SpellAbilityAi {
    @Override
    protected AiAbilityDecision canPlay(Player aiPlayer, SpellAbility sa) {
        String aiLogic = sa.getParamOrDefault("AILogic", "");

        if (aiLogic.isEmpty()) {
            return new AiAbilityDecision(0, AiPlayDecision.MissingLogic);
        } else if ("MostProminentComputerControls".equals(aiLogic)) {
            if (ComputerUtilAbility.getAbilitySourceName(sa).equals("Mirror Entity Avatar")) {
                if (doMirrorEntityLogic(aiPlayer, sa)) {
                    return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
                } else {
                    return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
                }
            }


            if (!chooseType(sa, aiPlayer.getCardsIn(ZoneType.Battlefield)).isEmpty()) {
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            } else {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        } else if ("MostProminentComputerControlsOrOwns".equals(aiLogic)) {
            return !chooseType(sa, aiPlayer.getCardsIn(ZoneType.Hand, ZoneType.Battlefield)).isEmpty()
                    ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        } else if ("MostProminentOppControls".equals(aiLogic)) {
            return !chooseType(sa, aiPlayer.getOpponents().getCardsIn(ZoneType.Battlefield)).isEmpty()
                    ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        } else if ("LandTypeFix".equals(aiLogic)) {
            // Dream Thrush: target land becomes the basic type of your choice, to cast a spell missing a color
            final SpellAbility animate = sa.findSubAbilityByType(ApiType.Animate);
            final LandTypeFix.Fix fix = animate == null ? null : LandTypeFix.plan(aiPlayer, CardType.getBasicTypes(), sa.getHostCard());
            if (fix == null || !animate.canTarget(fix.land())) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            animate.resetTargets();
            animate.getTargets().add(fix.land());
            sa.getHostCard().setChosenType(fix.type());
            LandTypeFix.remember(sa.getHostCard(), fix.type());
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        } else if ("ShareTypeForSweep".equals(aiLogic)) {
            return shareTypeForSweep(aiPlayer, sa) ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        } else if ("SweepOpponentType".equals(aiLogic)) {
            // Tsabo's Decree: an instant, best on the opponent's turn
            if (aiPlayer.getGame().getPhaseHandler().isPlayerTurn(aiPlayer)) {
                return new AiAbilityDecision(0, AiPlayDecision.AnotherTime);
            }
            String type = bestOpponentCreatureType(aiPlayer, CardType.getAllCreatureTypes());
            if (type == null) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            CardCollection opp = aiPlayer.getOpponents().getCreaturesInPlay();
            CardCollection swept = CardLists.filter(opp, c -> c.getType().hasCreatureType(type));
            boolean takesTheBest = swept.contains(ComputerUtilCard.getBestCreatureAI(opp));
            // the sub-abilities read the type (Creature.ChosenType) when the AI checks them
            sa.getHostCard().setChosenType(type);
            return swept.size() >= 2 || takesTheBest
                    ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        return doTriggerNoCost(aiPlayer, sa, false);
    }

    /**
     * AILogic$ ShareTypeForSweep (Unnatural Selection: target creature becomes the chosen type). When the AI holds a
     * spell that destroys a creature type (AILogic$ SweepOpponentType, Tsabo's Decree) and has the mana for both, give
     * that type to the opponent's best creature that lacks it, so the sweep takes it too.
     */
    private static boolean shareTypeForSweep(final Player ai, final SpellAbility sa) {
        Card sweep = null;
        for (Card c : ai.getCardsIn(ZoneType.Hand)) {
            for (SpellAbility s : c.getSpells()) {
                if ("SweepOpponentType".equals(s.getParam("AILogic"))) {
                    sweep = c;
                }
            }
        }
        final String type = bestOpponentCreatureType(ai, CardType.getAllCreatureTypes());
        final SpellAbility animate = sa.findSubAbilityByType(ApiType.Animate);
        if (sweep == null || type == null || animate == null
                || ComputerUtilMana.getAvailableManaEstimate(ai, false) < sweep.getCMC() + sa.getPayCosts().getTotalMana().getCMC()) {
            return false;
        }
        CardCollection others = CardLists.filter(CardLists.getTargetableCards(ai.getOpponents().getCreaturesInPlay(), animate),
                c -> !c.getType().hasCreatureType(type));
        Card best = ComputerUtilCard.getBestCreatureAI(others);
        if (best == null) {
            return false;
        }
        sa.getHostCard().setChosenType(type);
        animate.resetTargets();
        animate.getTargets().add(best);
        return true;
    }

    /**
     * For "destroy all creatures of the chosen type" (AILogic$ SweepOpponentType): the type worth the most among the
     * opponents' creatures on the battlefield; null when they have none.
     */
    public static String bestOpponentCreatureType(Player ai, Collection<String> validTypes) {
        Map<String, Integer> value = new HashMap<>();
        for (Card c : ai.getOpponents().getCreaturesInPlay()) {
            for (String type : c.getType().getCreatureTypes()) {
                if (validTypes.contains(type)) {
                    value.merge(type, ComputerUtilCard.evaluateCreature(c), Integer::sum);
                }
            }
        }
        return value.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    private boolean doMirrorEntityLogic(Player aiPlayer, SpellAbility sa) {
        if (AiCardMemory.isRememberedCard(aiPlayer, sa.getHostCard(), AiCardMemory.MemorySet.ANIMATED_THIS_TURN)) {
            return false;
        }
        if (!aiPlayer.getGame().getPhaseHandler().is(PhaseType.MAIN1, aiPlayer)) {
            return false;
        }
        
        String chosenType = chooseType(sa, aiPlayer.getCardsIn(ZoneType.Battlefield));
        if (chosenType.isEmpty()) {
            return false;
        }

        int maxX = ComputerUtilMana.determineLeftoverMana(sa, aiPlayer, false);
        int avgPower = 0;
        
        // predict the opposition
        CardCollection oppCreatures = CardLists.filter(aiPlayer.getOpponents().getCreaturesInPlay(), CardPredicates.UNTAPPED);
        int maxOppPower = 0;
        int maxOppToughness = 0;
        int oppUsefulCreatures = 0;
        
        for (Card oppCre : oppCreatures) {
            if (ComputerUtilCard.isUselessCreature(aiPlayer, oppCre)) {
                continue;
            }
            if (oppCre.getNetPower() > maxOppPower) {
                maxOppPower = oppCre.getNetPower();
            }
            if (oppCre.getNetToughness() > maxOppToughness) {
                maxOppToughness = oppCre.getNetToughness();
            }
            oppUsefulCreatures++;
        }

        if (maxX > 1) {
            CardCollection cre = CardLists.filter(aiPlayer.getCardsIn(ZoneType.Battlefield),
                    CardPredicates.isType(chosenType), CardPredicates.UNTAPPED);
            if (!cre.isEmpty()) {
                for (Card c: cre) {
                    avgPower += c.getNetPower();
                }
                avgPower /= cre.size();
                
                boolean overpower = cre.size() > oppUsefulCreatures;
                if (!overpower) {
                    maxX = Math.max(0, maxX - 3); // conserve some mana unless the board position looks overpowering
                }

                if (maxX > avgPower && maxX > maxOppPower && maxX >= maxOppToughness) {
                    sa.setXManaCostPaid(maxX);
                    AiCardMemory.rememberCard(aiPlayer, sa.getHostCard(), AiCardMemory.MemorySet.ANIMATED_THIS_TURN);
                    return true;
                }
            }
        }
        
        return false;
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player ai, SpellAbility sa, boolean mandatory) {
        boolean isCurse = sa.isCurse();

        if (sa.usesTargeting()) {
            final List<Player> oppList = ai.getOpponents().filter(PlayerPredicates.isTargetableBy(sa));
            final List<Player> alliesList = ai.getAllies().filter(PlayerPredicates.isTargetableBy(sa));

            sa.resetTargets();

            if (isCurse) {
                if (!oppList.isEmpty()) {
                    sa.getTargets().add(Iterables.getFirst(oppList, null));
                } else if (mandatory) {
                    if (!alliesList.isEmpty()) {
                        sa.getTargets().add(Iterables.getFirst(alliesList, null));
                    } else if (ai.canBeTargetedBy(sa)) {
                        sa.getTargets().add(ai);
                    }
                }
            } else {
                if (ai.canBeTargetedBy(sa)) {
                    sa.getTargets().add(ai);
                } else {
                    if (!alliesList.isEmpty()) {
                        sa.getTargets().add(Iterables.getFirst(alliesList, null));
                    } else if (!oppList.isEmpty() && mandatory) {
                        sa.getTargets().add(Iterables.getFirst(oppList, null));
                    }
                }
            }

            if (!sa.isTargetNumberValid()) {
                return new AiAbilityDecision(0, AiPlayDecision.TargetingFailed);
            }
        } else {
            for (final Player p : AbilityUtils.getDefinedPlayers(sa.getHostCard(), sa.getParam("Defined"), sa)) {
                if (p.isOpponentOf(ai) && !mandatory && !isCurse) {
                    return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
                }
            }
        }
        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }

    private String chooseType(SpellAbility sa, CardCollectionView cards) {
        Set<String> valid = new HashSet<>();

        if (sa.getSubAbility() != null && sa.getSubAbility().getApi() == ApiType.PumpAll
                && sa.getSubAbility().isCurse() && sa.getSubAbility().hasParam("NumDef")) {
            final SpellAbility pumpSa = sa.getSubAbility();
            final int defense = AbilityUtils.calculateAmount(sa.getHostCard(), pumpSa.getParam("NumDef"), pumpSa);
            for (Card c : cards) {
                if (c.isCreature() && c.getNetToughness() <= -defense) {
                    valid.addAll(c.getType().getCreatureTypes());
                }
            }
        } else {
            valid.addAll(CardType.getAllCreatureTypes());
        }

        String chosenType = ComputerUtilCard.getMostProminentType(cards, valid);
        if (chosenType.isEmpty()) {
            // Account for the situation when only changelings are on the battlefield
            boolean allChangeling = false;
            for (Card c : cards) {
                if (c.isCreature() && c.hasKeyword(Keyword.CHANGELING)) {
                    chosenType = Aggregates.random(valid); // just choose a random type for changelings
                    allChangeling = true;
                    break;
                }
            }

            if (!allChangeling) {
                // Still empty, probably no creatures on board
                return "";
            }
        }

        return chosenType;
    }
}
