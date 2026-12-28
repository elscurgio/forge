package forge.ai.premodern;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

import com.google.gson.Gson;

import forge.GuiDesktop;
import forge.StaticData;
import forge.ai.LobbyPlayerAi;
import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Battlefield;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.Mana;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.StackLine;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext.Seat;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.LandAbility;
import forge.game.zone.ZoneType;
import forge.gui.GuiBase;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.model.FModel;
import forge.util.MyRandom;

/** First Forge worker path: one successor per basic-land play or pass on an empty G1 opening board. */
public final class PremodernOpeningSimulator implements Simulator, AutoCloseable {
    private static final Gson JSON = new Gson();
    static final Set<String> BASIC_LANDS = Set.of("Plains", "Island", "Swamp", "Mountain", "Forest",
            "Snow-Covered Plains", "Snow-Covered Island", "Snow-Covered Swamp",
            "Snow-Covered Mountain", "Snow-Covered Forest");

    private record Fact(int rank, Seat seat, Zone zone, String name, Access access, boolean tapped,
                        Integer position, Battlefield battlefield) {}
    private record Input(SeatContext context, long window, int turn, String phase, Seat active,
                         Totals own, Totals opponent, List<Fact> facts, List<StackLine> stack,
                         List<Action> actions, long seed, int budget) {}
    record Score(Action.Key key, int value) {}
    record Output(List<Score> scores, int successors, boolean complete) {}

    private final IsolatedProcessSimulator transport;

    /** scratchHome must be a dedicated directory outside the user's Forge profile. */
    public PremodernOpeningSimulator(Path scratchHome, Duration timeout) {
        String home = scratchHome.toAbsolutePath().toString();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        List<String> command = List.of(java, "-Djava.awt.headless=true", "-Duser.home=" + home,
                "-cp", classpath, PremodernOpeningSimulator.class.getName());
        transport = new IsolatedProcessSimulator(command, new OpeningCodec(), timeout,
                Map.of("APPDATA", home, "LOCALAPPDATA", home));
    }

    @Override
    public Evaluation evaluate(Request request) {
        var decision = request.decision();
        var view = decision.view();
        if (!supports(view, decision.options()) && !PremodernCombatSearch.supports(view, decision.options())
                && !PremodernStackSearch.supports(view, decision.options())) {
            return request.result(Map.of(), 0, false);
        }
        return transport.evaluate(request);
    }

    private static boolean supports(AuthorizedView view, List<Action> options) {
        Seat own = view.context().seat();
        if (view.context().gameNumber() != 1 || view.turn() != 1 || view.active() != own
                || !PhaseType.MAIN1.name().equals(view.phase())
                || !view.own().mana().equals(Mana.EMPTY) || !view.opponent().mana().equals(Mana.EMPTY)
                || view.own().handSize() + view.own().librarySize() != 60
                || view.opponent().handSize() + view.opponent().librarySize() != 60
                || view.objects().stream().anyMatch(object -> object.zone() != Zone.HAND || object.face().isEmpty())
                || view.objects().stream().filter(object -> object.controller() == own).count() != view.own().handSize()) {
            return false;
        }
        for (Action option : options) {
            if (option.kind() == Action.Kind.PASS) {
                continue;
            }
            if (option.kind() != Action.Kind.PLAY || option.x() != 0 || !option.modes().isEmpty()
                    || !option.payments().isEmpty() || !option.targets().isEmpty()
                    || view.objects().stream().noneMatch(object -> object.controller() == own
                        && object.rank() == option.key().rank() && object.face().orElseThrow().access() == Access.OWN
                        && option.key().value().equals(object.face().orElseThrow().name())
                        && BASIC_LANDS.contains(option.key().value()))) {
                return false;
            }
        }
        return true;
    }

    private static final class OpeningCodec implements IsolatedProcessSimulator.Codec {
        @Override
        public String encode(Request request) {
            var view = request.decision().view();
            var facts = view.objects().stream().map(object -> {
                var face = object.face().orElseThrow();
                Integer position = object.libraryIndex().isPresent() ? object.libraryIndex().getAsInt() : null;
                return new Fact(object.rank(), object.controller(), object.zone(), face.name(), face.access(),
                        object.tapped(), position, object.battlefield().orElse(null));
            }).toList();
            return JSON.toJson(new Input(view.context(), view.window(), view.turn(), view.phase(), view.active(),
                    view.own(), view.opponent(), facts, view.stack(), request.decision().options(), request.seed(),
                    request.successorBudget()));
        }

        @Override
        public IsolatedProcessSimulator.Reply decode(String payload) {
            if (payload.startsWith("!")) {
                throw new IllegalStateException("Premodern Forge worker failed: " + payload.substring(1));
            }
            var result = JSON.fromJson(payload, Output.class);
            Map<Action.Key, Integer> scores = new LinkedHashMap<>();
            for (Score score : result.scores()) {
                if (scores.putIfAbsent(score.key(), score.value()) != null) {
                    throw new IllegalArgumentException("Duplicate worker score");
                }
            }
            return new IsolatedProcessSimulator.Reply(scores, result.successors(), result.complete());
        }
    }

