package forge.ai.premodern;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import forge.StaticData;
import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.sideboard.PremodernSideboard;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckFormat;
import forge.deck.DeckSection;
import forge.deck.io.DeckSerializer;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.item.PaperCard;
import forge.model.FModel;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;

import static org.testng.Assert.*;

/** Uses the reference files directly, with intergame outcomes supplied to an ordinary Forge Match. */
public class PremodernSideboardTest extends AITest {
    private static final String MWC = "mono-white-control";
    private static final String GOBLINS = "goblins";
    private static final String WRATH = "Wrath of God";
    private static final String ARMAGEDDON = "Armageddon";
    private static final Gson GSON = new Gson();
    private static final Path STRATEGY = Path.of("..", "forge-gui", "res", "career", "premodern", "strategy", "v1");
    private static final Path AUDIT = Path.of("..", "docs", "premodern-ai", "fixtures", "audit.json");
    private static final Map<String, SideboardPlan> MWC_PLANS = GSON.fromJson(
            read(STRATEGY.resolve("mono-white-control.sideboard.json")),
            new TypeToken<Map<String, SideboardPlan>>() { }.getType());

    @DataProvider
    public static Object[][] postboardFingerprints() {
        JsonObject entries = GSON.fromJson(read(AUDIT), JsonObject.class).getAsJsonObject("postboard");
        assertEquals(entries.size(), 9);
        return entries.entrySet().stream()
                .map(entry -> new Object[]{entry.getKey(), entry.getValue().getAsString()})
                .toArray(Object[][]::new);
    }

    @Test(dataProvider = "postboardFingerprints")
    public void publishedPlansMatchAudit(String opponentId, String expectedSha256) {
        Fixture f = new Fixture(opponentId);
        CardPool original = f.owner.getDeck().getAllCardsInASinglePool();
        apply(f.owner.getDeck(), f.adapter.sideboard(f.context(2), f.owner.getDeck()));

        assertEquals(fingerprint(f.owner.getDeck()), expectedSha256, opponentId);
        assertEquals(f.owner.getDeck().getMain().countAll(), 60);
        assertEquals(f.owner.getDeck().get(DeckSection.Sideboard).countAll(), 15);
        assertTrue(f.owner.getDeck().getAllCardsInASinglePool().equals(original), "Changed registered printings");
        assertNull(f.adapter.sideboard(f.context(3), f.owner.getDeck()));
    }

    @Test
    public void g07GoblinsExchangeHasPublishedQuantities() {
        Fixture f = new Fixture(GOBLINS);
        assertNull(f.adapter.sideboard(f.context(1), f.owner.getDeck()));
        apply(f.owner.getDeck(), f.adapter.sideboard(f.context(2), f.owner.getDeck()));

        CardPool main = f.owner.getDeck().getMain();
        assertEquals(main.countByName(WRATH), 3);
        assertEquals(main.countByName(ARMAGEDDON), 1);
        assertEquals(main.countByName("Decree of Justice"), 3);
        assertEquals(main.countByName("Seal of Cleansing"), 1);
        for (String protection : List.of("Sphere of Law", "Circle of Protection: Red", "Cursed Totem")) {
            assertEquals(main.countByName(protection), 1, protection);
            assertEquals(f.owner.getDeck().get(DeckSection.Sideboard).countByName(protection), 0, protection);
        }
        assertEquals(f.owner.getDeck().get(DeckSection.Sideboard).countByName(ARMAGEDDON), 2);
    }

    @Test
    public void g08SplitThenDrawKeepsOneTargetAndRestartRestoresG1() {
        Fixture f = new Fixture(GOBLINS);
        Match match = f.newMatch();
        finish(match, f.owner);
        apply(f.owner.getDeck(), f.adapter.sideboard(f.context(2), f.owner.getDeck()));
        String target = fingerprint(f.owner.getDeck());
        finish(match, f.opponent);

        assertEquals(match.getGamesWonBy(f.owner.getPlayer()), 1);
        assertEquals(match.getGamesWonBy(f.opponent.getPlayer()), 1);
        assertFalse(match.isMatchOver());
        assertNull(f.adapter.sideboard(f.context(3), f.owner.getDeck()));
        finish(match, null);
        assertTrue(match.getLastOutcome().isDraw());
        assertEquals(match.getOutcomes().size(), 3);
        assertFalse(match.isMatchOver());
        assertNull(f.adapter.sideboard(f.context(4), f.owner.getDeck()));
        assertEquals(fingerprint(f.owner.getDeck()), target);

        Deck oldDeck = f.owner.getDeck();
        f.owner.restoreDeck();
        Match restart = f.newMatch();
        assertTrue(restart.getOutcomes().isEmpty());
        assertNotSame(f.owner.getDeck(), oldDeck);
        assertNull(f.adapter.sideboard(f.context(1), f.owner.getDeck()));
        assertEquals(fingerprint(f.owner.getDeck()), f.own.sha256());
        assertEquals(f.owner.getDeck().getMain().countByName(ARMAGEDDON), 3);
        assertEquals(f.owner.getDeck().getMain().countByName(WRATH), 2);
    }

