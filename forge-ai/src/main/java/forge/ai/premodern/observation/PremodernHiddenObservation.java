package forge.ai.premodern.observation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import com.google.common.eventbus.Subscribe;

import forge.ai.premodern.AuthorizedView;
import forge.ai.premodern.AuthorizedView.Access;
import forge.ai.premodern.AuthorizedView.Battlefield;
import forge.ai.premodern.AuthorizedView.Face;
import forge.ai.premodern.AuthorizedView.Mana;
import forge.ai.premodern.AuthorizedView.SeenObject;
import forge.ai.premodern.AuthorizedView.StackLine;
import forge.ai.premodern.AuthorizedView.Totals;
import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext;
import forge.ai.premodern.SeatContext.Seat;
import forge.ai.premodern.observation.LibraryRevelations.Lifetime;
import forge.card.MagicColor;
import forge.game.card.CardView;
import forge.game.event.EventValueChangeType;
import forge.game.event.GameEventPlayerPriority;
import forge.game.event.GameEventShuffle;
import forge.game.event.GameEventSnapshotRestored;
import forge.game.event.GameEventSpellResolved;
import forge.game.event.GameEventTurnPhase;
import forge.game.event.GameEventZone;
import forge.game.phase.PhaseType;
import forge.game.player.PlayerView;
import forge.game.spellability.StackItemView;
import forge.game.zone.ZoneType;

/** Owns the Forge notification boundary for hidden zones of one prepared Premodern AI seat. */
public final class PremodernHiddenObservation {
    private static final Comparator<SeenObject> OBSERVABLE_ORDER = Comparator.comparing(SeenObject::zone)
            .thenComparing(SeenObject::controller)
            .thenComparing(SeenObject::faceDown)
            .thenComparing(SeenObject::tapped)
            .thenComparing(object -> object.face().map(Face::name).orElse(""))
            .thenComparing(object -> object.face().map(Face::access).orElse(Access.PUBLIC))
            .thenComparing(object -> object.battlefield().map(Battlefield::owner).orElse(Seat.FIRST))
            .thenComparing(object -> object.battlefield().map(Battlefield::sick).orElse(false))
            .thenComparingInt(object -> object.battlefield().map(Battlefield::damage).orElse(0))
            .thenComparingInt(object -> object.battlefield().map(Battlefield::power).orElse(0))
            .thenComparingInt(object -> object.battlefield().map(Battlefield::toughness).orElse(0))
            .thenComparing(object -> object.battlefield().map(Battlefield::plainState).orElse(false));

    private record Observed(CardView card, SeenObject object) {}

    private final SeatContext context;
    private final PlayerView self;
    private final PlayerView opponent;
    private final LibraryRevelations memory;
    private final Map<Integer, Face> revealedOpponentHand = new HashMap<>();
    private long window;
    private boolean closed;
    private boolean restoring;

    public PremodernHiddenObservation(SeatContext context, PlayerView self, PlayerView opponent) {
        this.context = Objects.requireNonNull(context);
        this.self = Objects.requireNonNull(self);
        this.opponent = Objects.requireNonNull(opponent);
        if (self == opponent) {
            throw new IllegalArgumentException("Expected distinct seats");
        }
        memory = new LibraryRevelations(context.seat());
        memory.openWindow(window);
    }

    public long window() {
        return window;
    }

    /** Only a callback that supplies an ordered top slice can assert a position. */
    public void reveal(ZoneType zone, PlayerView owner, Iterable<CardView> cards,
                       Lifetime lifetime, boolean orderedTop) {
        Seat library = seatOf(owner);
        if (closed || restoring || library == null) {
            return;
        }
        if (zone == ZoneType.Hand && owner == opponent) {
            for (CardView card : cards) {
                if (card.getZone() == ZoneType.Hand && card.getOwner() == owner && !card.isFaceDown()) {
                    revealedOpponentHand.put(card.getId(), new Face(card.getCurrentState().getName(), Access.REVEALED));
                }
            }
            return;
        }
        if (zone != ZoneType.Library) {
            return;
        }
        int index = 0;
        for (CardView card : cards) {
            if (card.getZone() == ZoneType.Library && card.getOwner() == owner && !card.isFaceDown()) {
                memory.reveal(window, context.seat(), library, card.getId(),
                        orderedTop ? OptionalInt.of(index) : OptionalInt.empty(), lifetime,
                        () -> card.getCurrentState().getName());
            }
            index++;
        }
    }

