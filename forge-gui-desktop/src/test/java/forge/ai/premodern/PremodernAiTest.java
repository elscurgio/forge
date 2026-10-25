package forge.ai.premodern;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.function.BooleanSupplier;
import java.util.List;

import com.google.common.eventbus.Subscribe;

import forge.ai.AITest;
import forge.ai.PlayerControllerAi;
import forge.card.CardStateName;
import forge.card.mana.ManaCost;
import forge.card.mana.ManaCostShard;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.event.GameEvent;
import forge.game.event.GameEventLandPlayed;
import forge.game.event.GameEventSpellAbilityCast;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.zone.ZoneType;

/**
 * Base for the Premodern AI tests: a generic board where most cards have something to do, and a round (the AI's
 * turn, then the opponent's) that records what the AI cast or activated from a card.
 */
public abstract class PremodernAiTest extends AITest {
    protected static final String[] BASICS = {"Plains", "Island", "Swamp", "Mountain", "Forest"};

    /** What the AI did with one card during a round. */
    public static final class Round {
        public int cast, activated, played;
        public final List<String> log = new ArrayList<>();
    }

    /**
     * Variants of {@link #boardFor}: GENERIC starts on the AI's turn; DEFENSE starts on the opponent's turn with the AI
     * at 12 life; ATTACK leaves the opponent at 7 life with only Llanowar Elves to block; GRAVEYARD fills both
     * graveyards and the AI's hand.
     */
    public enum Variant { GENERIC, DEFENSE, ATTACK, GRAVEYARD }

    /**
     * A board sized for one card: the AI's lands pay for the card and for each of its abilities (at least seven lands,
     * more for X costs), with Grizzly Bears, Serra Angel and Wall of Stone, a basic and a creature it can't cast in hand, Hill Giant
     * and Lightning Bolt in its graveyard. The opponent has seven lands (one of each basic, a Mountain and an Island),
     * Hill Giant, Llanowar Elves and Craw Wurm ready to attack, Glorious Anthem, Howling Mine, and Shock, Giant Growth
     * and Grizzly Bears in hand. Both libraries have twenty cards. The card is in the AI's hand, or on its battlefield
     * ready to use.
     */
    protected Game boardFor(String name, boolean onBattlefield) {
        return boardFor(name, onBattlefield, Variant.GENERIC);
    }

