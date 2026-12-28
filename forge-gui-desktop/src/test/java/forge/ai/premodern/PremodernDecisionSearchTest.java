package forge.ai.premodern;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;

public class PremodernDecisionSearchTest {
    private static final Action PASS = action("pass", Action.Kind.PASS);
    private static final Action LAND = action("land", Action.Kind.PLAY);
    private static final Action ATTACK = action("attack", Action.Kind.ATTACK);
    private static final Decision.Policy ABSTAIN = decision -> Optional.empty();
    private static final Decision.Policy HOLD = decision -> Optional.of(decision.select(PASS));

    @Test
    public void onlyForcedChoicesBypassAllChoicesSearch() {
        var issued = new AtomicReference<Simulator.Request>();
        var search = search(request -> {
            issued.set(request);
            return request.result(Map.of(PASS.key(), 2, LAND.key(), 1), 2, true);
        }, Simulator.Mode.ALL_CHOICES);
        var forced = decision(LAND);
        var only = search.choose(forced, false, 1);
        assertEquals(forced.resolve(only.selection()), LAND);
        assertEquals(only.reason(), DecisionSearch.Reason.FORCED);
        assertNull(issued.get());

        var ordinary = decision(LAND, PASS);
        var result = search.choose(ordinary, false, 13);
        assertEquals(ordinary.resolve(result.selection()), PASS);
        assertEquals(result.reason(), DecisionSearch.Reason.SEARCHED);
        assertEquals(issued.get().seed(), 13L);
        assertEquals(issued.get().successorBudget(), 32);
        assertEquals(issued.get().decision().options(), List.of(LAND, PASS));
    }

    @Test
    public void criticalOnlyRetainsASeparateSearchBudgetForCombat() {
        var issued = new AtomicReference<Simulator.Request>();
        var search = search(request -> {
            issued.set(request);
            return request.result(Map.of(PASS.key(), 1, ATTACK.key(), 3), 8, true);
        }, Simulator.Mode.CRITICAL_ONLY);
        var ordinary = decision(LAND, PASS);
        var quick = search.choose(ordinary, false, 1);
        assertEquals(ordinary.resolve(quick.selection()), PASS);
        assertEquals(quick.reason(), DecisionSearch.Reason.QUICK);
        assertNull(issued.get());

        var combat = decision(PASS, ATTACK);
        var deep = search.choose(combat, true, 1);
        assertEquals(combat.resolve(deep.selection()), ATTACK);
        assertEquals(deep.successors(), 8);
        assertEquals(issued.get().successorBudget(), 256);
    }

    @Test
    public void orderAndIncompleteScoresCannotChangeTheAuthorisedFallback() {
        var timeout = search(request -> {
            throw new DecisionSearch.TimedOut();
        }, Simulator.Mode.ALL_CHOICES);
        var partial = search(request -> request.result(Map.of(ATTACK.key(), 99), 1, false),
                Simulator.Mode.ALL_CHOICES);
        var tie = search(request -> request.result(Map.of(ATTACK.key(), 3, PASS.key(), 1, LAND.key(), 3), 3, true),
                Simulator.Mode.ALL_CHOICES);
        for (var position : List.of(decision(ATTACK, PASS, LAND), decision(LAND, PASS, ATTACK))) {
            var expired = timeout.choose(position, true, 1);
            var incomplete = partial.choose(position, true, 1);
            assertEquals(expired.reason(), DecisionSearch.Reason.TIMEOUT);
            assertEquals(incomplete.reason(), DecisionSearch.Reason.INCOMPLETE);
            assertEquals(position.resolve(expired.selection()), PASS);
            assertEquals(position.resolve(incomplete.selection()), PASS);
            assertEquals(position.resolve(tie.choose(position, true, 1).selection()), ATTACK);
        }
    }

    @Test
    public void roleChangesOnlyWithAProofOrAnImmediateWin() {
        var position = decision(PASS, ATTACK);
        var defense = Set.of(PASS.key());
        var heuristic = search(request -> request.result(Map.of(PASS.key(), -99, ATTACK.key(), 10), 2, true),
                Simulator.Mode.ALL_CHOICES);
        var provenLoss = search(request -> request.result(Map.of(PASS.key(), -99, ATTACK.key(), 10),
                Map.of(PASS.key(), Simulator.Proof.FORCED_LOSS), 2, true), Simulator.Mode.ALL_CHOICES);
        var provenWin = search(request -> request.result(Map.of(PASS.key(), 10, ATTACK.key(), -99),
                Map.of(ATTACK.key(), Simulator.Proof.FORCED_WIN), 2, true), Simulator.Mode.ALL_CHOICES);

        assertEquals(position.resolve(heuristic.choose(position, true, 1, defense).selection()), PASS);
        assertEquals(position.resolve(provenLoss.choose(position, true, 1, defense).selection()), ATTACK);
        assertEquals(position.resolve(provenWin.choose(position, true, 1, defense).selection()), ATTACK);
    }