    /** Read public objects and the seat's own hand. Knowledge of other hidden zones comes from notifications. */
    public AuthorizedView snapshot(int turn, PhaseType phase, PlayerView active, Iterable<StackItemView> stack) {
        if (closed || restoring || seatOf(active) == null) {
            throw new IllegalStateException("No active Premodern observation window");
        }
        var observed = new ArrayList<Observed>();
        for (CardView card : self.getCards(ZoneType.Hand)) {
            if (card.getZone() == ZoneType.Hand && !card.isFaceDown() && card.canBeShownTo(self)) {
                observed.add(new Observed(card, new SeenObject(0, context.seat(), Zone.HAND,
                        Optional.of(new Face(card.getCurrentState().getName(), Access.OWN)),
                        false, false, OptionalInt.empty())));
            }
        }
        for (PlayerView holder : List.of(self, opponent)) {
            collectPublicZone(holder, ZoneType.Battlefield, Zone.BATTLEFIELD, observed);
            collectPublicZone(holder, ZoneType.Exile, Zone.EXILE, observed);
        }

        observed.sort(Comparator.comparing(Observed::object, OBSERVABLE_ORDER));
        // Graveyard order can affect a spell. Keep the order supplied by Forge.
        for (PlayerView holder : List.of(self, opponent)) {
            collectPublicZone(holder, ZoneType.Graveyard, Zone.GRAVEYARD, observed);
        }
        var objects = new ArrayList<SeenObject>();
        var objectRanks = new HashMap<Integer, Integer>();
        for (Observed entry : observed) {
            var object = entry.object();
            int rank = objects.size();
            objectRanks.put(entry.card().getId(), rank);
            objects.add(new SeenObject(rank, object.controller(), object.zone(), object.face(),
                    object.tapped(), object.faceDown(), OptionalInt.empty(), object.battlefield()));
        }

        var stackItems = new ArrayList<StackItemView>();
        stack.forEach(stackItems::add);
        var stackRanks = new HashMap<Integer, Integer>();
        for (StackItemView item : stackItems) {
            Seat activator = seatOf(item.getActivatingPlayer());
            if (activator == null) {
                throw new IllegalStateException("Stack item from outside the Premodern duel");
            }
            CardView source = item.getSourceCard();
            ZoneType zone = source == null ? null : source.getZone();
            boolean publicSource = zone == ZoneType.Stack || zone == ZoneType.Battlefield
                    || zone == ZoneType.Graveyard || zone == ZoneType.Exile;
            // Never infer a hidden source's identity from the stack description or the rules object.
            Optional<Face> face = publicSource ? visibleFace(source) : Optional.empty();
            int rank = objects.size();
            stackRanks.put(item.getId(), rank);
            if (zone == ZoneType.Stack) {
                objectRanks.putIfAbsent(source.getId(), rank);
            }
            objects.add(new SeenObject(rank, activator, Zone.STACK, face, false,
                    publicSource && source.isFaceDown(), OptionalInt.empty()));
        }
        var stackLines = stackItems.stream().map(item -> stackLine(item, objectRanks, stackRanks)).toList();
        return appendTo(new AuthorizedView(context, window, turn, phase.name(), seatOf(active),
                totals(self), totals(opponent), objects, stackLines));
    }

    private StackLine stackLine(StackItemView item, Map<Integer, Integer> objectRanks, Map<Integer, Integer> stackRanks) {
        var cards = new ArrayList<Integer>();
        var players = new ArrayList<Seat>();
        var items = new ArrayList<Integer>();
        int opaque = 0;
        var cardTargets = item.getTargetCards();
        if (cardTargets != null) {
            for (CardView card : cardTargets) {
                Integer rank = objectRanks.get(card.getId());
                if (rank == null) {
                    opaque++;
                } else {
                    cards.add(rank);
                }
            }
        }
        var playerTargets = item.getTargetPlayers();
        if (playerTargets != null) {
            for (PlayerView target : playerTargets) {
                Seat seat = seatOf(target);
                if (seat == null) {
                    opaque++;
                } else {
                    players.add(seat);
                }
            }
        }
        var stackTargets = item.getTargetStackItems();
        if (stackTargets != null) {
            for (StackItemView target : stackTargets) {
                Integer rank = stackRanks.get(target.getId());
                if (rank == null) {
                    opaque++;
                } else {
                    items.add(rank);
                }
            }
        }
        return new StackLine(stackRanks.get(item.getId()), item.isAbility(), item.isTrigger(),
                cards, items, players, opaque);
    }

    private void collectPublicZone(PlayerView holder, ZoneType source, Zone destination, List<Observed> objects) {
        for (CardView card : holder.getCards(source)) {
            if (card.getZone() != source) {
                continue;
            }
            Seat controller = seatOf(source == ZoneType.Battlefield ? card.getController() : holder);
            if (controller == null) {
                throw new IllegalStateException("Public object from outside the Premodern duel");
            }
            var face = visibleFace(card);
            Optional<Battlefield> facts = Optional.empty();
            if (source == ZoneType.Battlefield && face.isPresent() && face.get().access() == Access.PUBLIC) {
                Seat owner = seatOf(card.getOwner());
                if (owner != null) {
                    var state = card.getCurrentState();
                    boolean plain = !card.isToken() && !card.isPhasedOut()
                            && (card.getCounters() == null || card.getCounters().isEmpty())
                            && card.getEntityAttachedTo() == null;
                    facts = Optional.of(new Battlefield(owner, card.hasSickness(), card.getDamage(),
                            state.getPower(), state.getToughness(), plain));
                }
            }
            objects.add(new Observed(card, new SeenObject(0, controller, destination, face,
                    source == ZoneType.Battlefield && card.isTapped(), card.isFaceDown(), OptionalInt.empty(), facts)));
        }
    }

