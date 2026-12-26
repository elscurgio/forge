package forge.ai.premodern;

import forge.LobbyPlayer;
import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.ai.PlayerControllerAi;
import forge.ai.premodern.SeatContext.Seat;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.HostedMatch;
import forge.gamemodes.match.LocalLobby;
import forge.gamemodes.match.premodern.JsonPremodernCatalog;
import forge.gamemodes.match.premodern.PremodernCatalog;
import forge.gamemodes.match.premodern.PremodernMatchPreparation;
import forge.gui.GuiBase;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.localinstance.skin.FSkinProp;
import forge.model.FModel;
import forge.net.HeadlessGuiDesktop;
import forge.player.LobbyPlayerHuman;
import forge.util.FSerializableFunction;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.testng.Assert.*;

public class PremodernMatchTest extends AITest {
    private static final String PROPERTY = "forge.premodern.match";
    private static final String MWC = "mono-white-control";
    private static final String GOBLINS = "goblins";
    private static final String DECLARATION = MWC + "," + GOBLINS;
    private static final String SHA = "a".repeat(64);

    @DataProvider
    public Object[][] seatOrders() {
        return new Object[][] {{false}, {true}};
    }

    @Test(dataProvider = "seatOrders")
    public void publishesBeforeG1AndResolvesSeatAfterSort(final boolean reverse) {
        final RegisteredPlayer white = registered(new LobbyPlayerAi("White", Set.of()), "Plains", "Island");
        final RegisteredPlayer goblins = registered(new LobbyPlayerHuman("Red"), "Mountain", "Forest");
        final List<RegisteredPlayer> players = reverse ? List.of(goblins, white) : List.of(white, goblins);
        final String ids = reverse ? GOBLINS + "," + MWC : DECLARATION;
        final FakeCatalog catalog = new FakeCatalog();
        final AtomicInteger loads = new AtomicInteger();
        final var preparation = PremodernMatchPreparation.bind(ids, players, () -> {
            loads.incrementAndGet();
            return catalog;
        });
        assertEquals(loads.get(), 1);
        assertEquals(catalog.ids, List.of(ids.split(",")));

        final HostedMatch host = new HostedMatch();
        final List<String> publication = new ArrayList<>();
        final Game game = host.preparePremodernMatch(preparation, registered -> {
            assertNull(host.getMatch());
            assertNull(host.getGame());
            assertEquals(registered.stream().map(reg -> reg.profile().id()).toList(), catalog.ids);
            publication.addAll(PremodernMatchPreparation.declarationLines(registered));
        });
        assertTrue(publication.containsAll(List.of("60 Plains", "15 Island", "60 Mountain", "15 Forest",
                "First paragraph of " + MWC, "Last paragraph of " + MWC,
                "First paragraph of " + GOBLINS, "Last paragraph of " + GOBLINS)));
        assertSame(game.getPlayers().get(0).getRegisteredPlayer(), goblins);
        final Player ai = game.getPlayers().get(1);
        assertSame(ai.getRegisteredPlayer(), white);
        final SeatContext context = context(ai);
        assertEquals(context.seat(), reverse ? Seat.SECOND : Seat.FIRST);
        assertEquals(context.initialRole().orElseThrow(), "SURVIVE");
        assertEquals(context.opponent().profile().id(), GOBLINS);
        assertEquals(context.gameNumber(), 1);
        assertTrue(context.history().isEmpty());
        assertBeforeZones(game);
    }

    @Test
    public void publishesAllSideboardPlansByOpponentEvenOutsideTheMatchup() {
        final SideboardPlan againstGoblins = new SideboardPlan(Map.of("Seal of Cleansing", 1, "Wrath of God", 1),
                Map.of("Armageddon", 2));
        final SideboardPlan againstLandstill = new SideboardPlan(Map.of("Disenchant", 1), Map.of("Wrath of God", 1));
        final DeckProfile white = new DeckProfile(MWC, 1, DeckProfile.Status.PILOT_CANDIDATE, SHA,
                "White guide", List.of("TAX"), Map.of(), Map.of(), Map.of(),
                Map.of("landstill", againstLandstill, GOBLINS, againstGoblins));
        final Registration own = new Registration(white, Map.of("Plains", 57, "Armageddon", 2, "Wrath of God", 1),
                Map.of("Island", 12, "Seal of Cleansing", 1, "Wrath of God", 1, "Disenchant", 1), SHA);
        final Registration opponent = new FakeCatalog().bind(GOBLINS, deck("Mountain", "Forest"));
        final List<String> lines = PremodernMatchPreparation.declarationLines(List.of(own, opponent));
        assertEquals(lines.subList(lines.indexOf("White guide") + 1, lines.indexOf("Seat 2 · goblins")), List.of(
                "",
                "Published sideboard plan vs goblins", "In", "1 Seal of Cleansing", "1 Wrath of God",
                "Out", "2 Armageddon", "",
                "Published sideboard plan vs landstill", "In", "1 Disenchant", "Out", "1 Wrath of God", ""));
    }