    /** {@link #boardFor(String, boolean)} changed by a {@link Variant}. */
    protected Game boardFor(String name, boolean onBattlefield, Variant variant) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card card = addCardToZone(name, ai, onBattlefield ? ZoneType.Battlefield : ZoneType.Hand);
        card.setSickness(false);
        int[] pips = new int[5];
        int total = 7;
        for (SpellAbility sa : card.getAllSpellAbilities()) {
            if (sa.getPayCosts() == null || !sa.getPayCosts().hasManaCost()) {
                continue;
            }
            ManaCost cost = sa.getPayCosts().getTotalMana();
            int[] need = new int[5];
            for (ManaCostShard shard : cost) {
                for (int c = 0; c < 5; c++) {
                    if ((shard.getColorMask() & (1 << c)) != 0) {
                        need[c]++;
                        break;
                    }
                }
            }
            for (int c = 0; c < 5; c++) {
                pips[c] = Math.max(pips[c], need[c]);
            }
            total = Math.max(total, cost.getCMC() + 1 + (cost.countX() > 0 ? 3 : 0));
        }
        int colored = 0;
        for (int c = 0; c < 5; c++) {
            addCards(BASICS[c], pips[c], ai);
            colored += pips[c];
        }
        // the rest in the card's colors, or in every color for a colorless card
        List<String> fill = new ArrayList<>();
        for (int c = 0; c < 5; c++) {
            if (card.getColor().hasAnyColor(1 << c)) {
                fill.add(BASICS[c]);
            }
        }
        if (fill.isEmpty()) {
            fill = List.of(BASICS);
        }
        for (int i = 0; colored + i < total; i++) {
            addCard(fill.get(i % fill.size()), ai);
        }
        for (String basic : BASICS) {
            addCard(basic, opponent);
        }
        addCard("Mountain", opponent);
        addCard("Island", opponent);
        addCard("Grizzly Bears", ai).setSickness(false);
        addCard("Serra Angel", ai).setSickness(false);
        addCard("Wall of Stone", ai);
        if (variant != Variant.ATTACK) {
            addCard("Hill Giant", opponent).setSickness(false);
            addCard("Craw Wurm", opponent).setSickness(false);
        }
        addCard("Llanowar Elves", opponent).setSickness(false);
        addCard("Glorious Anthem", opponent);
        addCard("Howling Mine", opponent);
        addCardToZone(fill.get(0), ai, ZoneType.Hand);
        addCardToZone(fodder(pips, fill), ai, ZoneType.Hand);
        addCardToZone("Hill Giant", ai, ZoneType.Graveyard);
        addCardToZone("Lightning Bolt", ai, ZoneType.Graveyard);
        addCardToZone("Shock", opponent, ZoneType.Hand);
        addCardToZone("Giant Growth", opponent, ZoneType.Hand);
        addCardToZone("Grizzly Bears", opponent, ZoneType.Hand);
        fillLibrary(ai, 20);
        fillLibrary(opponent, 20);
        switch (variant) {
            case DEFENSE -> ai.setLife(12, null);
            case ATTACK -> opponent.setLife(7, null);
            case GRAVEYARD -> {
                for (String c : new String[] {"Serra Angel", "Grizzly Bears", "Craw Wurm", "Giant Growth", "Forest", "Island"}) {
                    addCardToZone(c, ai, ZoneType.Graveyard);
                }
                for (String c : new String[] {"Shock", "Grizzly Bears", "Mountain", "Deep Analysis", "Hill Giant"}) {
                    addCardToZone(c, opponent, ZoneType.Graveyard);
                }
                addCardToZone("Grizzly Bears", ai, ZoneType.Hand);
                addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
            }
            default -> { }
        }
        return game;
    }

    /**
     * A card for the AI's hand that it can't cast and may discard: a creature needing two mana of a color its lands don't
     * make (Craw Wurm first), or Colossus of Sardia when its lands make every color.
     */
    private static String fodder(int[] pips, List<String> fill) {
        String[] creatures = {"Craw Wurm", "Shivan Dragon", "Sengir Vampire", "Serra Angel", "Air Elemental"};
        int[] colors = {4, 3, 2, 0, 1};
        for (int i = 0; i < creatures.length; i++) {
            if (pips[colors[i]] == 0 && !fill.contains(BASICS[colors[i]])) {
                return creatures[i];
            }
        }
        return "Colossus of Sardia";
    }

    /** The AI's decision for each spell of the card named {@code name} in its hand, for failure messages. */
    protected String decisionFor(Game game, String name) {
        Player ai = game.getPlayers().get(1);
        StringBuilder sb = new StringBuilder();
        for (Card c : ai.getCardsIn(ZoneType.Hand)) {
            if (!c.getName().equals(name)) {
                continue;
            }
            for (SpellAbility sa : c.getAllSpellAbilities()) {
                if (sa.isSpell()) {
                    sa.setActivatingPlayer(ai);
                    sb.append(((PlayerControllerAi) ai.getController()).getAi().canPlaySa(sa)).append(' ');
                }
            }
        }
        return sb.toString().trim();
    }

    /** Records every spell cast and ability activated by the AI from cards named {@code name}. */
    protected Round record(Game game, String name) {
        Player ai = game.getPlayers().get(1);
        Round round = new Round();
        game.subscribeToEvents(new Object() {
            @Subscribe
            public void receive(GameEvent ev) {
                if (ev instanceof GameEventLandPlayed l && l.land().getName().equals(name) && l.player().getId() == ai.getId()) {
                    round.played++;
                }
                // a face-down spell (morph) hides its name, so look at the card itself
                Card host = ev instanceof GameEventSpellAbilityCast c0 && c0.sa().getHostCard() != null
                        ? game.findById(c0.sa().getHostCard().getId()) : null;
                if (ev instanceof GameEventSpellAbilityCast c && !c.si().isTrigger() && host != null
                        && host.getState(CardStateName.Original).getName().equals(name)
                        && host.getController() != null && host.getController().equals(ai)) {
                    if (c.sa().isSpell()) {
                        round.cast++;
                    } else {
                        round.activated++;
                    }
                    if (round.log.size() < 4) {
                        Player opponent = game.getPlayers().get(0);
                        // a spell cast in response shows what it answers
                        String answers = "";
                        Iterator<SpellAbilityStackInstance> stack = game.getStack().iterator();
                        if (stack.hasNext()) {
                            stack.next();
                            if (stack.hasNext()) {
                                answers = " [answers " + stack.next().getSourceCard().getName() + "]";
                            }
                        }
                        round.log.add((game.getPhaseHandler().isPlayerTurn(ai) ? "" : "opp:") + game.getPhaseHandler().getPhase()
                                + " (" + ai.getLife() + "/" + opponent.getLife() + ")" + answers
                                + ": " + c.sa().getDescription() + (c.targetDescription() == null ? "" : " -> " + c.targetDescription()));
                    }
                }
            }
        });
        return round;
    }

    /** Plays from the AI's first main phase until the start of its next turn, at most {@code maxSteps} steps. */
    protected boolean playRound(Game game, int maxSteps) {
        return playRound(game, maxSteps, () -> false);
    }

    /** {@link #playRound(Game, int)} that stops as soon as {@code done} holds. */
    protected boolean playRound(Game game, int maxSteps, BooleanSupplier done) {
        return playRound(game, game.getPlayers().get(1), maxSteps, done);
    }

    /** Plays from {@code first}'s first main phase until its next turn starts, or until {@code done} holds. */
    protected boolean playRound(Game game, Player first, int maxSteps, BooleanSupplier done) {
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, first);
        game.getAction().checkStateEffects(true);
        boolean passed = false;
        for (int steps = 0; steps < maxSteps && !game.isGameOver(); steps++) {
            game.getPhaseHandler().mainLoopStep();
            if (done.getAsBoolean()) {
                return true;
            }
            if (game.getPhaseHandler().getPlayerTurn() != first) {
                passed = true;
            } else if (passed) {
                return true;
            }
            if (Thread.currentThread().isInterrupted()) {
                return false;
            }
        }
        return game.isGameOver();
    }

    /** {@link #boardFor} with one round played, or until the AI casts the card (from hand) or activates it (on the battlefield). */
    protected Round useRound(String name, boolean onBattlefield) {
        return useRound(name, onBattlefield, Variant.GENERIC);
    }

    /** {@link #useRound(String, boolean)} on a {@link Variant} of the board (from the opponent's turn for DEFENSE). */
    protected Round useRound(String name, boolean onBattlefield, Variant variant) {
        Game game = boardFor(name, onBattlefield, variant);
        Round round = record(game, name);
        Player first = variant == Variant.DEFENSE ? game.getPlayers().get(0) : game.getPlayers().get(1);
        playRound(game, first, 3000, () -> onBattlefield ? round.activated > 0 : round.cast > 0 || round.played > 0 || round.activated > 0);
        return round;
    }

    /** {@link #boardFor} with one round played. */
    protected Round genericRound(String name, boolean onBattlefield) {
        return variantRound(name, onBattlefield, Variant.GENERIC);
    }

    /** {@link #boardFor(String, boolean, Variant)} with one round played, from the opponent's turn for DEFENSE. */
    protected Round variantRound(String name, boolean onBattlefield, Variant variant) {
        Game game = boardFor(name, onBattlefield, variant);
        Player ai = game.getPlayers().get(1);
        Round round = record(game, name);
        playRound(game, variant == Variant.DEFENSE ? game.getPlayers().get(0) : ai, 3000, () -> false);
        Player opponent = game.getPlayers().get(0);
        round.log.add((round.played > 0 ? "played; " : "") + "end " + ai.getLife() + "/" + opponent.getLife() + " bf " + ai.getCardsIn(ZoneType.Battlefield).size()
                + "/" + opponent.getCardsIn(ZoneType.Battlefield).size() + " hand " + ai.getCardsIn(ZoneType.Hand).size()
                + " lib " + ai.getCardsIn(ZoneType.Library).size());
        return round;
    }
}