    private Optional<Face> visibleFace(CardView card) {
        if (!card.canBeShownTo(self)) {
            return Optional.empty();
        }
        if (!card.isFaceDown()) {
            return Optional.of(new Face(card.getCurrentState().getName(), Access.PUBLIC));
        }
        if (!card.canFaceDownBeShownTo(self)) {
            return Optional.empty();
        }
        Access access = card.getController() == self
                && (card.getZone() == ZoneType.Battlefield || card.getZone() == ZoneType.Stack)
                ? Access.OWN : Access.EFFECT;
        return Optional.of(new Face(card.getAlternateState().getName(), access));
    }

    private static Totals totals(PlayerView player) {
        var mana = new Mana(player.getMana(MagicColor.WHITE), player.getMana(MagicColor.BLUE),
                player.getMana(MagicColor.BLACK), player.getMana(MagicColor.RED), player.getMana(MagicColor.GREEN),
                player.getMana(MagicColor.COLORLESS));
        return new Totals(player.getLife(), player.getZoneSize(ZoneType.Hand), player.getZoneSize(ZoneType.Library), mana);
    }

    /** Append hidden-zone facts from notifications without inspecting a live zone. */
    public AuthorizedView appendTo(AuthorizedView base) {
        if (closed || restoring || base.context() != context || base.window() != window) {
            throw new IllegalArgumentException("Foreign or stale observation window");
        }
        var objects = new ArrayList<>(base.objects());
        if (objects.stream().anyMatch(o -> o.zone() == AuthorizedView.Zone.LIBRARY)) {
            throw new IllegalArgumentException("Library observations are already present");
        }
        int firstRank = Math.addExact(objects.stream().mapToInt(AuthorizedView.SeenObject::rank).max().orElse(-1), 1);
        if (objects.stream().anyMatch(o -> o.zone() == AuthorizedView.Zone.HAND
                && o.controller() != context.seat())) {
            throw new IllegalArgumentException("Opponent hand observations are already present");
        }
        var libraryObjects = memory.snapshot(firstRank);
        objects.addAll(libraryObjects);
        int rank = Math.addExact(firstRank, libraryObjects.size());
        var faces = revealedOpponentHand.values().stream().sorted(Comparator.comparing(Face::name)).toList();
        for (Face face : faces) {
            objects.add(new SeenObject(rank++, seatOf(opponent), AuthorizedView.Zone.HAND,
                    Optional.of(face), false, false, OptionalInt.empty()));
        }
        return new AuthorizedView(context, window, base.turn(), base.phase(), base.active(),
                base.own(), base.opponent(), objects, base.stack());
    }

    @Subscribe
    public void shuffled(GameEventShuffle event) {
        invalidate(event.player());
    }

    @Subscribe
    public void zoneChanged(GameEventZone event) {
        if (event.zoneType() == ZoneType.Library) {
            // A change to an unknown library can shift positions. Never inspect event.card().
            invalidate(event.player());
        } else if (!closed && !restoring && event.zoneType() == ZoneType.Hand && event.player() == opponent) {
            if (event.mode() == EventValueChangeType.Removed && event.card() != null) {
                // An opaque handle can expire an observation. Never read a face from a zone event.
                revealedOpponentHand.remove(event.card().getId());
            } else if (event.mode() != EventValueChangeType.Added) {
                revealedOpponentHand.clear();
            }
        }
    }

    @Subscribe
    public void resolved(GameEventSpellResolved event) {
        advance();
    }

    @Subscribe
    public void priority(GameEventPlayerPriority event) {
        advance();
    }

    @Subscribe
    public void phase(GameEventTurnPhase event) {
        advance();
    }

    @Subscribe
    public void snapshotRestored(GameEventSnapshotRestored event) {
        if (closed) {
            return;
        }
        if (event.start()) {
            clearObservations();
            advance();
        }
        restoring = event.start();
    }

    public void close() {
        clearObservations();
        closed = true;
    }

    private void clearObservations() {
        revealedOpponentHand.clear();
        memory.invalidateLibrary(Seat.FIRST);
        memory.invalidateLibrary(Seat.SECOND);
    }

    private void advance() {
        if (!closed) {
            memory.openWindow(++window);
        }
    }

    private void invalidate(PlayerView player) {
        Seat seat = seatOf(player);
        if (!closed && seat != null) {
            memory.invalidateLibrary(seat);
        }
    }

    private Seat seatOf(PlayerView player) {
        if (player == self) {
            return context.seat();
        }
        return player == opponent ? Seat.values()[1 - context.seat().ordinal()] : null;
    }
}