    @Test
    public void mirrorsHaveTwoIndependentSeatsAndPublicSubmissions() {
        final RegisteredPlayer first = registered(new LobbyPlayerAi("Mirror", Set.of()), "Plains", "Forest");
        final RegisteredPlayer second = registered(new LobbyPlayerAi("Mirror", Set.of()), "Island", "Mountain");
        final HostedMatch host = new HostedMatch();
        final Game game = prepare(host, MWC + "," + MWC, first, second);
        final SeatContext firstContext = context(game.getPlayers().get(0));
        final SeatContext secondContext = context(game.getPlayers().get(1));
        assertEquals(firstContext.seat(), Seat.FIRST);
        assertEquals(secondContext.seat(), Seat.SECOND);
        assertEquals(firstContext.own().main(), Map.of("Plains", 60));
        assertEquals(secondContext.own().main(), Map.of("Island", 60));
        assertSame(firstContext.own(), secondContext.opponent());
        assertSame(secondContext.own(), firstContext.opponent());
        assertEquals(counts(game.getView().getDeck(game.getPlayers().get(1).getView()), DeckSection.Main), Map.of("Island", 60));
        assertBeforeZones(game);

        game.getPlayers().get(1).concede();
        game.setGameOver(GameEndReason.AllOpponentsLost);
        assertFalse(host.isMatchOver());
        final Game g2 = host.preparePremodernGame();
        g2.getPlayers().get(1).concede();
        g2.setGameOver(GameEndReason.AllOpponentsLost);
        assertTrue(host.isMatchOver());
        assertSame(host.getMatch().getWinner(), first);
        assertThrows(IllegalStateException.class, host::continueMatch);
    }

    @Test
    public void usesLocalRulesAndBlocksEveryStartBeforeZones() {
        final var prefs = FModel.getPreferences();
        final String matches = prefs.getPref(FPref.UI_MATCHES_PER_GAME);
        final String cheats = prefs.getPref(FPref.UI_ENABLE_AI_CHEATS);
        final StaticData data = StaticData.instance();
        final MulliganRule previousRule = data.getMulliganRule();
        final boolean previousFilter = data.getFilteredHandsEnabled();
        try {
            prefs.setPref(FPref.UI_MATCHES_PER_GAME, "5");
            prefs.setPref(FPref.UI_ENABLE_AI_CHEATS, true);
            data.setMulliganRule(MulliganRule.Vancouver);
            data.setFilteredHandsEnabled(true);

            final HostedMatch host = new HostedMatch();
            final Game game = prepare(host, DECLARATION, white(), goblins());
            final GameRules rules = game.getRules();
            assertEquals(rules.getGameType(), GameType.Constructed);
            assertFalse(rules.hasAppliedVariants());
            assertFalse(rules.useAnte());
            assertEquals(rules.getGamesPerMatch(), 3);
            assertEquals(rules.getGamesToWinMatch(), 2);
            assertTrue(rules.getAISideboardingEnabled());
            assertFalse(rules.getSideboardForAI());
            assertFalse(rules.isAllowCheatShuffle());
            assertEquals(rules.getMulliganRule(), MulliganRule.London);
            assertFalse(rules.useFilteredOpeningHands());

            assertThrows(IllegalStateException.class, host::startGame);
            assertThrows(IllegalStateException.class, () -> host.startMatch(GameType.Constructed, Set.of(),
                    host.getMatch().getPlayers(), Map.of()));
            assertThrows(IllegalStateException.class, () -> host.getMatch().startGame(game));
            assertThrows(IllegalStateException.class, () -> game.getAction().startGame(null));
            assertBeforeZones(game);

            final GameRules standard = new GameRules(GameType.Constructed);
            assertEquals(standard.getMulliganRule(), MulliganRule.Vancouver);
            assertTrue(standard.useFilteredOpeningHands());
            standard.addAppliedVariant(GameType.DuelCommander);
            assertEquals(standard.getMulliganRule(), MulliganRule.London);
            assertEquals(prefs.getPref(FPref.UI_MATCHES_PER_GAME), "5");
            assertTrue(prefs.getPrefBoolean(FPref.UI_ENABLE_AI_CHEATS));
        } finally {
            prefs.setPref(FPref.UI_MATCHES_PER_GAME, matches);
            prefs.setPref(FPref.UI_ENABLE_AI_CHEATS, cheats);
            data.setMulliganRule(previousRule);
            data.setFilteredHandsEnabled(previousFilter);
        }
    }