    @Test
    public void secureWinOutranksSpeculationAndCertainLossDoesNotOutrankAChance() {
        var position = decision(PASS, ATTACK);
        var certain = search(request -> request.result(Map.of(PASS.key(), 1, ATTACK.key(), 99),
                Map.of(PASS.key(), Simulator.Proof.FORCED_WIN), 2, true), Simulator.Mode.ALL_CHOICES);
        var losing = search(request -> request.result(Map.of(PASS.key(), 99, ATTACK.key(), 1),
                Map.of(PASS.key(), Simulator.Proof.FORCED_LOSS), 2, true), Simulator.Mode.ALL_CHOICES);
        assertEquals(position.resolve(certain.choose(position, true, 1).selection()), PASS);
        assertEquals(position.resolve(losing.choose(position, true, 1).selection()), ATTACK);

        var request = new Simulator.Request(position, Simulator.Mode.ALL_CHOICES, 1, 2);
        assertThrows(IllegalArgumentException.class, () -> request.result(Map.of(PASS.key(), 99),
                Map.of(PASS.key(), Simulator.Proof.FORCED_WIN), 1, false));
    }

    @Test
    public void anEqualButForeignRequestCannotSupplyScores() {
        var search = search(request -> new Simulator.Request(request.decision(), request.mode(),
                request.seed(), request.successorBudget()).result(Map.of(ATTACK.key(), 3, PASS.key(), 1), 2, true),
                Simulator.Mode.ALL_CHOICES);
        assertThrows(IllegalArgumentException.class, () -> search.choose(decision(ATTACK, PASS), true, 1));
    }

    @Test
    public void watchdogKillsAStalledWorkerAndRestartsOnTheNextDecision() {
        var codec = new IsolatedProcessSimulator.Codec() {
            @Override
            public String encode(Simulator.Request request) {
                return Long.toString(request.seed());
            }

            @Override
            public IsolatedProcessSimulator.Reply decode(String payload) {
                int sequenceInWorker = Integer.parseInt(payload);
                return new IsolatedProcessSimulator.Reply(
                        Map.of(ATTACK.key(), sequenceInWorker, PASS.key(), 0), 1, true);
            }
        };
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        var command = List.of(java, "-cp", classpath, TestWorker.class.getName());
        var position = decision(ATTACK, PASS);
        try (var simulator = new IsolatedProcessSimulator(command, codec, Duration.ofSeconds(2))) {
            var request = new Simulator.Request(position, Simulator.Mode.ALL_CHOICES, 1, 2);
            assertEquals(simulator.evaluate(request).scoresFor(request).get(ATTACK.key()).intValue(), 1);
            assertEquals(simulator.evaluate(request).scoresFor(request).get(ATTACK.key()).intValue(), 2);

            var search = search(simulator, Simulator.Mode.ALL_CHOICES);
            var timeout = search.choose(position, true, 0);
            assertEquals(timeout.reason(), DecisionSearch.Reason.TIMEOUT);
            assertEquals(position.resolve(timeout.selection()), PASS);
            assertEquals(simulator.evaluate(request).scoresFor(request).get(ATTACK.key()).intValue(), 1);

            var firstBlock = action("block-a", Action.Kind.BLOCK);
            var secondBlock = action("block-b", Action.Kind.BLOCK);
            var mandatoryBlock = decision(secondBlock, firstBlock);
            Decision.Policy safety = current -> Optional.of(current.select(secondBlock));
            var blockSearch = new DecisionSearch(simulator, Simulator.Mode.ALL_CHOICES, 32, 256,
                    safety, ABSTAIN, ABSTAIN);
            var blockTimeout = blockSearch.choose(mandatoryBlock, true, 0);
            assertEquals(mandatoryBlock.resolve(blockTimeout.selection()), secondBlock);
            assertEquals(blockTimeout.publicTrace(mandatoryBlock).reason(), DecisionSearch.Reason.TIMEOUT);
            assertEquals(blockTimeout.publicTrace(mandatoryBlock).kind(), Action.Kind.BLOCK);
        }
    }

    public static final class TestWorker {
        public static void main(String[] args) throws Exception {
            var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            int sequenceInWorker = 0;
            String line;
            while ((line = input.readLine()) != null) {
                var fields = line.split("\\t", 2);
                if ("0".equals(fields[1])) {
                    Thread.sleep(60_000);
                }
                System.out.println(fields[0] + "\t" + ++sequenceInWorker);
                System.out.flush();
            }
        }
    }

    private static DecisionSearch search(Simulator simulator, Simulator.Mode mode) {
        return new DecisionSearch(simulator, mode, 32, 256, HOLD, ABSTAIN, ABSTAIN);
    }

    private static Action action(String key, Action.Kind kind) {
        return new Action(new Action.Key(key, 0), kind, List.of(), 0, List.of(), List.of());
    }

    private static Decision decision(Action... options) {
        var profile = new DeckProfile("test-search", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "Search test", List.of("TEST"), Map.of(), Map.of(), Map.of(), Map.of());
        var deck = new Registration(profile, Map.of("Plains", 60), Map.of("Island", 15), "b".repeat(64));
        var seat = SeatContext.Seat.FIRST;
        var context = new SeatContext(seat, deck, deck, 1, List.of());
        var totals = new AuthorizedView.Totals(20, 7, 53);
        return new Decision(new AuthorizedView(context, 1, 1, "MAIN1", seat, totals, totals, List.of()),
                List.of(options));
    }
}