    @Override
    public void close() {
        transport.close();
    }

    public static void main(String[] args) throws Exception {
        var protocol = System.out;
        System.setOut(System.err);
        GuiBase.setUsingAppDirectory(true);
        GuiBase.setInterface(new GuiDesktop());
        FModel.initialize(null, preferences -> {
            preferences.setPref(FPref.LOAD_CARD_SCRIPTS_LAZILY, false);
            preferences.setPref(FPref.UI_LANGUAGE, "en-US");
            return null;
        });

        var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = input.readLine()) != null) {
            int separator = line.indexOf('\t');
            if (separator <= 0) {
                throw new IllegalArgumentException("Invalid opening worker request");
            }
            long id = Long.parseLong(line.substring(0, separator));
            var request = JSON.fromJson(line.substring(separator + 1), Input.class);
            try {
                protocol.println(id + "\t" + JSON.toJson(simulate(request)));
            } catch (RuntimeException failure) {
                // Return only the fault type and code location. An exception message can contain private faces.
                var frame = failure.getStackTrace()[0];
                protocol.println(id + "\t!" + failure.getClass().getSimpleName() + " at "
                        + frame.getClassName() + ":" + frame.getLineNumber());
            }
            protocol.flush();
        }
    }

    private static Output simulate(Input input) {
        Seat self = input.context().seat();
        Seat other = self == Seat.FIRST ? Seat.SECOND : Seat.FIRST;
        var objects = input.facts().stream().map(card -> new SeenObject(card.rank(), card.seat(),
                card.zone(), Optional.of(new Face(card.name(), card.access())), card.tapped(), false,
                card.position() == null ? OptionalInt.empty() : OptionalInt.of(card.position()),
                Optional.ofNullable(card.battlefield()))).toList();
        var view = new AuthorizedView(input.context(), input.window(), input.turn(), input.phase(),
                input.active(), input.own(), input.opponent(), objects, input.stack());
        if (PremodernStackSearch.supports(view, input.actions())) {
            return PremodernStackSearch.evaluate(view, input.actions(), input.seed(), input.budget());
        }
        if (PremodernCombatSearch.supports(view, input.actions())) {
            return PremodernCombatSearch.evaluate(view, input.actions(), input.seed(), input.budget());
        }
        if (!supports(view, input.actions())) {
            return new Output(List.of(), 0, false);
        }

        // Sample once per seat and reuse that world and the engine seed for every alternative.
        var ownWorld = LibrarySample.draw(view, self, Map.of(), input.seed());
        var otherWorld = LibrarySample.draw(view, other, Map.of(), input.seed() ^ Long.MIN_VALUE);
        var scores = new ArrayList<Score>();
        for (Action action : input.actions().stream().limit(input.budget()).toList()) {
            MyRandom.setRandom(new Random(input.seed()));
            Game game = createGame();
            Player own = game.getPlayers().get(1);
            Player opponent = game.getPlayers().get(0);
            fill(own, ownWorld, input.own().life());
            fill(opponent, otherWorld, input.opponent().life());

            if (action.kind() == Action.Kind.PLAY) {
                Card land = own.getCardsIn(ZoneType.Hand).stream()
                        .filter(card -> card.getName().equals(action.key().value())).findFirst().orElseThrow();
                var play = new LandAbility(land, land.getCurrentState());
                play.setActivatingPlayer(own);
                if (!land.isBasicLand() || !play.canPlay()) {
                    continue;
                }
                play.resolve();
                if (own.getLandsPlayedThisTurn() != 1 || own.getLandsInPlay().isEmpty()) {
                    continue;
                }
            }
            // A pass leaves the position unchanged at this one-successor horizon.
            scores.add(new Score(action.key(), own.getLandsInPlay().size()));
        }
        return new Output(scores, Math.min(input.budget(), input.actions().size()),
                scores.size() == input.actions().size());
    }

    static Game createGame() {
        var seats = List.of(new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("Opponent", Set.of())),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("Seat", Set.of())));
        var rules = new GameRules(GameType.Constructed);
        var game = new Game(seats, rules, new Match(rules, seats, "Premodern simulation"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(1), 1);
        game.getPhaseHandler().onStackResolved();
        return game;
    }

    static void fill(Player player, LibrarySample world, int life) {
        player.setLife(life, null);
        world.hand().forEach(name -> add(player, name, ZoneType.Hand));
        world.library().forEach(name -> add(player, name, ZoneType.Library));
    }

    static Card add(Player player, String name, ZoneType zone) {
        var cards = FModel.getMagicDb().getCommonCards();
        var paper = cards.getCard(name);
        if (paper == null) {
            StaticData.instance().attemptToLoadCard(name);
            paper = cards.getCard(name);
        }
        if (paper == null) {
            throw new IllegalArgumentException("Unknown card in Premodern simulation");
        }
        var card = Card.fromPaperCard(paper, player);
        card.setGameTimestamp(player.getGame().getNextTimestamp());
        player.getZone(zone).add(card);
        return card;
    }
}