    @Test
    public void freshGamesCountDrawsAndRestartRestoresOriginalDeck() {
        final RegisteredPlayer white = white();
        final RegisteredPlayer goblins = goblins();
        final HostedMatch host = new HostedMatch();
        final Game g1 = prepare(host, DECLARATION, white, goblins);
        final PlayerControllerAi oldController = controller(g1.getPlayers().get(0));
        final SeatContext initial = oldController.getPremodernSeatContext().orElseThrow();
        assertThrows(IllegalStateException.class, host::continueMatch);

        recordDraw(g1);
        host.continueMatch();
        final Game g2 = host.getGame();
        assertTrue(oldController.getPremodernSeatContext().isEmpty());
        assertNotSame(controller(g2.getPlayers().get(0)), oldController);
        final SeatContext next = context(g2.getPlayers().get(0));
        assertNotSame(next, initial);
        assertEquals(next.gameNumber(), 2);
        assertSame(next.own(), initial.own());
        assertBeforeZones(g2);

        swapOne(white.getDeck(), "Plains", "Island");
        swapOne(goblins.getDeck(), "Mountain", "Forest");
        final Match originalMatch = host.getMatch();
        host.restartMatch();
        final Game restarted = host.getGame();
        assertNotSame(host.getMatch(), originalMatch);
        assertTrue(host.getMatch().getOutcomes().isEmpty());
        assertSame(restarted.getPlayers().get(0).getRegisteredPlayer(), white);
        assertEquals(context(restarted.getPlayers().get(0)).gameNumber(), 1);
        assertEquals(counts(white.getDeck(), DeckSection.Main), Map.of("Plains", 60));
        assertEquals(counts(goblins.getDeck(), DeckSection.Sideboard), Map.of("Forest", 15));
        assertBeforeZones(restarted);
    }

    @Test
    public void activeSideboardDoesNotChangePublicationOrOpponentPerspective() {
        final RegisteredPlayer goblins = goblins();
        final HostedMatch host = new HostedMatch();
        final Game g1 = prepare(host, DECLARATION, white(), goblins);
        final Registration published = context(g1.getPlayers().get(0)).opponent();
        final List<String> original = PremodernMatchPreparation.declarationLines(List.of(published));
        recordDraw(g1);
        host.continueMatch();
        swapOne(goblins.getDeck(), "Mountain", "Forest");

        final Game g2 = host.getGame();
        final Player opponent = g2.getPlayers().get(1);
        final Deck displayed = g2.getView().getDeck(opponent.getView());
        assertEquals(counts(goblins.getDeck(), DeckSection.Main), Map.of("Mountain", 59, "Forest", 1));
        assertEquals(counts(displayed, DeckSection.Main), Map.of("Mountain", 60));
        assertEquals(counts(displayed, DeckSection.Sideboard), Map.of("Forest", 15));
        displayed.getMain().clear();
        swapOne(goblins.getDeck(), "Mountain", "Forest");
        assertEquals(counts(g2.getView().getDeck(opponent.getView()), DeckSection.Main), Map.of("Mountain", 60));
        assertSame(context(g2.getPlayers().get(0)).opponent(), published);
        assertEquals(PremodernMatchPreparation.declarationLines(List.of(published)), original);
        assertBeforeZones(g2);
    }

