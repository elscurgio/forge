package forge.gamemodes.career;

import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Whole careers with a human who wins each match with a fixed probability and always enters the highest tier they are
 * invited to: the shipped ladder must lead such a player to a title, and a better player must get there in fewer events.
 */
public class CareerSimulationShould {
    private static int eventsToTitle(List<CareerEventTier> tiers, double winChance, long seed) {
        Random human = new Random(seed);
        CareerProgress progress = new CareerProgress();
        while (!progress.isChampion()) {
            CareerEventTier tier = tiers.get(0);
            for (CareerEventTier candidate : tiers) {
                if (progress.canEnter(candidate, tiers)) {
                    tier = candidate;
                }
            }
            progress.enter(tier, tiers);
            List<String> opponents = new ArrayList<>();
            for (int i = 1; i < tier.getPlayers(); i++) {
                opponents.add(tier.getName() + " deck " + i);
            }
            CareerEvent event = new CareerEvent(tier.getRounds(), tier.hasTop8(), opponents, human.nextLong());
            while (!event.isOver()) {
                event.reportHumanMatch(human.nextDouble() < winChance);
            }
            progress.finish(tier, tiers, event.getSwissWins(CareerEvent.HUMAN));
            if (Integer.valueOf(CareerEvent.HUMAN).equals(event.getChampion())) {
                progress.crown();
            }
            assertThat(progress.getEventsPlayed()).as("events for p=%s", winChance).isLessThan(5000);
        }
        return progress.getScore();
    }

    @Test
    public void bringAStrongPlayerToTheTitleFasterThanAnAverageOne() throws IOException {
        List<CareerEventTier> tiers = CareerEventTier.parse(Files.readAllLines(Paths.get("res/career/events.txt")));

        double strong = 0, average = 0;
        for (long seed = 0; seed < 40; seed++) {
            strong += eventsToTitle(tiers, 0.85, seed);
            average += eventsToTitle(tiers, 0.70, seed);
        }

        assertThat(strong / 40).isLessThan(average / 40);
    }
}
