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

/**
 * Smoke tests for the Premodern cards that lost AI:RemoveDeck:All: on the board of {@link #boardFor}, the AI casts each
 * card of smoke-cast.txt from its hand, and uses each card of smoke-activate.txt from its battlefield. A card the AI
 * never plays (marked, or with an AI that refuses it) fails here. Some decisions are random, so a card gets three tries.
 */
public class PremodernSmokeTest extends PremodernAiTest {
    private static final int TRIES = 3;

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

    @Test(dataProvider = "cast")
    public void testAiCastsIt(String name) {
        List<String> logs = new ArrayList<>();
        for (int i = 0; i < TRIES; i++) {
            Round round = useRound(name, false);
            if (round.cast > 0) {
                return;
            }
            logs.add(String.join(" | ", round.log));
        }
        AssertJUnit.fail(name + " should be cast: " + logs);
    }

    @Test(dataProvider = "activate")
    public void testAiUsesIt(String name) {
        List<String> logs = new ArrayList<>();
        for (int i = 0; i < TRIES; i++) {
            Round round = useRound(name, true);
            if (round.activated > 0) {
                return;
            }
            logs.add(String.join(" | ", round.log));
        }
        AssertJUnit.fail(name + " should be used: " + logs);
    }
}