    @Test
    public void registrationCannotBeReusedAfterSideboarding() {
        final RegisteredPlayer goblins = goblins();
        final var preparation = PremodernMatchPreparation.bind(DECLARATION, List.of(white(), goblins), FakeCatalog::new);
        final HostedMatch firstHost = new HostedMatch();
        final Game g1 = firstHost.preparePremodernMatch(preparation, registrations -> assertEquals(registrations.size(), 2));
        recordDraw(g1);
        firstHost.continueMatch();
        swapOne(goblins.getDeck(), "Mountain", "Forest");
        assertEquals(counts(goblins.getDeck(), DeckSection.Main), Map.of("Mountain", 59, "Forest", 1));

        final HostedMatch secondHost = new HostedMatch();
        final AtomicInteger publications = new AtomicInteger();
        final IllegalStateException failure = expectThrows(IllegalStateException.class,
                () -> secondHost.preparePremodernMatch(preparation, registrations -> publications.incrementAndGet()));
        assertEquals(failure.getMessage(), "This Premodern registration already belongs to a match");
        assertEquals(publications.get(), 0);
        assertNull(secondHost.getMatch());
        assertNull(secondHost.getGame());
    }

    @Test
    public void onlyEligibleConstructedLocalScopeCanPrepare() {
        assertTrue(PremodernMatchPreparation.supports(GameType.Constructed, false, false, 2, true));
        for (final GameType type : List.of(GameType.DuelCommander, GameType.Quest, GameType.Career, GameType.Draft)) {
            assertFalse(PremodernMatchPreparation.supports(type, false, false, 2, true));
        }
        assertFalse(PremodernMatchPreparation.supports(GameType.Constructed, true, false, 2, true));
        assertFalse(PremodernMatchPreparation.supports(GameType.Constructed, false, true, 2, true));
        assertFalse(PremodernMatchPreparation.supports(GameType.Constructed, false, false, 3, true));
        assertFalse(PremodernMatchPreparation.supports(GameType.Constructed, false, false, 2, false));
        assertThrows(IllegalArgumentException.class, () -> PremodernMatchPreparation.bind(DECLARATION,
                List.of(white(), registered(new LobbyPlayerHuman("Red"), "Mountain", "Forest"), goblins()), FakeCatalog::new));
    }

    @Test
    public void localPropertyIsCapturedOnceAndPublicationUsesOnlyTheRegistration() {
        final String previous = System.getProperty(PROPERTY);
        final var previousGui = GuiBase.getInterface();
        final RecordingGui gui = new RecordingGui();
        GuiBase.setInterface(gui);
        try {
            final FakeCatalog catalog = new FakeCatalog();
            final LocalLobby lobby = new LocalLobby(() -> catalog);
            setLobbyDecks(lobby);
            System.setProperty(PROPERTY, DECLARATION);
            final Runnable prepare = lobby.startGame();
            assertNotNull(prepare);
            assertEquals(catalog.ids, List.of(MWC, GOBLINS));
            assertNull(lobby.getHostedMatch());
            System.clearProperty(PROPERTY);
            prepare.run();

            assertTrue(gui.lines.containsAll(List.of("60 Plains", "15 Island", "60 Mountain", "15 Forest",
                    "Last paragraph of " + MWC, "Last paragraph of " + GOBLINS)));
            assertTrue(lobby.getHostedMatch().isPremodernPreparation());
            assertFalse(lobby.isMatchActive());
            assertEquals(context(lobby.getHostedMatch().getGame().getPlayers().get(1)).own().profile().id(), GOBLINS);
        } finally {
            GuiBase.setInterface(previousGui);
            restoreProperty(previous);
        }
    }

