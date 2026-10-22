package forge.ai.ability;

import com.google.common.collect.Iterables;

import forge.ai.AiAbilityDecision;
import forge.ai.AiPlayDecision;
import forge.ai.AiPlayerPredicates;
import forge.ai.ComputerUtilCard;
import forge.ai.ComputerUtilCost;
import forge.ai.SpellAbilityAi;
import forge.game.Game;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardLists;
import forge.game.player.Player;
import forge.game.player.PlayerCollection;
import forge.game.player.PlayerPredicates;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

import java.util.Map;

public class ChoosePlayerAi extends SpellAbilityAi {
    @Override
    protected AiAbilityDecision canPlay(Player ai, SpellAbility sa) {
        if ("RedirectDamage".equals(sa.getParam("AILogic"))) {
            return redirectDamage(ai, sa) ? new AiAbilityDecision(100, AiPlayDecision.WillPlay)
                    : new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
        return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
    }

    /**
     * Captain's Maneuver: in response to an opponent's damage spell aimed at the AI or one of its creatures, protect
     * that target and send the damage to the opponent's best creature it kills, or else to the opponent. X is the
     * damage, as far as the AI's mana goes. Sets the targets of the spell and of its redirection effect.
     */
    private static boolean redirectDamage(final Player ai, final SpellAbility sa) {
        final Game game = ai.getGame();
        final SpellAbility top = game.getStack().isEmpty() ? null : game.getStack().peekAbility();
        if (top == null || !top.getActivatingPlayer().isOpponentOf(ai) || top.getApi() != ApiType.DealDamage) {
            return false;
        }
        GameEntity protect = null;
        for (GameObject o : top.getTargets()) {
            if (o.equals(ai) || o instanceof Card c && c.getController().equals(ai)) {
                protect = (GameEntity) o;
                break;
            }
        }
        final SpellAbility redirect = sa.findSubAbilityByType(ApiType.Effect);
        if (protect == null || redirect == null || !sa.canTarget(protect)) {
            return false;
        }
        final GameEntity saved = protect;
        final int damage = AbilityUtils.calculateAmount(top.getHostCard(), top.getParam("NumDmg"), top);
        final int x = Math.min(damage, ComputerUtilCost.setMaxXValue(sa, ai, false));
        if (x <= 0) {
            return false;
        }
        GameEntity destination = null;
        final Player opp = top.getActivatingPlayer();
        CardCollection killable = CardLists.filter(opp.getCreaturesInPlay(),
                c -> c.getNetToughness() <= x && redirect.canTarget(c) && !c.equals(saved));
        if (!killable.isEmpty()) {
            destination = ComputerUtilCard.getBestCreatureAI(killable);
        } else if (redirect.canTarget(opp)) {
            destination = opp;
        }
        if (destination == null) {
            return false;
        }
        sa.setXManaCostPaid(x);
        sa.resetTargets();
        sa.getTargets().add(saved);
        redirect.resetTargets();
        redirect.getTargets().add(destination);
        return true;
    }

    @Override
    public AiAbilityDecision chkDrawback(Player ai, SpellAbility sa) {
        return canPlay(ai, sa);
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player ai, SpellAbility sa, boolean mandatory) {
        return canPlay(ai, sa);
    }

    @Override
    public Player chooseSinglePlayer(Player ai, SpellAbility sa, Iterable<Player> choices, Map<String, Object> params) {
        Player chosen = null;
        if (sa.hasParam("Protect")) {
            chosen = new PlayerCollection(choices).min(PlayerPredicates.compareByLife());
        }
        else if ("Curse".equals(sa.getParam("AILogic"))) {
            PlayerCollection curseChoices = new PlayerCollection(choices).filter(PlayerPredicates.isOpponentOf(ai));
            if (!curseChoices.isEmpty()) {
                chosen = curseChoices.max(AiPlayerPredicates.compareByBoardPosition);
            }
            if (chosen == null) {
                chosen = Iterables.getFirst(choices, null);
                System.out.println("No good curse choices. Picking first available: " + chosen);
            }
        }
        else if ("Pump".equals(sa.getParam("AILogic"))) {
            chosen = Iterables.contains(choices, ai) ? ai : Iterables.getFirst(choices, null);
        }
        else if ("BestAllyBoardPosition".equals(sa.getParam("AILogic"))) {
            PlayerCollection prefChoices = new PlayerCollection(choices);
            prefChoices.removeAll(ai.getOpponents());
            if (!prefChoices.isEmpty()) {
                chosen = prefChoices.max(AiPlayerPredicates.compareByBoardPosition);
            }
            if (chosen == null) {
                chosen = Iterables.getFirst(choices, null);
                System.out.println("No good curse choices. Picking first available: " + chosen);
            }
        } else if ("MostCardsInHand".equals(sa.getParam("AILogic"))) {
            int cardsInHand = 0;
            for (final Player p : choices) {
                int hand = p.getCardsIn(ZoneType.Hand).size();
                if (hand >= cardsInHand) {
                    chosen = p;
                    cardsInHand = hand;
                }
            }
        } else if ("LeastCreatures".equals(sa.getParam("AILogic"))) {
            int creats = 50;
            for (final Player p : choices) {
                int curr = p.getCreaturesInPlay().size();
                if (curr <= creats) {
                    chosen = p;
                    creats = curr;
                }
            }
        } else {
            System.out.println("Default player choice logic.");
            chosen = Iterables.contains(choices, ai) ? ai : Iterables.getFirst(choices, null);
        }
        return chosen;
    }
}