    @Test
    public void openingDrawStillBoardsForSecondGameBeforeTwoWins() {
        Fixture f = new Fixture(GOBLINS);
        Match match = f.newMatch();
        finish(match, null);
        assertTrue(match.getLastOutcome().isDraw());
        assertFalse(match.isMatchOver());
        assertEquals(match.getOutcomes().size(), 1);

        apply(f.owner.getDeck(), f.adapter.sideboard(f.context(2), f.owner.getDeck()));
        finish(match, f.owner);
        assertFalse(match.isMatchOver());
        assertNull(f.adapter.sideboard(f.context(3), f.owner.getDeck()));
        finish(match, f.owner);
        assertTrue(match.isMatchOver());
        assertEquals(match.getGamesWonBy(f.owner.getPlayer()), 2);
        assertEquals(match.getGamesWonBy(f.opponent.getPlayer()), 0);
        assertEquals(match.getOutcomes().size(), 3);
    }

    @Test
    public void twoStraightWinsEndTheMatchAndClearGamesRestoresPrintings() {
        Fixture f = new Fixture(GOBLINS);
        Match match = f.newMatch();
        CardPool initialMain = new CardPool(f.owner.getDeck().getMain());
        CardPool initialSideboard = new CardPool(f.owner.getDeck().get(DeckSection.Sideboard));
        finish(match, f.owner);
        assertFalse(match.isMatchOver());
        apply(f.owner.getDeck(), f.adapter.sideboard(f.context(2), f.owner.getDeck()));
        finish(match, f.owner);
        assertTrue(match.isMatchOver());
        assertEquals(match.getOutcomes().size(), 2);
        assertEquals(match.getWinner(), f.owner);

        match.clearGamesPlayed();
        assertTrue(f.owner.getDeck().getMain().equals(initialMain), "Changed original main printings");
        assertTrue(f.owner.getDeck().get(DeckSection.Sideboard).equals(initialSideboard), "Changed original reserve printings");
        assertNull(f.adapter.sideboard(f.context(1), f.owner.getDeck()));
    }

    @Test
    public void publishedPlansAreDirectedAndDeckIdentityProtectsMirroredSeats() {
        Fixture f = new Fixture(GOBLINS);
        var reverse = new PremodernSideboard(Seat.SECOND, f.other, f.opponent, PremodernSideboardTest::requirePremodern);
        var goblins = new SeatContext(Seat.SECOND, f.other, f.own, 2, List.of());
        assertNull(reverse.sideboard(goblins, f.opponent.getDeck()));

        Fixture mirror = new Fixture(MWC);
        assertNull(mirror.adapter.sideboard(mirror.context(2), mirror.owner.getDeck()));
        Deck samePrintings = new Deck(mirror.owner.getDeck());
        assertThrows(IllegalArgumentException.class,
                () -> mirror.adapter.sideboard(mirror.context(2), samePrintings));
        var wrongSeat = new SeatContext(Seat.SECOND, mirror.own, mirror.other, 2, List.of());
        assertThrows(IllegalArgumentException.class,
                () -> mirror.adapter.sideboard(wrongSeat, mirror.owner.getDeck()));
    }

    @Test
    public void repeatedCallsAreDetachedAndCompareExactPrintings() {
        Deck source = reference(MWC);
        PaperCard original = source.getMain().find(card -> card.getCardName().equals(ARMAGEDDON));
        replace(source.getMain(), original, original.getFoiled());
        Fixture f = new Fixture(source, GOBLINS);
        Deck current = f.owner.getDeck();
        CardPool initial = current.getAllCardsInASinglePool();

        List<PaperCard> first = f.adapter.sideboard(f.context(2), current);
        assertNotNull(first);
        assertEquals(fingerprint(current), f.own.sha256());
        first.clear();
        apply(current, f.adapter.sideboard(f.context(2), current));
        assertTrue(current.getAllCardsInASinglePool().equals(initial), "Changed registered printings");
        assertNull(f.adapter.sideboard(f.context(2), current));

        CardPool main = current.getMain();
        CardPool sideboard = current.get(DeckSection.Sideboard);
        PaperCard inMain = main.find(card -> card.getCardName().equals(ARMAGEDDON));
        PaperCard onSide = sideboard.find(card -> card.getCardName().equals(ARMAGEDDON) && !card.equals(inMain));
        assertNotNull(onSide);
        String target = fingerprint(current);
        replace(main, inMain, onSide);
        replace(sideboard, onSide, inMain);
        assertEquals(fingerprint(current), target);
        apply(current, f.adapter.sideboard(f.context(3), current));
        assertTrue(main.contains(inMain));
        assertTrue(current.getAllCardsInASinglePool().equals(initial), "Changed registered printings");
        assertNull(f.adapter.sideboard(f.context(3), current));
    }