    @Test
    public void desktopDeclarationLoadsRealGuidesBeforePreparingTheAiSeat() {
        final String previous = System.getProperty(PROPERTY);
        final var previousGui = GuiBase.getInterface();
        final RecordingGui gui = new RecordingGui();
        GuiBase.setInterface(gui);
        try {
            final var catalog = JsonPremodernCatalog.load();
            final LocalLobby lobby = new LocalLobby(JsonPremodernCatalog::load);
            lobby.getSlot(0).setDeck(catalog.referenceDeck(GOBLINS));
            lobby.getSlot(1).setDeck(catalog.referenceDeck(MWC));
            System.setProperty(PROPERTY, GOBLINS + "," + MWC);
            final Runnable prepare = lobby.startGame();
            assertNotNull(prepare, gui.error);
            assertNull(lobby.getHostedMatch());
            prepare.run();
            final Game game = lobby.getHostedMatch().getGame();
            final var white = context(game.getPlayers().get(1));
            assertEquals(white.initialRole().orElseThrow(), "SURVIVE");
            assertEquals(white.seat(), Seat.SECOND);
            assertEquals(gui.lines, PremodernMatchPreparation.declarationLines(List.of(white.opponent(), white.own())));
            assertTrue(gui.lines.containsAll(List.of("4 Goblin Lackey", "2 Anarchy", "2 Wrath of God", "1 Sphere of Law")));
            final String text = String.join(" ", gui.lines);
            assertTrue(text.contains("MWC-GOB-001"));
            assertTrue(text.contains("PRESSURE_THEN_RELOAD"));
            assertEquals(white.own().profile().plans().get(GOBLINS).out().get("Armageddon"), Integer.valueOf(2));
            assertTrue(gui.lines.contains("2 Armageddon"), "Missing public MWC plan against Goblins");
            assertEquals(gui.lines.stream().filter(line -> line.startsWith("Published sideboard plan vs ")).count(), 9L);
            final int plan = gui.lines.indexOf("Published sideboard plan vs goblins");
            assertTrue(plan >= 0);
            assertEquals(gui.lines.subList(plan + 1, plan + 10), List.of(
                    "In", "1 Circle of Protection: Red", "1 Cursed Totem", "1 Sphere of Law", "1 Wrath of God",
                    "Out", "2 Armageddon", "1 Decree of Justice", "1 Seal of Cleansing"));
            assertBeforeZones(game);
            assertThrows(IllegalStateException.class, lobby.getHostedMatch()::startGame);
        } finally {
            GuiBase.setInterface(previousGui);
            restoreProperty(previous);
        }
    }

    @Test
    public void disabledPathKeepsStandardControllersAndDeckLookup() {
        final String previous = System.getProperty(PROPERTY);
        final var previousGui = GuiBase.getInterface();
        GuiBase.setInterface(new RecordingGui());
        try {
            System.clearProperty(PROPERTY);
            final LocalLobby lobby = new LocalLobby(() -> { throw new AssertionError("Catalogue accessed without declaration"); });
            setLobbyDecks(lobby);
            assertNotNull(lobby.startGame());
            assertNull(lobby.getHostedMatch());

            System.setProperty(PROPERTY, DECLARATION);
            final LocalLobby ordinary = new LocalLobby();
            setLobbyDecks(ordinary);
            assertNotNull(ordinary.startGame());
            assertNull(ordinary.getHostedMatch());

            final RegisteredPlayer white = white();
            final Match match = new Match(new GameRules(GameType.Constructed), List.of(white, goblins()), "Standard");
            final Game game = match.createGame();
            assertTrue(controller(game.getPlayers().get(0)).getPremodernSeatContext().isEmpty());
            assertSame(game.getView().getDeck(game.getPlayers().get(0).getView()), white.getDeck());
        } finally {
            GuiBase.setInterface(previousGui);
            restoreProperty(previous);
        }
    }

    @Test
    public void invalidCatalogueBindingStopsBeforeHostingWithSeatDiagnostic() {
        final String previous = System.getProperty(PROPERTY);
        final var previousGui = GuiBase.getInterface();
        final RecordingGui gui = new RecordingGui();
        GuiBase.setInterface(gui);
        try {
            System.setProperty(PROPERTY, DECLARATION);
            for (final String rule : List.of("Missing guide", "Invalid SHA-256 fingerprint")) {
                final LocalLobby lobby = new LocalLobby(() -> new FakeCatalog() {
                    @Override
                    public Registration bind(final String id, final Deck deck) {
                        if (GOBLINS.equals(id)) {
                            throw new IllegalArgumentException(rule);
                        }
                        return super.bind(id, deck);
                    }
                });
                setLobbyDecks(lobby);
                assertNull(lobby.startGame());
                assertNull(lobby.getHostedMatch());
                assertTrue(gui.error.contains("seat 2 (goblins)"));
                assertTrue(gui.error.contains(rule));
                assertTrue(gui.lines.isEmpty());
            }
        } finally {
            GuiBase.setInterface(previousGui);
            restoreProperty(previous);
        }
    }

