package forge.ai.ability;

import forge.ai.*;
import forge.card.MagicColor;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.card.CardLists;
import forge.game.card.CardPredicates;
import forge.game.combat.CombatUtil;
import forge.game.cost.Cost;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

public class ChooseColorAi extends SpellAbilityAi {

    @Override
    protected AiAbilityDecision canPlay(final Player ai, final SpellAbility sa) {
        if ("ColorTrick".equals(sa.getParam("AILogic"))) {
            return colorTrick(ai, sa) ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        return super.canPlay(ai, sa);
    }

    /** "Becomes the color of your choice" (Tidal Visionary, Rainbow Crow): dodge a color-based spell, or evade a blocker. */
    private static boolean colorTrick(final Player ai, final SpellAbility sa) {
        final SpellAbility animate = sa.findSubAbilityByType(ApiType.Animate);
        final Card threatened = ColorTricks.threatenedByColor(ai);
        if (animate == null) {
            return false;
        }
        if (!animate.usesTargeting()) {
            if (threatened == null || !threatened.equals(sa.getHostCard())) {
                return false;
            }
            String color = ColorTricks.dodgeColor(ai, threatened, null);
            if (color != null) {
                ColorTricks.remember(sa.getHostCard(), color);
            }
            return color != null;
        }
        animate.resetTargets();
        if (threatened != null && animate.canTarget(threatened)) {
            String color = ColorTricks.dodgeColor(ai, threatened, null);
            if (color != null) {
                animate.getTargets().add(threatened);
                ColorTricks.remember(sa.getHostCard(), color);
                return true;
            }
        }
        final ColorTricks.Trick trick = ColorTricks.evasion(ai, null);
        if (trick != null && animate.canTarget(trick.creature())) {
            animate.getTargets().add(trick.creature());
            ColorTricks.remember(sa.getHostCard(), trick.color());
            return true;
        }
        return false;
    }

    @Override
    protected AiAbilityDecision checkApiLogic(Player ai, SpellAbility sa) {
        final Game game = ai.getGame();
        final String sourceName = ComputerUtilAbility.getAbilitySourceName(sa);
        final PhaseHandler ph = game.getPhaseHandler();

        if (!sa.hasParam("AILogic")) {
            return new AiAbilityDecision(0, AiPlayDecision.MissingLogic);
        }
        final String logic = sa.getParam("AILogic");

        if ("Nykthos, Shrine to Nyx".equals(sourceName)) {
            if (SpecialCardAi.NykthosShrineToNyx.consider(ai, sa)) {
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            }
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        if ("Oona, Queen of the Fae".equals(sourceName)) {
            if (ph.isPlayerTurn(ai) || ph.getPhase().isBefore(PhaseType.COMBAT_DECLARE_ATTACKERS)) {
                return new AiAbilityDecision(0, AiPlayDecision.AnotherTime);
            }
            ComputerUtilCost.setMaxXValue(sa, ai, false);
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }

        if ("Addle".equals(sourceName)) {
            // TODO Why is this not in the AI logic?
            // Why are we specifying the weakest opponent?
            if (!ph.getPhase().isBefore(PhaseType.COMBAT_DECLARE_ATTACKERS) && !ai.getWeakestOpponent().getCardsIn(ZoneType.Hand).isEmpty()) {
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            } else {
                return new AiAbilityDecision(0, AiPlayDecision.AnotherTime);
            }
        }

        if (logic.equals("SweepColor")) {
            // Root Greevil: destroy all [cards] of the chosen color, the color that costs the opponent the most
            String color = ComputerUtilCard.bestColorToSweep(ai, sa);
            if (color == null) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            ColorTricks.remember(sa.getHostCard(), color);
            // the sub-ability reads the color (ChosenColor) when the AI checks it
            sa.getHostCard().setChosenColors(java.util.List.of(color));
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }

        if (logic.equals("ExcessOpponentCreatures")) {
            // Searing Rays: each player takes damage for their creatures of the color; worth it for a clear excess
            String color = ComputerUtilCard.colorWithMostExcessOpponentCreatures(ai);
            if (color == null) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            byte mask = MagicColor.fromName(color);
            Player opp = ai.getWeakestOpponent();
            int theirs = CardLists.count(opp.getCreaturesInPlay(), CardPredicates.isColor(mask));
            int ours = CardLists.count(ai.getCreaturesInPlay(), CardPredicates.isColor(mask));
            boolean lethal = theirs >= opp.getLife() && ours < ai.getLife();
            return theirs - ours >= 2 || lethal ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        if (logic.equals("BounceColor")) {
            // e.g. Dromar, the Banisher: worth it only if some color sends back more of theirs than of ours
            return ComputerUtilCard.bestColorToBounce(ai) != null ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        if (logic.equals("BlockersColor")) {
            // e.g. Zombie Boa: name a blocker's color before attacking, when there is one to name
            Card host = sa.getHostCard();
            boolean beforeAttack = ph.is(PhaseType.MAIN1, ai) && CombatUtil.canAttack(host);
            if (!beforeAttack || ComputerUtilCard.getPossibleBlockers(host, ai.getWeakestOpponent()).isEmpty()) {
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }

        if (logic.equals("MostExcessOpponentControls")) {
            for (byte color : MagicColor.WUBRG) {
                CardCollectionView ailist = ai.getColoredCardsInPlay(color);
                CardCollectionView opplist = ai.getStrongestOpponent().getColoredCardsInPlay(color);

                int excess = ComputerUtilCard.evaluatePermanentList(opplist) - ComputerUtilCard.evaluatePermanentList(ailist);
                if (excess > 4) {
                    return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
                }
            }
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        } else if (logic.equals("MostProminentInComputerDeck")) {
            if ("Astral Cornucopia".equals(sourceName)) {
                // activate in Main 2 hoping that the extra mana surplus will make a difference
                // if there are some nonland permanents in hand
                CardCollectionView permanents = CardLists.filter(ai.getCardsIn(ZoneType.Hand), 
                        CardPredicates.NONLAND_PERMANENTS);

                if (!permanents.isEmpty() && ph.is(PhaseType.MAIN2, ai)) {
                    return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
                } else {
                    return new AiAbilityDecision(0, AiPlayDecision.WaitForMain2);
                }
            }
        } else if (logic.equals("HighestDevotionToColor")) {
            // currently only works more or less reliably in Main2 to cast own spells
            if (!ph.is(PhaseType.MAIN2, ai)) {
                return new AiAbilityDecision(0, AiPlayDecision.WaitForMain2);
            }
        }

        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }

    @Override
    protected boolean willPayCosts(final Player payer, final SpellAbility sa, final Cost cost, final Card source) {
        // Root Greevil sacrifices itself: worth it when the sweep takes at least a 3-mana card's worth (40 + 15 per mana)
        if ("SweepColor".equals(sa.getParam("AILogic")) && ComputerUtilCost.isSacrificeSelfCost(cost) && source.isCreature()
                && AiProfileUtil.getBoolProperty(payer, AiProps.SAC_SELF_FOR_GOOD_SWEEP)
                && ComputerUtilCard.sweepColorScore(payer, sa).getRight() >= 40 + 15 * 3) {
            return true;
        }
        return super.willPayCosts(payer, sa, cost, source);
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player ai, SpellAbility sa, boolean mandatory) {
        if (mandatory) {
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }
        return canPlay(ai, sa);
    }

}