    @Test
    public void changedPlanRebuildsFromRegistrationInsteadOfPriorTarget() {
        Fixture f = new Fixture(GOBLINS);
        SideboardPlan first = MWC_PLANS.get(GOBLINS);
        SideboardPlan second = new SideboardPlan(Map.of("Ivory Mask", 1), Map.of(ARMAGEDDON, 1));
        PremodernSideboard adapter = f.adapter(PremodernSideboardTest::requirePremodern,
                context -> Optional.of(context.gameNumber() == 2 ? first : second));
        Deck current = f.owner.getDeck();
        apply(current, adapter.sideboard(f.context(2), current));
        apply(current, adapter.sideboard(f.context(3), current));
        assertEquals(current.getMain().countByName("Ivory Mask"), 1);
        assertEquals(current.getMain().countByName(ARMAGEDDON), 2);
        assertEquals(current.getMain().countByName(WRATH), 2);
        assertEquals(current.getMain().countByName("Sphere of Law"), 0);
    }

    @Test
    public void rejectsMissingEntriesAndExcessExitsWithoutMutation() {
        Deck variant = reference(MWC);
        PaperCard armageddon = variant.getMain().find(card -> card.getCardName().equals(ARMAGEDDON));
        variant.getMain().remove(armageddon, 2);
        variant.getMain().add(variant.getMain().find(card -> card.getCardName().equals("Plains")), 2);
        Fixture f = new Fixture(variant, GOBLINS);
        Deck current = f.owner.getDeck();
        var badExit = expectThrows(IllegalArgumentException.class,
                () -> f.adapter.sideboard(f.context(2), current));
        assertTrue(badExit.getMessage().contains("2 × Armageddon from Main, found 1"), badExit.getMessage());

        SideboardPlan badEntry = new SideboardPlan(Map.of("Plains", 1), Map.of(ARMAGEDDON, 1));
        PremodernSideboard adapter = f.adapter(PremodernSideboardTest::requirePremodern,
                context -> Optional.of(badEntry));
        var error = expectThrows(IllegalArgumentException.class, () -> adapter.sideboard(f.context(2), current));
        assertTrue(error.getMessage().contains("1 × Plains from Sideboard, found 0"), error.getMessage());
        assertEquals(fingerprint(current), f.own.sha256());
    }

    @Test
    public void rejectsCurrentDeckSizeAndPrintingDrift() {
        Fixture f = new Fixture(GOBLINS);
        Deck current = f.owner.getDeck();
        PaperCard original = current.getMain().find(card -> card.getCardName().equals(ARMAGEDDON));
        current.getMain().remove(original);
        assertThrows(IllegalArgumentException.class, () -> f.adapter.sideboard(f.context(2), current));
        current.getMain().add(original.getFoiled());
        assertEquals(fingerprint(current), f.own.sha256());
        var error = expectThrows(IllegalArgumentException.class, () -> f.adapter.sideboard(f.context(2), current));
        assertTrue(error.getMessage().contains("printing"), error.getMessage());
    }

    @Test
    public void validatesCandidateOnACopyAndPropagatesRejection() {
        Fixture f = new Fixture(GOBLINS);
        Deck current = f.owner.getDeck();
        SideboardPlan plan = MWC_PLANS.get(GOBLINS);
        PremodernSideboard adapter = f.adapter(copy -> {
            requirePremodern(copy);
            copy.getMain().clear();
        }, context -> Optional.of(plan));
        assertEquals(adapter.sideboard(f.context(2), current).size(), 60);

        PremodernSideboard rejecting = f.adapter(copy -> {
            requirePremodern(copy);
            if (copy.getMain().countByName(WRATH) == 3) {
                throw new IllegalArgumentException("Test validator rejected the candidate");
            }
        }, context -> Optional.of(plan));
        var error = expectThrows(IllegalArgumentException.class, () -> rejecting.sideboard(f.context(2), current));
        assertEquals(error.getMessage(), "Test validator rejected the candidate");
        assertEquals(fingerprint(current), f.own.sha256());
    }

