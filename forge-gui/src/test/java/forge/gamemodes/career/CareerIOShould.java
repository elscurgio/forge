package forge.gamemodes.career;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A career saved mid-event comes back as it was: same collection, same event state, and the same results from there,
 * including a match that was started and never reported.
 */
public class CareerIOShould {
    private CareerEditions invasion;
    private List<CareerEventTier> tiers;
    private Map<String, OpponentPool> pools;
    private File dir;

    @BeforeClass
    public void readInvasion() throws IOException {
        Path res = Paths.get("res");
        invasion = CareerEditions.forBloc(res, "Invasion Block");
        tiers = CareerEventTier.parse(Files.readAllLines(res.resolve("career").resolve("events.txt")));
        pools = new HashMap<>();
        for (CareerEventTier tier : tiers) {
            pools.computeIfAbsent(tier.getPool(), source -> OpponentPool.load(res, invasion, source));
        }
    }

    @BeforeMethod
    public void makeDir() throws IOException {
        dir = Files.createTempDirectory("career-io").toFile();
    }

    @AfterMethod
    public void removeDir() throws IOException {
        try (Stream<Path> files = Files.walk(dir.toPath())) {
            files.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }
    }

    private CareerRun run(CareerData data) {
        return new CareerRun(data, invasion, tiers, pools);
    }

    private CareerRun startedRun(long seed) {
        CareerRun run = run(CareerRun.newCareer("Saved", invasion, pools.get(OpponentPool.PRECONS).find("Domain"), seed));
        run.getData().getProgress().finish(tiers.get(0), tiers, 3);
        run.getData().getProgress().finish(tiers.get(1), tiers, 4);
        run.enter(tiers.get(2));
        run.startMatch();
        run.reportMatch(true);
        return run;
    }

    @Test
    public void deleteOnlyTheCareerAsked() throws IOException {
        CareerData kept = CareerRun.newCareer("Kept", invasion, pools.get(OpponentPool.PRECONS).find("Domain"), 1);
        CareerData deleted = CareerRun.newCareer("Deleted", invasion, pools.get(OpponentPool.PRECONS).find("Domain"), 2);
        CareerIO.save(dir, kept);
        CareerIO.save(dir, deleted);

        CareerIO.delete(dir, "Deleted");

        assertThat(CareerIO.list(dir)).containsExactly(CareerIO.getFile(dir, "Kept"));
    }

    @Test
    public void bringBackTheCareerItSaved() throws IOException {
        CareerRun run = startedRun(1);

        CareerIO.save(dir, run.getData());
        CareerData loaded = CareerIO.load(CareerIO.getFile(dir, "Saved"));

        assertThat(loaded.getName()).isEqualTo("Saved");
        assertThat(loaded.getBlocName()).isEqualTo("Invasion Block");
        assertThat(loaded.getCollection()).isEqualTo(run.getData().getCollection());
        assertThat(loaded.getDeckMain()).isEqualTo(run.getData().getDeckMain());
        assertThat(loaded.getBinderCards()).isEqualTo(run.getData().getBinderCards());
        assertThat(loaded.getProgress().getJokers()).isEqualTo(9);
        assertThat(loaded.getProgress().getHighestInvitation()).isEqualTo(2);
        assertThat(loaded.getRareChoice()).hasSize(3).isEqualTo(run.getData().getRareChoice());
        assertThat(loaded.getCurrentEvent().getTierName()).isEqualTo("Pro Tour");
        assertThat(loaded.getCurrentEvent().getEvent().getSwissWins(CareerEvent.HUMAN)).isEqualTo(1);
    }

    @Test
    public void carryOnExactlyAsTheUnsavedCareerWould() throws IOException {
        CareerRun original = startedRun(2);
        CareerIO.save(dir, original.getData());
        CareerRun reloaded = run(CareerIO.load(CareerIO.getFile(dir, "Saved")));

        while (original.getData().getCurrentEvent() != null) {
            assertThat(reloaded.getData().getRareChoice()).isEqualTo(original.getData().getRareChoice());
            if (!original.getData().getRareChoice().isEmpty()) {
                original.chooseRare(original.getData().getRareChoice().get(0));
                reloaded.chooseRare(reloaded.getData().getRareChoice().get(0));
            }
            assertThat(reloaded.getCurrentOpponent().getName()).isEqualTo(original.getCurrentOpponent().getName());
            original.reportMatch(true);
            reloaded.reportMatch(true);
        }
        assertThat(reloaded.getData().getCollection()).isEqualTo(original.getData().getCollection());
        assertThat(reloaded.getData().getBinderCards()).isEqualTo(original.getData().getBinderCards());
    }

    @Test
    public void loseAMatchThatWasStartedBeforeTheSave() throws IOException {
        CareerRun run = startedRun(3);
        run.chooseRare(run.getData().getRareChoice().get(0));
        run.startMatch();
        CareerIO.save(dir, run.getData());

        CareerRun reloaded = run(CareerIO.load(CareerIO.getFile(dir, "Saved")));
        reloaded.resolveAbandonedMatch();

        assertThat(reloaded.getData().getCurrentEvent().getEvent().getSwissLosses(CareerEvent.HUMAN)).isEqualTo(1);
    }

    @Test
    public void listSavedCareersByName() throws IOException {
        CareerRun first = startedRun(4);
        first.getData().setName("Beta");
        CareerIO.save(dir, first.getData());
        first.getData().setName("Alpha");
        CareerIO.save(dir, first.getData());

        assertThat(CareerIO.list(dir)).extracting(File::getName).containsExactly("Alpha.dat", "Beta.dat");
    }
}
