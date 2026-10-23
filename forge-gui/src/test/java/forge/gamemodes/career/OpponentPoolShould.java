package forge.gamemodes.career;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The shipped Invasion data: the bloc's precons for FNM, the historical tournament decks kept by the place they
 * finished in for PTQ (outside the top 4) and Pro Tour (the top 8), every card on a bloc printing.
 */
public class OpponentPoolShould {
    private CareerEditions invasion;

    @BeforeClass
    public void readInvasion() {
        invasion = CareerEditions.forBloc(Paths.get("res"), "Invasion Block");
    }

    private OpponentPool pool(String source) {
        return OpponentPool.load(Paths.get("res"), invasion, source);
    }

    @Test
    public void readTheBlocPreconsAsTheLowTierPool() {
        OpponentPool precons = pool(OpponentPool.PRECONS);

        assertThat(precons.getDecks()).hasSize(12);
        assertThat(precons.getDecks()).extracting(OpponentDeck::getName).contains("Domain", "Barrage", "Whirlpool");
        assertThat(precons.getDecks()).extracting(OpponentDeck::getSetCode).containsOnly("INV", "PLS", "APC");
    }

    @Test
    public void readTheHistoricalPoolsByPlace() {
        List<OpponentDeck> outsideTop4 = pool("tournament:5-").getDecks();
        List<OpponentDeck> top8 = pool("tournament:1-8").getDecks();

        assertThat(outsideTop4).hasSize(28).allMatch(deck -> deck.getPlace() >= 5);
        assertThat(top8).hasSize(40).allMatch(deck -> deck.getPlace() >= 1 && deck.getPlace() <= 8);
        assertThat(pool("tournament").getDecks()).hasSize(48);
    }

    @Test
    public void holdEveryHistoricalDeckOnce() {
        List<String> names = pool("tournament").getDecks().stream().map(OpponentDeck::getName).collect(Collectors.toList());

        assertThat(names).doesNotHaveDuplicates();
    }

    @Test
    public void putEveryCardOnABlocPrinting() {
        for (String source : new String[] {OpponentPool.PRECONS, "tournament"}) {
            for (OpponentDeck deck : pool(source).getDecks()) {
                for (String line : deck.getMain()) {
                    assertThat(line).as(deck.getName()).matches(".*\\|(INV|PLS|APC)(\\|\\d+)?");
                }
                for (String line : deck.getSideboard()) {
                    assertThat(line).as(deck.getName()).matches(".*\\|(INV|PLS|APC)(\\|\\d+)?");
                }
            }
        }
    }

    @Test
    public void giveHistoricalDecksAFullMainDeckAndTheirSideboard() {
        OpponentDeck budde = pool("tournament:1-8").getDecks().stream()
                .filter(deck -> deck.getName().contains("Kai Budde")).findFirst().get();

        assertThat(budde.getEvent()).isEqualTo("GP London 2001");
        assertThat(budde.getPlace()).isEqualTo(1);
        assertThat(budde.countMain()).isEqualTo(60);
        assertThat(budde.countSideboard()).isEqualTo(15);
    }

    @Test
    public void useEveryDeckOnceBeforeRepeatingOneInAField() {
        List<OpponentDeck> field = pool("tournament:1-8").drawField(63, 1);

        Set<String> names = field.stream().map(OpponentDeck::getName).collect(Collectors.toSet());
        assertThat(field).hasSize(63);
        assertThat(names).hasSize(40);
    }

    @Test
    public void drawTheSameFieldFromTheSameSeed() {
        OpponentPool worlds = pool("tournament:1-8");

        assertThat(worlds.drawField(63, 5)).extracting(OpponentDeck::getName)
                .isEqualTo(worlds.drawField(63, 5).stream().map(OpponentDeck::getName).collect(Collectors.toList()));
    }
}