    @Test
    public void rejectsAnIllegalRegistrationBeforeComputingAPlan() {
        Deck illegal = reference(MWC);
        PaperCard banned = StaticData.instance().getCommonCards().getCard("Balance", "4ED", 1);
        assertNotNull(banned);
        replace(illegal.getMain(), illegal.getMain().find(card -> card.getCardName().equals("Plains")), banned);
        var error = expectThrows(IllegalArgumentException.class, () -> new Fixture(illegal, GOBLINS));
        assertEquals(error.getMessage(), "Illegal Premodern deck");

        Deck tooMany = reference(MWC);
        PaperCard wrath = tooMany.getMain().find(card -> card.getCardName().equals(WRATH));
        for (int i = 0; i < 2; i++) {
            replace(tooMany.getMain(), tooMany.getMain().find(card -> card.getCardName().equals("Plains")), wrath);
        }
        var copies = expectThrows(IllegalArgumentException.class, () -> new Fixture(tooMany, GOBLINS));
        assertTrue(copies.getMessage().startsWith("Invalid Constructed deck:"), copies.getMessage());
    }

    private static final class Fixture {
        private final RegisteredPlayer owner;
        private final RegisteredPlayer opponent;
        private final Registration own;
        private final Registration other;
        private final PremodernSideboard adapter;

        private Fixture(String opponentId) {
            this(reference(MWC), opponentId);
        }

        private Fixture(Deck submitted, String opponentId) {
            Deck opposingSubmission = reference(opponentId);
            owner = new RegisteredPlayer(submitted).setPlayer(new LobbyPlayerAi("MWC", null));
            opponent = new RegisteredPlayer(opposingSubmission).setPlayer(new LobbyPlayerAi("Opponent", null));
            own = registration(MWC, submitted);
            other = registration(opponentId, opposingSubmission);
            adapter = new PremodernSideboard(Seat.FIRST, own, owner, PremodernSideboardTest::requirePremodern);
        }

        private PremodernSideboard adapter(Consumer<Deck> validator, SideboardPlan.Policy policy) {
            return new PremodernSideboard(Seat.FIRST, own, owner, validator, policy);
        }

        private SeatContext context(int gameNumber) {
            return new SeatContext(Seat.FIRST, own, other, gameNumber, List.of());
        }

        private Match newMatch() {
            GameRules rules = new GameRules(GameType.Constructed);
            rules.setGamesPerMatch(3);
            return new Match(rules, List.of(owner, opponent), "Premodern sideboard test");
        }
    }

    private static void finish(Match match, RegisteredPlayer winner) {
        assertFalse(match.isMatchOver());
        Game game = match.createGame();
        for (Player player : game.getRegisteredPlayers()) {
            if (winner == null) {
                player.intentionalDraw();
            } else if (player.getRegisteredPlayer() != winner) {
                player.concede();
            }
        }
        game.setGameOver(winner == null ? GameEndReason.Draw : GameEndReason.AllOpponentsLost);
    }

    /** Model Match.prepareAllZones' application of the hook result without starting AI play. */
    private static void apply(Deck deck, List<PaperCard> newMain) {
        assertNotNull(newMain);
        CardPool remaining = deck.getAllCardsInASinglePool();
        for (PaperCard card : newMain) {
            assertTrue(remaining.remove(card), "Returned unregistered printing of " + card.getCardName());
        }
        deck.getMain().clear();
        deck.getMain().add(newMain);
        deck.get(DeckSection.Sideboard).clear();
        deck.get(DeckSection.Sideboard).addAll(remaining);
    }

    private static void replace(CardPool pool, PaperCard original, PaperCard replacement) {
        assertTrue(pool.remove(original));
        pool.add(replacement);
    }

    private static Deck reference(String id) {
        Deck deck = DeckSerializer.fromFile(STRATEGY.resolve("lists").resolve(id + ".dck").toFile());
        assertNotNull(deck, id);
        return deck;
    }

    private static Registration registration(String id, Deck deck) {
        String sha256 = fingerprint(deck);
        DeckProfile profile = new DeckProfile(id, 1, DeckProfile.Status.PILOT_CANDIDATE, sha256, "Fixture guide",
                List.of(), Map.of(), Map.of(), Map.of(), MWC.equals(id) ? MWC_PLANS : Map.of());
        return new Registration(profile, counts(deck.getMain()), counts(deck.get(DeckSection.Sideboard)), sha256);
    }

    private static void requirePremodern(Deck deck) {
        assertNull(DeckFormat.Constructed.getDeckConformanceProblem(deck));
        if (!FModel.getFormats().get("Premodern").isDeckLegal(deck)) {
            throw new IllegalArgumentException("Illegal Premodern deck");
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String fingerprint(Deck deck) {
        StringBuilder canonical = new StringBuilder();
        for (DeckSection section : List.of(DeckSection.Main, DeckSection.Sideboard)) {
            canonical.append('[').append(section.name()).append("]\n");
            counts(deck.get(section)).forEach((name, quantity) ->
                    canonical.append(quantity).append(' ').append(name).append('\n'));
        }
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static Map<String, Integer> counts(CardPool pool) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Map.Entry<PaperCard, Integer> entry : pool) {
            counts.merge(entry.getKey().getCardName(), entry.getValue(), Integer::sum);
        }
        return counts;
    }
}
