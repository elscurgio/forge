package forge.game;

import java.util.List;

import com.google.common.collect.Lists;

import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.deck.Deck;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;

import org.testng.annotations.Test;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * The Dominaria adventure plane plays Commander without the 21 commander damage loss.
 */
public class CommanderDamageRuleTest extends AITest {

    private Game createCommanderGame(boolean commanderDamageLoss) {
        List<RegisteredPlayer> players = Lists.newArrayList();
        Deck d1 = new Deck();
        players.add(new RegisteredPlayer(d1).setPlayer(new LobbyPlayerAi("p2", null)));
        players.add(new RegisteredPlayer(d1).setPlayer(new LobbyPlayerAi("p1", null)));
        GameRules rules = new GameRules(GameType.Constructed);
        rules.addAppliedVariant(GameType.Commander);
        rules.setCommanderDamageLoss(commanderDamageLoss);
        Match match = new Match(rules, players, "Test");
        Game game = new Game(players, rules, match);
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(1));
        game.getPhaseHandler().onStackResolved();
        return game;
    }

    private Player hitByCommander(Game game, int damage) {
        Player attacker = game.getPlayers().get(1);
        Player defender = game.getPlayers().get(0);
        Card commander = addCard("Squee, Goblin Nabob", attacker);
        defender.addCommanderDamage(commander, damage);
        return defender;
    }

    @Test
    public void commanderDamageLosesByDefault() {
        Game game = createCommanderGame(true);
        assertTrue(hitByCommander(game, 21).checkLoseCondition());
    }

    @Test
    public void commanderDamageIgnoredWhenDisabled() {
        Game game = createCommanderGame(false);
        assertFalse(hitByCommander(game, 21).checkLoseCondition());
    }

    @Test
    public void lifeLossStillLosesWhenDisabled() {
        Game game = createCommanderGame(false);
        Player defender = hitByCommander(game, 21);
        defender.setLife(0, null);
        assertTrue(defender.checkLoseCondition());
    }

    @Test
    public void defaultRulesKeepCommanderDamageLoss() {
        assertTrue(new GameRules(GameType.Commander).hasCommanderDamageLoss());
    }
}
