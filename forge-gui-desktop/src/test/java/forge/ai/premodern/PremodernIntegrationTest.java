package forge.ai.premodern;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Random;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.ai.PlayerControllerAi;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.observation.OpeningObservation;
import forge.ai.premodern.sideboard.PremodernSideboard;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.combat.Combat;
import forge.game.event.GameEventPlayerPriority;
import forge.game.event.GameEventSnapshotRestored;
import forge.game.event.GameEventSpellResolved;
import forge.game.phase.PhaseType;
import forge.game.player.DelayedReveal;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.HostedMatch;
import forge.gamemodes.match.premodern.JsonPremodernCatalog;
import forge.gamemodes.match.premodern.PremodernMatchPreparation;
import forge.item.PaperCard;
import forge.player.LobbyPlayerHuman;
import forge.util.MyRandom;

import static forge.ai.premodern.PremodernSideboardTest.fingerprint;
import static org.testng.Assert.*;

/** Real registrations and controllers. Supply the outcomes without starting unaudited game play. */
public class PremodernIntegrationTest extends AITest {
    private static final String WHITE = "mono-white-control";
    private static final String RED = "goblins";
    private JsonPremodernCatalog catalog;

    private JsonPremodernCatalog catalog() {
        if (catalog == null) {
            catalog = JsonPremodernCatalog.load();
        }
        return catalog;
    }

    private RegisteredPlayer ai(String id, String name) {
        return new RegisteredPlayer(catalog().referenceDeck(id)).setPlayer(new LobbyPlayerAi(name, Set.of()));
    }

    private HostedMatch prepare(String first, RegisteredPlayer one, String second, RegisteredPlayer two) {
        var prep = PremodernMatchPreparation.bind(first + "," + second, List.of(one, two), this::catalog);
        var host = new HostedMatch();
        var published = new ArrayList<Registration>();
        host.preparePremodernMatch(prep, registrations -> {
            assertNull(host.getMatch());
            assertEquals(registrations.stream().map(r -> r.profile().id()).toList(), List.of(first, second));
            published.addAll(registrations);
        });
        assertEquals(published.size(), 2);
        var lines = PremodernMatchPreparation.declarationLines(published);
        assertEquals(Collections.frequency(lines, "Main (60)"), 2);
        assertEquals(Collections.frequency(lines, "Sideboard (15)"), 2);
        assertEquals(Collections.frequency(lines, "Guide"), 2);
        assertEquals(published.get(0).sha256(), fingerprint(one.getDeck()));
        assertEquals(published.get(1).sha256(), fingerprint(two.getDeck()));
        return host;
    }

    private static Player player(Game game, RegisteredPlayer seat) {
        return game.getRegisteredPlayers().stream()
                .filter(p -> p.getRegisteredPlayer() == seat).findFirst().orElseThrow();
    }

    private static PlayerControllerAi controller(Game game, RegisteredPlayer seat) {
        return (PlayerControllerAi) player(game, seat).getController();
    }

    private static SeatContext context(Game game, RegisteredPlayer seat) {
        return controller(game, seat).getPremodernSeatContext().orElseThrow();
    }

    @Test
    public void libraryRevealsAreScopedToTheRecipientAndCurrentLibrary() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var recipient = player(game, white);
        var owner = player(game, red);
        var first = addCardToZone("Mountain", owner, ZoneType.Library);
        var second = addCardToZone("Mountain", owner, ZoneType.Library);
        var observing = controller(game, white);
        var other = controller(game, red);

        game.getAction().revealTo(new CardCollection(first), recipient);
        var temporary = observationView(observing);
        assertEquals(temporary.objects().get(0).face().orElseThrow().access(), AuthorizedView.Access.EFFECT);
        assertEquals(temporary.objects().get(0).libraryIndex(), OptionalInt.empty());
        assertTrue(observationView(other).objects().isEmpty());
        game.fireEvent(new GameEventSpellResolved(null, false, ""));
        assertTrue(observationView(observing).objects().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> observing.addPremodernHiddenObservations(temporary));

