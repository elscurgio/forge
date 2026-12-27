package forge.ai.premodern;

import forge.ai.premodern.AuthorizedView.Zone;
import forge.ai.premodern.SeatContext.Seat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** A hypothetical world for the simulator only. Contains no Forge references. */
public record LibrarySample(List<String> hand, List<String> library) {
    public LibrarySample {
        hand = List.copyOf(hand);
        library = List.copyOf(library);
    }

    /**
     * Known outside cards are registered copies whose current location outside the hand and
     * library is authorized and whose original owner is this seat. The caller counts each
     * copy once and excludes created cards. G1 uses the registered main. Later games sample
     * feasible allocations from the registered 75 without using actual exchanges.
     */
    public static LibrarySample draw(AuthorizedView view, Seat seat,
                                     Map<String, Integer> knownOutside, long seed) {
        var context = view.context();
        boolean self = seat == context.seat();
        var registration = self ? context.own() : context.opponent();
        var totals = self ? view.own() : view.opponent();
        var remaining = new TreeMap<>(registration.main());
        if (context.gameNumber() > 1) {
            registration.sideboard().forEach((name, count) -> remaining.merge(name, count, Integer::sum));
        }
        if ((long) totals.handSize() + totals.librarySize() > 60) {
            throw new IllegalArgumentException("Zones exceed a registered main deck");
        }
        int outside = 0;
        for (var entry : knownOutside.entrySet()) {
            int count = entry.getValue();
            subtract(remaining, entry.getKey(), count);
            outside = Math.addExact(outside, count);
        }
        if ((long) outside + totals.handSize() + totals.librarySize() > 60) {
            throw new IllegalArgumentException("Observed copies exceed a registered main deck");
        }

        var hand = new ArrayList<String>();
        var knownUnpositioned = new ArrayList<String>();
        var library = new String[totals.librarySize()];
        int knownLibrary = 0;
        for (var object : view.objects()) {
            if (object.controller() != seat || object.face().isEmpty()
                    || (object.zone() != Zone.HAND && object.zone() != Zone.LIBRARY)) {
                continue;
            }
            String name = object.face().orElseThrow().name();
            subtract(remaining, name, 1);
            if (object.zone() == Zone.HAND) {
                hand.add(name);
            } else {
                knownLibrary++;
                if (object.libraryIndex().isPresent()) {
                    library[object.libraryIndex().getAsInt()] = name;
                } else {
                    knownUnpositioned.add(name);
                }
            }
        }
        int unknownHand = totals.handSize() - hand.size();
        int unknownLibrary = library.length - knownLibrary;
        if (unknownHand < 0 || unknownLibrary < 0) {
            throw new IllegalArgumentException("Observations exceed public zone sizes");
        }

        var pool = new ArrayList<String>();
        remaining.forEach((name, count) -> pool.addAll(Collections.nCopies(count, name)));
        if (unknownHand + unknownLibrary > pool.size()) {
            throw new IllegalArgumentException("Insufficient registered copies");
        }
        var random = new Random(seed);
        Collections.shuffle(pool, random);
        Collections.sort(hand);
        hand.addAll(pool.subList(0, unknownHand));
        Collections.sort(knownUnpositioned);
        knownUnpositioned.addAll(pool.subList(unknownHand, unknownHand + unknownLibrary));
        Collections.shuffle(knownUnpositioned, random);
        int cursor = 0;
        for (int i = 0; i < library.length; i++) {
            if (library[i] == null) {
                library[i] = knownUnpositioned.get(cursor++);
            }
        }
        return new LibrarySample(hand, List.of(library));
    }

    private static void subtract(Map<String, Integer> remaining, String name, int copies) {
        int available = remaining.getOrDefault(name, 0);
        if (copies < 1 || copies > available) {
            throw new IllegalArgumentException("Known copies conflict with the registration");
        }
        remaining.put(name, available - copies);
    }

    @Override
    public String toString() {
        return "LibrarySample[handSize=" + hand.size() + ", librarySize=" + library.size() + "]";
    }
}