    private static void assertBeforeZones(final Game game) {
        for (final Player player : game.getPlayers()) {
            assertEquals(player.getView().getZoneSize(ZoneType.Library), 0);
            assertEquals(player.getView().getZoneSize(ZoneType.Hand), 0);
        }
    }

    private static void recordDraw(final Game game) {
        game.getPlayers().forEach(Player::intentionalDraw);
        game.setGameOver(GameEndReason.Draw);
    }

    private static Game prepare(final HostedMatch host, final String ids, final RegisteredPlayer first,
                                final RegisteredPlayer second) {
        return host.preparePremodernMatch(PremodernMatchPreparation.bind(ids, List.of(first, second), FakeCatalog::new),
                declarations -> assertEquals(declarations.size(), 2));
    }

    private static PlayerControllerAi controller(final Player player) {
        return (PlayerControllerAi) player.getController();
    }

    private static SeatContext context(final Player player) {
        return controller(player).getPremodernSeatContext().orElseThrow();
    }

    private static RegisteredPlayer white() {
        return registered(new LobbyPlayerAi("White", Set.of()), "Plains", "Island");
    }

    private static RegisteredPlayer goblins() {
        return registered(new LobbyPlayerAi("Red", Set.of()), "Mountain", "Forest");
    }

    private static RegisteredPlayer registered(final LobbyPlayer player, final String main, final String side) {
        return new RegisteredPlayer(deck(main, side)).setPlayer(player);
    }

    private static Deck deck(final String main, final String side) {
        final Deck deck = new Deck(main);
        deck.getMain().add(card(main), 60);
        deck.getOrCreate(DeckSection.Sideboard).add(card(side), 15);
        return deck;
    }

    private static PaperCard card(final String name) {
        return FModel.getMagicDb().getCommonCards().getCard(name);
    }

    private static void swapOne(final Deck deck, final String main, final String side) {
        deck.getMain().remove(card(main), 1);
        deck.getMain().add(card(side));
        deck.get(DeckSection.Sideboard).remove(card(side), 1);
        deck.get(DeckSection.Sideboard).add(card(main));
    }

    private static Map<String, Integer> counts(final Deck deck, final DeckSection section) {
        final Map<String, Integer> result = new TreeMap<>();
        deck.get(section).forEach(entry -> result.merge(entry.getKey().getName(), entry.getValue(), Integer::sum));
        return result;
    }

    private static void setLobbyDecks(final LocalLobby lobby) {
        lobby.getSlot(0).setDeck(deck("Plains", "Island"));
        lobby.getSlot(1).setDeck(deck("Mountain", "Forest"));
    }

    private static void restoreProperty(final String previous) {
        if (previous == null) {
            System.clearProperty(PROPERTY);
        } else {
            System.setProperty(PROPERTY, previous);
        }
    }

    private static class FakeCatalog implements PremodernCatalog {
        private final List<String> ids = new ArrayList<>();

        @Override
        public Deck referenceDeck(final String profileId) {
            throw new AssertionError("The submitted deck must not be replaced by a reference");
        }

        @Override
        public Registration bind(final String id, final Deck deck) {
            ids.add(id);
            final DeckProfile profile = new DeckProfile(id, 1, DeckProfile.Status.PILOT_CANDIDATE, SHA,
                    "First paragraph of " + id + "\nLast paragraph of " + id, List.of("TAX"),
                    id.equals(MWC) ? Map.of(GOBLINS, "SURVIVE") : Map.of(), Map.of(), Map.of(), Map.of());
            return new Registration(profile, counts(deck, DeckSection.Main), counts(deck, DeckSection.Sideboard), SHA);
        }
    }

    private static class RecordingGui extends HeadlessGuiDesktop {
        private List<String> lines = List.of();
        private String error;

        @Override
        public <T> List<T> getChoices(final String message, final int min, final int max, final Collection<T> choices,
                                      final Collection<T> selected, final FSerializableFunction<T, String> display) {
            lines = choices.stream().map(Object::toString).toList();
            return List.of();
        }

        @Override
        public int showOptionDialog(final String message, final String title, final FSkinProp icon,
                                    final List<String> options, final int defaultOption) {
            error = message;
            return -1;
        }
    }
}