        observing.revealLibraryTop(new CardCollection(List.of(first, second)), owner, "");
        var known = observationView(observing).objects();
        assertEquals(known.stream().map(AuthorizedView.SeenObject::libraryIndex).toList(),
                List.of(OptionalInt.of(0), OptionalInt.of(1)));
        assertEquals(known.stream().map(card -> card.face().orElseThrow().name()).toList(),
                List.of("Mountain", "Mountain"));

        // A delayed search reveal must not acquire a position or erase prior tracked facts.
        observing.reveal(new DelayedReveal(List.of(first), ZoneType.Library, owner.getView()));
        var lookup = observationView(observing).objects();
        assertTrue(lookup.stream().anyMatch(card -> card.face().orElseThrow().access() == AuthorizedView.Access.EFFECT
                && card.libraryIndex().isEmpty()));
        game.fireEvent(new GameEventSpellResolved(null, false, ""));
        assertEquals(observationView(observing).objects(), known);
        recipient.shuffle(null);
        assertEquals(observationView(observing).objects(), known);
        owner.shuffle(null);
        assertTrue(observationView(observing).objects().isEmpty());
        assertTrue(observationView(other).objects().isEmpty());
    }

    @Test
    public void revealedHandCopiesAreScopedAndExpireWhenTheyLeave() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var recipient = player(game, white);
        var owner = player(game, red);
        var first = addCardToZone("Mountain", owner, ZoneType.Hand);
        var second = addCardToZone("Mountain", owner, ZoneType.Hand);
        var hidden = addCardToZone("Goblin Lackey", owner, ZoneType.Hand);
        var observing = controller(game, white);
        var other = controller(game, red);

        game.getAction().revealTo(first, recipient);
        observing.reveal(new DelayedReveal(List.of(second), ZoneType.Hand, owner.getView()));
        game.fireEvent(new GameEventPlayerPriority(owner.getView(), PhaseType.MAIN1, recipient.getView()));
        var known = observationView(observing).objects();
        assertEquals(known.size(), 2);
        assertEquals(known.get(0).zone(), AuthorizedView.Zone.HAND);
        assertEquals(known.get(0).controller(), Seat.SECOND);
        assertEquals(known.get(0).face().orElseThrow().access(), AuthorizedView.Access.REVEALED);
        assertEquals(known.stream().map(card -> card.face().orElseThrow().name()).toList(),
                List.of("Mountain", "Mountain"));
        assertTrue(observationView(other).objects().isEmpty());

        game.getAction().moveToGraveyard(hidden, null);
        assertEquals(observationView(observing).objects(), known);
        game.getAction().moveToGraveyard(first, null);
        addCardToZone("Mountain", owner, ZoneType.Hand);
        assertEquals(observationView(observing).objects(), List.of(known.get(0)));
        game.fireEvent(new GameEventSnapshotRestored(true));
        game.fireEvent(new GameEventSnapshotRestored(false));
        assertTrue(observationView(observing).objects().isEmpty());
    }

    @Test
    public void openingPriorityBindsLandAndPassAndRejectsTheNextWindow() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var player = player(game, white);
        var land = addCardToZone("Plains", player, ZoneType.Hand);
        addCardToZone("Plains", player, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, player);
        game.getPhaseHandler().setPriority(player);
        var openings = PremodernOpeningPriority.prepare(controller(game, white)).orElseThrow();
        var decision = openings.decision();
        assertEquals(decision.options().stream().map(option -> option.key().value()).toList(),
                List.of("Plains", "pass"));
        var play = decision.select(decision.options().get(0));
        assertSame(openings.revalidate(play).orElseThrow().land().orElseThrow().getHostCard(), land);
        var pass = decision.select(decision.options().get(1));
        assertEquals(openings.revalidate(pass).orElseThrow().kind(), Action.Kind.PASS);
        assertTrue(openings.revalidate(pass).orElseThrow().land().isEmpty());

        game.fireEvent(new GameEventPlayerPriority(player.getView(), PhaseType.MAIN1, player.getView()));
        assertTrue(openings.revalidate(play).isEmpty());
        assertTrue(openings.revalidate(pass).isEmpty());
        addCardToZone("Swords to Plowshares", player, ZoneType.Hand);
        assertTrue(PremodernOpeningPriority.prepare(controller(game, white)).isEmpty());
    }

    @Test
    public void combatDeclarationUsesForgeConstraintsAndRejectsAChangedWindow() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var player = player(game, white);
        var opponent = player(game, red);
        var creature = addCardToZone("Grizzly Bears", player, ZoneType.Battlefield);
        creature.setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, player, 5);
        var combat = new Combat(player);
        game.getPhaseHandler().setCombat(combat);
        var offered = PremodernCombatDecision.prepare(controller(game, white), combat).orElseThrow();
        assertEquals(offered.decision().options().stream().map(action -> action.key().value()).toList(),
                List.of("attack", "hold"));
        var attack = offered.decision().select(offered.decision().options().get(0));
        game.fireEvent(new GameEventPlayerPriority(player.getView(), PhaseType.COMBAT_DECLARE_ATTACKERS, player.getView()));
        assertFalse(offered.apply(attack));

        var next = PremodernCombatDecision.prepare(controller(game, white), combat).orElseThrow();
        assertTrue(next.apply(next.decision().select(next.decision().options().get(0))));
        assertTrue(combat.isAttacking(creature, opponent));
        assertTrue(PremodernCombatDecision.prepare(controller(game, white), combat).isEmpty());
    }

    private record PreparedOpening(Game game, Player player, Player opponent, Card actualLand,
                                   PremodernOpeningPriority opening) {}

    private PreparedOpening preparedOpening(boolean reverseHidden) {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var player = player(game, white);
        var opponent = player(game, red);
        var controller = controller(game, white);
        var seats = context(game, white);
        var actualLand = addCardToZone("Plains", player, ZoneType.Hand);
        addCardToZone("Plains", player, ZoneType.Hand);
        var ownEntries = new ArrayList<>(seats.own().main().entrySet());
        var otherEntries = new ArrayList<>(seats.opponent().main().entrySet());
        if (reverseHidden) {
            Collections.reverse(ownEntries);
            Collections.reverse(otherEntries);
        }
        for (var entry : ownEntries) {
            int count = entry.getValue() - (entry.getKey().equals("Plains") ? 2 : 0);
            for (int i = 0; i < count; i++) {
                addCardToZone(entry.getKey(), player, ZoneType.Library);
            }
        }
        int dealt = 0;
        for (var entry : otherEntries) {
            for (int i = 0; i < entry.getValue(); i++) {
                addCardToZone(entry.getKey(), opponent, dealt++ < 7 ? ZoneType.Hand : ZoneType.Library);
            }
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, player);
        game.getPhaseHandler().setPriority(player);

        var bound = PremodernOpeningPriority.prepare(controller).orElseThrow();
        return new PreparedOpening(game, player, opponent, actualLand, bound);
    }

    private record Replay(String revealed, String drawn, long rngCalls) {}

    @Test
    public void openingDecisionRunsThroughForgeWorkerBeforeARealLandIsApplied() throws Exception {
        var real = preparedOpening(false);
        var twin = preparedOpening(true);
        var decision = real.opening().decision();
        assertEquals(twin.opening().decision(), decision);
        Path home = Files.createTempDirectory("premodern-priority-worker");
        Random previous = MyRandom.getRandom();
        try (var worker = new PremodernOpeningSimulator(home, Duration.ofSeconds(100))) {
            Decision.Policy pass = current -> current.options().stream()
                    .filter(action -> action.kind() == Action.Kind.PASS).findFirst().map(current::select);
            var search = new DecisionSearch(worker, Simulator.Mode.ALL_CHOICES, 32, 256,
                    pass, current -> Optional.empty(), current -> Optional.empty());
            var result = search.choose(decision, false, 911);
            var twinResult = search.choose(twin.opening().decision(), false, 911);
            assertEquals(result.reason(), DecisionSearch.Reason.SEARCHED);
            assertEquals(twinResult.publicTrace(twin.opening().decision()), result.publicTrace(decision));
            assertEquals(twinResult.selection().key(), result.selection().key());
            assertEquals(twinResult.successors(), result.successors());
            assertEquals(result.successors(), 2);
            assertTrue(real.player().getLandsInPlay().isEmpty());
            assertEquals(real.player().getCardsIn(ZoneType.Hand).size(), 2);

            var play = real.opening().revalidate(result.selection()).orElseThrow().land().orElseThrow();
            assertSame(play.getHostCard(), real.actualLand());
            play.resolve();
            assertEquals(real.player().getLandsPlayedThisTurn(), 1);
            assertEquals(real.player().getLandsInPlay().size(), 1);
            assertEquals(real.player().getCardsIn(ZoneType.Hand).size(), 1);
            assertTrue(real.opening().revalidate(result.selection()).isEmpty());

            Replay baseline = replay(preparedOpening(false), worker, 0);
            assertEquals(replay(preparedOpening(false), worker, 1), baseline);
            assertEquals(replay(preparedOpening(false), worker, 3), baseline);
            validateLiveCombatWithWorker(worker);
        } finally {
            MyRandom.setRandom(previous);
            try (var paths = Files.walk(home)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private void validateLiveCombatWithWorker(PremodernOpeningSimulator worker) {
        var profile = new DeckProfile("combat-integration", 1, DeckProfile.Status.PILOT_CANDIDATE,
                "a".repeat(64), "Combat integration", List.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var registration = new Registration(profile, Map.of("Grizzly Bears", 4, "Hill Giant", 4, "Forest", 52),
                Map.of("Plains", 15), "b".repeat(64));
        var deck = new Deck("Combat integration");
        registration.main().forEach(deck.getMain()::add);
        registration.sideboard().forEach(deck.getOrCreate(DeckSection.Sideboard)::add);
        var white = new RegisteredPlayer(deck).setPlayer(new LobbyPlayerAi("Attacker", Set.of()));
        var red = new RegisteredPlayer(deck).setPlayer(new LobbyPlayerAi("Defender", Set.of()));
        var players = List.of(white, red);
        var rules = new GameRules(GameType.Constructed);
        var game = new Game(players, rules, Match.forPreparation(rules, players, "Premodern combat"));
        game.setAge(GameStage.Play);
        var own = player(game, white);
        var other = player(game, red);
        var seat = new SeatContext(Seat.FIRST, registration, registration, 1, List.of());
        var controller = controller(game, white);
        controller.attachPremodernSeatContext(seat,
                new PremodernSideboard(Seat.FIRST, registration, white, validated -> {}));
        var bear = addCardToZone("Grizzly Bears", own, ZoneType.Battlefield);
        var giant = addCardToZone("Hill Giant", other, ZoneType.Battlefield);
        bear.setSickness(false);
        giant.setSickness(false);
        own.setLife(3, null);
        for (var entry : registration.main().entrySet()) {
            for (int i = 0; i < entry.getValue(); i++) {
                if (i != 0 || !entry.getKey().equals("Grizzly Bears")) {
                    addCardToZone(entry.getKey(), own, ZoneType.Library);
                }
                if (i != 0 || !entry.getKey().equals("Hill Giant")) {
                    addCardToZone(entry.getKey(), other, ZoneType.Library);
                }
            }
        }
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, own, 5);
        var combat = new Combat(own);
        game.getPhaseHandler().setCombat(combat);
        var pending = PremodernCombatDecision.prepare(controller, combat).orElseThrow();
        Decision.Policy fallback = current -> current.options().stream()
                .filter(action -> action.targets().isEmpty()).findFirst().map(current::select);
        var search = new DecisionSearch(worker, Simulator.Mode.CRITICAL_ONLY, 32, 256,
                fallback, current -> Optional.empty(), current -> Optional.empty());
        var result = search.choose(pending.decision(), true, 911);
        assertEquals(result.reason(), DecisionSearch.Reason.SEARCHED);
        assertTrue(result.successors() > 2);
        assertEquals(pending.decision().resolve(result.selection()).key().value(), "hold");
        assertTrue(pending.apply(result.selection()));
        assertTrue(combat.getAttackers().isEmpty());
        assertEquals(own.getLife(), 3);
        assertFalse(bear.isTapped());
        assertFalse(giant.isTapped());
    }

    private static Replay replay(PreparedOpening opening, PremodernOpeningSimulator worker, int repetitions) {
        MyRandom.setRandom(new Random(411));
        long before = MyRandom.callCount();
        var request = new Simulator.Request(opening.opening().decision(), Simulator.Mode.ALL_CHOICES, 911, 32);
        for (int i = 0; i < repetitions; i++) {
            assertTrue(worker.evaluate(request).complete());
        }
        assertEquals(MyRandom.callCount(), before);
        var library = opening.opponent().getZone(ZoneType.Library);
        var revealed = library.get(MyRandom.getRandom().nextInt(library.size()));
        opening.game().getAction().revealTo(revealed, opening.player());
        var drawn = opening.opponent().drawCard().getFirst();
        return new Replay(revealed.getName(), drawn.getName(), MyRandom.callCount() - before);
    }

    @Test
    public void publicStackReferencesUseObservableRanks() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var own = player(game, white);
        var other = player(game, red);
        var bear = addCardToZone("Grizzly Bears", other, ZoneType.Battlefield);
        var swords = createCard("Swords to Plowshares", own);
        game.getStackZone().add(swords);
        var removal = swords.getFirstSpellAbility();
        removal.setActivatingPlayer(own);
        removal.getTargets().add(bear);
        game.getStack().add(removal);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, own);
        game.getPhaseHandler().setPriority(other);
        addCardToZone("Island", other, ZoneType.Battlefield);
        addCardToZone("Island", other, ZoneType.Battlefield);
        var heldCounter = addCardToZone("Counterspell", other, ZoneType.Hand);
        var reply = PremodernStackPriority.prepare(controller(game, red)).orElseThrow();
        var counterChoice = reply.decision().options().stream().filter(option -> option.kind() == Action.Kind.PLAY)
                .findFirst().orElseThrow();
        var selected = reply.decision().select(counterChoice);
        var bound = reply.revalidate(selected).orElseThrow().spell().orElseThrow();
        assertSame(bound.getHostCard(), heldCounter);
        assertTrue(heldCounter.getFirstSpellAbility().getTargets().isEmpty());

        var counter = createCard("Counterspell", other);
        game.getStackZone().add(counter);
        var permission = counter.getFirstSpellAbility();
        permission.setActivatingPlayer(other);
        permission.getTargets().add(removal);
        game.getStack().add(permission);
        assertTrue(reply.revalidate(selected).isEmpty());
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, own);

        var view = controller(game, white).snapshotPremodernView();
        assertEquals(view.stack().size(), 2);
        var ranks = new HashMap<String, Integer>();
        view.objects().forEach(object -> object.face().ifPresent(face -> ranks.put(face.name(), object.rank())));
        var byRank = view.stack().stream().collect(Collectors.toMap(
                AuthorizedView.StackLine::rank, line -> line));
        var counterLine = byRank.get(ranks.get("Counterspell"));
        var removalLine = byRank.get(ranks.get("Swords to Plowshares"));
        assertEquals(counterLine.stackTargets(), List.of(removalLine.rank()));
        assertEquals(removalLine.cardTargets(), List.of(ranks.get("Grizzly Bears")));
        assertEquals(counterLine.opaqueTargets(), 0);
        assertEquals(removalLine.opaqueTargets(), 0);
    }

    @Test
    public void p04LiveSnapshotsIgnoreUnobservedIdentitiesAndNormalizePublicObjects() {
        var original = liveView(false);
        var twin = liveView(true);
        assertEquals(twin.turn(), original.turn());
        assertEquals(twin.phase(), original.phase());
        assertEquals(twin.active(), original.active());
        assertEquals(twin.own(), original.own());
        assertEquals(twin.opponent(), original.opponent());
        assertEquals(twin.objects(), original.objects());
        assertEquals(original.own().librarySize(), 1);
        assertEquals(original.opponent().librarySize(), 1);
        assertEquals(original.opponent().handSize(), 2);
        assertEquals(original.objects().stream().filter(card -> card.zone() == AuthorizedView.Zone.EXILE)
                .map(AuthorizedView.SeenObject::faceDown).toList(), List.of(true));
        assertEquals(original.objects().stream().flatMap(card -> card.face().stream())
                .map(AuthorizedView.Face::name).sorted().toList(),
                List.of("Mountain", "Plains", "Plains", "Savannah Lions"));
    }

    private AuthorizedView liveView(boolean twin) {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var own = player(game, white);
        var other = player(game, red);
        addCardToZone("Plains", own, ZoneType.Hand);
        addCardToZone(twin ? "Swords to Plowshares" : "Plains", own, ZoneType.Library);
        addCardToZone(twin ? "Goblin Lackey" : "Mountain", other, ZoneType.Library);
        addCardToZone(twin ? "Goblin Matron" : "Goblin Lackey", other, ZoneType.Hand);
        var shown = addCardToZone("Mountain", other, ZoneType.Hand);
        game.getAction().revealTo(shown, own);
        var exiled = addCardToZone(twin ? "Goblin Lackey" : "Mountain", other, ZoneType.Exile);
        assertTrue(exiled.turnFaceDown(true));
        if (twin) {
            addCardToZone("Savannah Lions", own, ZoneType.Battlefield);
            addCardToZone("Plains", own, ZoneType.Battlefield);
        } else {
            addCardToZone("Plains", own, ZoneType.Battlefield);
            addCardToZone("Savannah Lions", own, ZoneType.Battlefield);
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, own);
        return controller(game, white).snapshotPremodernView();
    }

    @Test
    public void restoredSnapshotInvalidatesKnowledgeOfBothLibraries() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var observing = controller(game, white);
        var own = player(game, white);
        var opponent = player(game, red);
        var ownTop = new CardCollection(addCardToZone("Plains", own, ZoneType.Library));
        var otherTop = new CardCollection(addCardToZone("Mountain", opponent, ZoneType.Library));
        observing.revealLibraryTop(ownTop, own, "");
        observing.revealLibraryTop(otherTop, opponent, "");
        var before = observationView(observing);
        assertEquals(before.objects().size(), 2);

        game.fireEvent(new GameEventSnapshotRestored(true));
        assertThrows(IllegalArgumentException.class, () -> observationView(observing));
        observing.revealLibraryTop(otherTop, opponent, "");
        game.fireEvent(new GameEventSnapshotRestored(false));

        var after = observationView(observing);
        assertTrue(after.window() > before.window());
        assertTrue(after.objects().isEmpty());
        observing.revealLibraryTop(ownTop, own, "");
        assertEquals(observationView(observing).objects().size(), 1);
    }

    private static AuthorizedView observationView(PlayerControllerAi controller) {
        var context = controller.getPremodernSeatContext().orElseThrow();
        long window = controller.getPremodernObservationWindow().orElseThrow();
        // Generous counts let these fixtures project only the explicitly observed cards.
        return controller.addPremodernHiddenObservations(new AuthorizedView(context, window, 1,
                "MAIN1", Seat.FIRST, new AuthorizedView.Totals(20, 0, 2),
                new AuthorizedView.Totals(20, 3, 2), List.of()));
    }

    private static void finish(Game game, RegisteredPlayer winner) {
        for (Player current : game.getRegisteredPlayers()) {
            if (winner == null) {
                current.intentionalDraw();
            } else if (current.getRegisteredPlayer() != winner) {
                current.concede();
            }
        }
        game.setGameOver(winner == null ? GameEndReason.Draw : GameEndReason.AllOpponentsLost);
    }

    @DataProvider
    public Object[][] seatOrders() {
        return new Object[][] {{false}, {true}};
    }

    @Test(dataProvider = "seatOrders")
    public void g01AndG08BothSeatsSplitDrawAndRestart(boolean reversed) {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var host = reversed ? prepare(RED, red, WHITE, white) : prepare(WHITE, white, RED, red);
        var first = context(host.getGame(), white);
        assertEquals(first.seat(), reversed ? Seat.SECOND : Seat.FIRST);
        assertEquals(first.initialRole().orElseThrow(), "SURVIVE");
        assertEquals(context(host.getGame(), red).initialRole().orElseThrow(), "PRESSURE_THEN_RELOAD");
        var stale = controller(host.getGame(), white);
        finish(host.getGame(), white);
        String target = null;
        for (int number = 2; number <= 4; number++) {
            var game = host.preparePremodernGame();
            assertEquals(context(game, white).gameNumber(), number);
            assertSame(context(game, red).opponent(), first.own());
            assertEquals(fingerprint(game.getView().getDeck(player(game, white).getView())), first.own().sha256());
            assertEquals(fingerprint(red.getDeck()), first.opponent().sha256());
            assertEquals(white.getDeck().getMain().countByName("Wrath of God"), 3);
            assertEquals(white.getDeck().getMain().countByName("Armageddon"), 1);
            if (number == 2) {
                target = fingerprint(white.getDeck());
            }
            assertEquals(fingerprint(white.getDeck()), target);
            assertNull(controller(game, white).sideboard(white.getDeck(), GameType.Constructed, ""));
            assertThrows(IllegalStateException.class, () -> stale.sideboard(white.getDeck(), GameType.Constructed, ""));
            finish(game, number == 2 ? red : number == 3 ? null : white);
        }
        assertTrue(host.isMatchOver());
        assertSame(host.getMatch().getWinner(), white);
        assertThrows(IllegalStateException.class, host::continueMatch);
        host.restartMatch();
        assertEquals(context(host.getGame(), white).gameNumber(), 1);
        assertEquals(fingerprint(white.getDeck()), first.own().sha256());
        assertEquals(white.getDeck().getMain().countByName("Wrath of God"), 2);
        assertEquals(white.getDeck().getMain().countByName("Armageddon"), 3);
    }

    @Test(dataProvider = "postboardFingerprints", dataProviderClass = PremodernSideboardTest.class)
    public void g07AllNinePlansThroughTheRealControllerEndTwoZero(String opponent, String expected) {
        var white = ai(WHITE, "White");
        var other = ai(opponent, "Opponent");
        var host = prepare(WHITE, white, opponent, other);
        var copies = white.getDeck().getAllCardsInASinglePool();
        finish(host.getGame(), white);
        host.continueMatch();
        assertEquals(fingerprint(white.getDeck()), expected);
        assertTrue(copies.equals(white.getDeck().getAllCardsInASinglePool()));
        assertEquals(white.getDeck().getMain().countAll(), 60);
        assertEquals(white.getDeck().get(DeckSection.Sideboard).countAll(), 15);
        finish(host.getGame(), white);
        assertTrue(host.isMatchOver());
        assertEquals(host.getMatch().getOutcomes().size(), 2);
        assertThrows(IllegalStateException.class, host::continueMatch);
    }

    @Test
    public void c01MirrorCannotRequestTheOtherSeatsReserve() {
        var one = ai(WHITE, "One");
        var two = ai(WHITE, "Two");
        var host = prepare(WHITE, one, WHITE, two);
        finish(host.getGame(), null);
        var game = host.preparePremodernGame();
        assertEquals(context(game, one).seat(), Seat.FIRST);
        assertEquals(context(game, two).seat(), Seat.SECOND);
        assertEquals(context(game, one).gameNumber(), 2);
        assertNull(controller(game, one).sideboard(one.getDeck(), GameType.Constructed, ""));
        assertThrows(IllegalArgumentException.class, () ->
                controller(game, one).sideboard(two.getDeck(), GameType.Constructed, ""));
    }

    private static PaperCard printing(CardPool pool, String name) {
        return pool.toFlatList().stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow();
    }

    private AuthorizedView versusHuman(String incoming) {
        var white = ai(WHITE, "White");
        var human = new RegisteredPlayer(catalog().referenceDeck(RED)).setPlayer(new LobbyPlayerHuman("Red"));
        var host = prepare(WHITE, white, RED, human);
        assertSame(host.getGame().getPlayers().get(0).getRegisteredPlayer(), human);
        var original = context(host.getGame(), white).opponent();
        finish(host.getGame(), null);

        // The human fixture makes one private swap before G2. No player zones are queried.
        var deck = human.getDeck();
        var side = deck.get(DeckSection.Sideboard);
        var in = printing(side, incoming);
        var out = printing(deck.getMain(), "Naturalize");
        assertTrue(deck.getMain().remove(out));
        assertTrue(side.remove(in));
        deck.getMain().add(in);
        side.add(out);
        assertNotEquals(fingerprint(deck), original.sha256());
        var game = host.preparePremodernGame();
        assertEquals(deck.getMain().countByName(incoming), 1);
        assertSame(context(game, white).opponent(), original);
        var humanView = player(game, human).getView();
        assertEquals(fingerprint(game.getView().getDeck(humanView)), original.sha256());
        return new OpeningObservation(context(game, white), player(game, white).getView(), humanView)
                .beforeDeal(Seat.FIRST, 0);
    }

    @Test
    public void c04HumanSwapsArePrivateBeforeTheDeal() {
        assertEquals(versusHuman("Anarchy"), versusHuman("Pyroblast"));
    }

    @Test
    public void c04ASecondHostCannotPublishAnActiveReserveAsANewSubmission() {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var prep = PremodernMatchPreparation.bind(WHITE + "," + RED, List.of(white, red), this::catalog);
        var parallel = PremodernMatchPreparation.bind(WHITE + "," + RED, List.of(white, red), this::catalog);
        var host = new HostedMatch();
        var first = host.preparePremodernMatch(prep, registrations -> assertEquals(registrations.size(), 2));
        finish(first, red);
        host.continueMatch();
        assertEquals(white.getDeck().getMain().countByName("Armageddon"), 1);
        var second = new HostedMatch();
        assertThrows(IllegalStateException.class, () -> second.preparePremodernMatch(prep, registrations -> {}));
        assertNull(second.getMatch());
        assertThrows(IllegalStateException.class, () -> second.preparePremodernMatch(parallel, registrations -> {}));
        assertNull(second.getMatch());
        assertThrows(IllegalStateException.class, () ->
                PremodernMatchPreparation.bind(WHITE + "," + RED, List.of(white, red), this::catalog));
    }

    private AuthorizedView opening(boolean changeHidden) {
        var white = ai(WHITE, "White");
        var red = ai(RED, "Red");
        var game = prepare(WHITE, white, RED, red).getGame();
        var observer = new OpeningObservation(context(game, white),
                player(game, white).getView(), player(game, red).getView());
        game.subscribeToEvents(observer);
        for (var seat : List.of(white, red)) {
            // Deal from a public reference in the fixture. Only the observer sees events.
            var cards = new ArrayList<>(catalog().referenceDeck(seat == white ? WHITE : RED).getMain().toFlatList());
            cards.sort(java.util.Comparator.comparing(PaperCard::getName));
            if (changeHidden) {
                Collections.reverse(cards.subList(seat == white ? 7 : 0, cards.size()));
            }
            for (int i = 0; i < cards.size(); i++) {
                addCardToZone(cards.get(i).getName(), player(game, seat), i < 7 ? ZoneType.Hand : ZoneType.Library);
            }
        }
        assertThrows(IllegalStateException.class, () -> observer.beforeDeal(Seat.FIRST, 0));
        var view = observer.beforeMulligan(Seat.FIRST, 1);
        assertEquals(view.context().initialRole().orElseThrow(), "SURVIVE");
        assertEquals(view.objects().size(), 7);
        assertEquals(view.own().librarySize(), 53);
        assertEquals(view.opponent().librarySize(), 53);
        assertEquals(view.opponent().handSize(), 7);
        return view;
    }

    @Test
    public void g09SameOpeningViewWithDifferentPrivateDeals() {
        assertEquals(opening(true), opening(false));
    }
}
