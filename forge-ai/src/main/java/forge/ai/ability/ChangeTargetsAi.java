package forge.ai.ability;

import forge.ai.*;
import forge.card.mana.ManaCost;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import forge.game.Game;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.GameObjectPredicates;
import forge.game.card.Card;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.TargetChoices;

public class ChangeTargetsAi extends SpellAbilityAi {

    /*
     * (non-Javadoc)
     * 
     * @see forge.ai.SpellAbilityAi#checkApiLogic(forge.game.player.Player,
     * forge.game.spellability.SpellAbility)
     */
    @Override
    protected AiAbilityDecision checkApiLogic(Player ai, SpellAbility sa) {
        final Game game = sa.getHostCard().getGame();
        final SpellAbility topSa = game.getStack().isEmpty() ? null
                : ComputerUtilAbility.getTopSpellAbilityOnStack(game, sa);

        if ("Self".equals(sa.getParam("DefinedMagnet"))) {
            return doSpellMagnet(sa, topSa, ai);
        }

        // Deflection, Misdirection, Rebound: send an opponent's spell that hurts us somewhere else
        if (topSa != null && sa.usesTargeting() && sa.canTarget(topSa) && threatensUs(ai, topSa)) {
            Predicate<GameObject> filter = sa.hasParam("TargetRestriction")
                    ? GameObjectPredicates.restriction(sa.getParam("TargetRestriction").split(","), ai,
                            topSa.getTargetCard() != null ? topSa.getTargetCard() : sa.getHostCard(), sa) : null;
            if (chooseRedirectTarget(ai, topSa, filter) != null) {
                sa.resetTargets();
                sa.getTargets().add(topSa);
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            }
        }

        // The AI can't otherwise play this ability, but should at least not
        // miss mandatory activations (e.g. triggers).
        if (sa.isMandatory()) {
            return new AiAbilityDecision(50, AiPlayDecision.MandatoryPlay);
        }
        return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
    }

    /** An opponent's single-target spell aimed at the AI or one of its permanents, that would hurt it. */
    private static boolean threatensUs(Player ai, SpellAbility topSa) {
        if (topSa.getActivatingPlayer() == null || !topSa.getActivatingPlayer().isOpponentOf(ai)
                || !topSa.usesTargeting() || topSa.getTargets().size() != 1) {
            return false;
        }
        GameObject target = topSa.getTargets().getFirstTargetedCard() != null
                ? topSa.getTargets().getFirstTargetedCard() : topSa.getTargets().getFirstTargetedPlayer();
        if (target instanceof Player p) {
            return p.equals(ai) && ComputerUtil.predictDamageFromSpell(topSa, ai) > 0;
        }
        return target instanceof Card c && c.getController().equals(ai)
                && ComputerUtil.predictThreatenedObjects(ai, null, true).contains(c);
    }

    /**
     * A new target for {@code tgtSa}, legal and allowed by {@code filter}: for a spell that was aimed at the AI's side,
     * the opponent (for damage to a player) or the opponent's best creature; for one aimed at the opponent's side, the
     * AI's best creature. Null if there is none.
     */
    public static GameObject chooseRedirectTarget(Player ai, SpellAbility tgtSa, Predicate<GameObject> filter) {
        if (tgtSa.getTargetRestrictions() == null) {
            return null;
        }
        final Card oldCard = tgtSa.getTargets().getFirstTargetedCard();
        final Player oldPlayer = tgtSa.getTargets().getFirstTargetedPlayer();
        final boolean wasOurs = oldCard != null ? oldCard.getController().equals(ai) : ai.equals(oldPlayer);
        final List<Card> cards = new ArrayList<>();
        final List<Player> players = new ArrayList<>();
        for (GameEntity e : tgtSa.getTargetRestrictions().getAllCandidates(tgtSa)) {
            if (e == oldCard || e == oldPlayer || !tgtSa.canTarget(e) || filter != null && !filter.test(e)) {
                continue;
            }
            Player side = e instanceof Card c ? c.getController() : (Player) e;
            if (wasOurs == side.isOpponentOf(ai)) {
                if (e instanceof Card c) {
                    cards.add(c);
                } else {
                    players.add((Player) e);
                }
            }
        }
        if (wasOurs && !players.isEmpty()) {
            return players.get(0);
        }
        if (!cards.isEmpty()) {
            return ComputerUtilCard.getBestAI(cards);
        }
        return players.isEmpty() ? null : players.get(0);
    }

    private AiAbilityDecision doSpellMagnet(SpellAbility sa, SpellAbility topSa, Player aiPlayer) {
        // For cards like Spellskite that retarget spells to itself
        if (topSa == null) {
            // nothing on stack, so nothing to target
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        final TargetChoices topTargets = topSa.getTargets();
        final Card topHost = topSa.getHostCard();

        if (!sa.getTargets().isEmpty() && sa.isTrigger()) {
            // something was already chosen before (e.g. in response to a trigger - Mizzium Meddler), so just proceed
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }

        if (!topSa.usesTargeting() || topTargets.getTargetCards().contains(sa.getHostCard())) {
            // if this does not target at all or already targets host, no need to redirect it again
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        for (Card tgt : topTargets.getTargetCards()) {
            if (ComputerUtilAbility.getAbilitySourceName(sa).equals(tgt.getName()) && tgt.getController().equals(aiPlayer)) {
                // We are already targeting at least one card with the same name (e.g. in presence of 2+ Spellskites),
                // no need to retarget again to another one
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        }

        if (topHost != null && !topHost.getController().isOpponentOf(aiPlayer)) {
            // make sure not to redirect our own abilities
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        if (!topSa.canTarget(sa.getHostCard())) {
            // don't try targeting it if we can't legally target the host card with it in the first place
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        if (!sa.canTarget(topSa)) {
            // don't try retargeting a spell that the current card can't legally retarget (e.g. Muck Drubb + Lightning Bolt to the face)
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        if (sa.getPayCosts().getCostMana() != null && sa.getPayCosts().getCostMana().getMana().hasPhyrexian()) {
            ManaCost manaCost = sa.getPayCosts().getCostMana().getMana();
            int payDamage = manaCost.getPhyrexianCount() * 2;
            // e.g. Spellskite or a creature receiving its ability that requires Phyrexian mana P/U
            int potentialDmg = ComputerUtil.predictDamageFromSpell(topSa, aiPlayer);
            ManaCost normalizedMana = manaCost.getNormalizedMana();
            boolean canPay = ComputerUtilMana.canPayManaCost(new ManaCostBeingPaid(normalizedMana), sa, aiPlayer, false);
            if (potentialDmg != -1 && potentialDmg <= payDamage && !canPay
                    && topTargets.contains(aiPlayer)) {
                // do not pay Phyrexian mana if the spell is a damaging one but it deals less damage or the same damage as we'll pay life
                return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
            }
        }

        Card firstCard = topTargets.getFirstTargetedCard();
        // if we're not the target don't intervene unless we can steal a buff
        if (firstCard != null && !aiPlayer.equals(firstCard.getController()) && !topHost.getController().equals(firstCard.getController()) && !topHost.getController().getAllies().contains(firstCard.getController())) {
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        Player firstPlayer = topTargets.getFirstTargetedPlayer();
        if (firstPlayer != null && !aiPlayer.equals(firstPlayer)) {
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }

        sa.resetTargets();
        sa.getTargets().add(topSa);
        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }
}
