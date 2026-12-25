package forge.ai.premodern;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.testng.AssertJUnit;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import forge.game.Game;

/**
 * Smoke tests for the Premodern cards that lost AI:RemoveDeck:All: on the board of {@link #boardFor}, the AI casts (or
 * plays, for a land, or cycles) each card of smoke-cast.txt from its hand, and uses each card of smoke-activate.txt from its
 * battlefield. A card the AI never plays (marked, or with an AI that refuses it) fails here. Some decisions are random
 * and some cards need a fight, so a card gets a try on each variant of the board.
 */
public class PremodernSmokeTest extends PremodernAiTest {
    private static final Variant[] TRIES = {Variant.GENERIC, Variant.DEFENSE, Variant.ATTACK, Variant.GRAVEYARD, Variant.GENERIC};

    @DataProvider(name = "cast")
    public static Object[][] cast() {
        return rows("smoke-cast.txt");
    }

    @DataProvider(name = "activate")
    public static Object[][] activate() {
        return rows("smoke-activate.txt");
    }

    private static Object[][] rows(String resource) {
        List<Object[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                PremodernSmokeTest.class.getResourceAsStream(resource), StandardCharsets.UTF_8))) {
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    rows.add(new Object[] {line});
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return rows.toArray(new Object[0][]);
    }

    @Override
    protected Game boardFor(String name, boolean onBattlefield, Variant variant) {
        Game game = super.boardFor(name, onBattlefield, variant);
        if (!onBattlefield && variant == Variant.DEFENSE && "Fog Patch".equals(name)) {
            // Fog Patch needs a declare blockers step, so give the opponent a creature that must attack.
            addCard("Juggernaut", game.getPlayers().get(0)).setSickness(false);
        }
        return game;
    }

    @Test(dataProvider = "cast")
    public void testAiCastsIt(String name) {
        List<String> logs = new ArrayList<>();
        for (Variant variant : TRIES) {
            Round round = useRound(name, false, variant);
            // cycling counts: Brand is cycled when there is nothing to get back
            if (round.cast > 0 || round.played > 0 || round.activated > 0) {
                return;
            }
            logs.add(String.join(" | ", round.log));
        }
        AssertJUnit.fail(name + " should be cast: " + logs);
    }

    @Test(dataProvider = "activate")
    public void testAiUsesIt(String name) {
        List<String> logs = new ArrayList<>();
        for (Variant variant : TRIES) {
            Round round = useRound(name, true, variant);
            if (round.activated > 0) {
                return;
            }
            logs.add(String.join(" | ", round.log));
        }
        AssertJUnit.fail(name + " should be used: " + logs);
    }
}
