package forge.ai;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import com.google.common.eventbus.Subscribe;

import forge.game.Game;
import forge.game.event.GameEvent;
import forge.game.event.GameEventPlayerPriority;
import forge.game.event.GameEventPriorityPassed;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.gui.control.AiReviewSession;

public class AiReviewSessionTest extends AITest {

    @Test
    public void reviewLogHasHandsAiReasoningAndComments() throws Exception {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        final Player opp = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        addCard("Forest", ai);
        addCard("Forest", ai);
        addCardToZone("Grizzly Bears", ai, ZoneType.Hand);
        addCardToZone("Giant Growth", ai, ZoneType.Hand);
        addCardToZone("Shock", opp, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(opp, 10);
        game.getAction().checkStateEffects(true);

        final AiReviewSession session = new AiReviewSession(game);
        final int[] stops = {0};
        game.subscribeToEvents(new Object() {
            @Subscribe
            public void receive(final GameEvent ev) {
                if (ev instanceof GameEventPlayerPriority) {
                    session.onPriority();
                } else if (ev instanceof GameEventPriorityPassed passed && session.onPriorityPassed(passed)) {
                    stops[0]++;
                    if (stops[0] == 1) {
                        AiReviewSession.submitComment("aurait dû garder Giant Growth");
                    }
                    session.onContinue(false);
                }
            }
        });

        playUntilPhase(game, PhaseType.END_OF_TURN);
        session.close();

        final File file = session.getFile();
        final String log = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        file.delete();

        AssertJUnit.assertTrue("the game should stop at least once", stops[0] > 0);
        AssertJUnit.assertTrue(log, log.contains(">>> PASSE"));
        AssertJUnit.assertTrue("both hands are written: " + log, log.contains("Giant Growth") && log.contains("Shock"));
        AssertJUnit.assertTrue("AI reasoning is written: " + log, log.contains("Raisonnement AI") && log.contains("Grizzly Bears"));
        AssertJUnit.assertTrue("comment is written: " + log, log.contains("### COMMENTAIRE: aurait dû garder Giant Growth"));
        AssertJUnit.assertTrue("the comment shows in the game log",
                game.getGameLog().getAllEntries().stream().anyMatch(e -> e.message().contains("aurait dû garder")));
        AssertJUnit.assertFalse("trace is off once the session is closed", AiDecisionTrace.isEnabled());
    }

    /** A human plays against the AI: no pause, and a comment goes to the file at once. */
    @Test
    public void playerSessionWritesCommentsRightAway() throws Exception {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        addCard("Forest", ai);
        addCardToZone("Grizzly Bears", ai, ZoneType.Hand);
        fillLibrary(ai, 10);
        fillLibrary(game.getPlayers().get(0), 10);
        game.getAction().checkStateEffects(true);

        final AiReviewSession session = AiReviewSession.watch(game);
        AiReviewSession.submitComment("je regarde l'AI");
        playUntilPhase(game, PhaseType.END_OF_TURN);
        session.close();

        final File file = session.getFile();
        final String log = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        file.delete();
        AssertJUnit.assertTrue("comment is written without Continuer: " + log, log.contains("### COMMENTAIRE: je regarde l'AI"));
        AssertJUnit.assertTrue("passes are logged: " + log, log.contains(">>> PASSE"));
    }
}
