package forge.ai.premodern;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.testng.SkipException;
import org.testng.annotations.Test;

/**
 * Triage tool, not a regular test: for each card name of the file given by -Dpremodern.probe, plays one round of
 * {@link #boardFor} with the card in the AI's hand, then another with the card already on the battlefield, and writes
 * what the AI cast or activated to -Dpremodern.probe.out. With -Dpremodern.probe.part=i/n it probes every n-th card from
 * the i-th, so several JVMs can share a list; -Dpremodern.probe.variant picks a {@link Variant}. Skipped without
 * -Dpremodern.probe.
 */
public class PremodernProbe extends PremodernAiTest {

    @Test
    public void probe() throws Exception {
        String cp = System.getProperty("premodern.probe.cp");
        if (cp != null) {
            // writes the test class path, to run the probe in several JVMs without Maven
            Files.writeString(Paths.get(cp), System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")));
            return;
        }
        String list = System.getProperty("premodern.probe");
        if (list == null) {
            throw new SkipException("set -Dpremodern.probe=<card list> to run");
        }
        Path out = Paths.get(System.getProperty("premodern.probe.out", "premodern-probe.tsv"));
        List<String> names = Files.readAllLines(Paths.get(list), StandardCharsets.UTF_8);
        String[] part = System.getProperty("premodern.probe.part", "0/1").split("/");
        int index = Integer.parseInt(part[0]), parts = Integer.parseInt(part[1]);
        Variant variant = Variant.valueOf(System.getProperty("premodern.probe.variant", "GENERIC"));
        ExecutorService pool = newPool();
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
            w.println("name\tscenario\tcast\tactivated\tresult\tlog");
            for (int i = index; i < names.size(); i += parts) {
                String name = names.get(i).trim();
                if (name.isEmpty()) {
                    continue;
                }
                for (boolean onBattlefield : new boolean[] {false, true}) {
                    Round[] round = new Round[1];
                    Future<?> f = pool.submit(() -> round[0] = variantRound(name, onBattlefield, variant));
                    String result = "ok";
                    try {
                        f.get(30, TimeUnit.SECONDS);
                    } catch (TimeoutException e) {
                        f.cancel(true);
                        result = "timeout";
                        pool.shutdownNow();
                        pool = newPool();
                    } catch (ExecutionException e) {
                        Throwable c = e.getCause();
                        result = "error " + c + (c.getStackTrace().length > 0 ? " at " + c.getStackTrace()[0] : "");
                    }
                    Round r = round[0] == null ? new Round() : round[0];
                    w.printf("%s\t%s\t%d\t%d\t%s\t%s%n", name, onBattlefield ? "battlefield" : "hand", r.cast, r.activated,
                            clean(result), clean(String.join(" | ", r.log)));
                    w.flush();
                }
            }
        }
    }

    private static String clean(String s) {
        return s.replaceAll("[\\t\\r\\n]+", " ");
    }

    private static ExecutorService newPool() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
    }
}
