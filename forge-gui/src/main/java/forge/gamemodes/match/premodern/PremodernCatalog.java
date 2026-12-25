package forge.gamemodes.match.premodern;

import forge.ai.premodern.Registration;
import forge.deck.Deck;

/** Pre-match adapter only. Never bind a mutable post-board deck as an opponent declaration. */
public interface PremodernCatalog {
    /** Return an independent copy, including the original printings. */
    Deck referenceDeck(String profileId);

    /** Validate the actual submission or throw IllegalArgumentException identifying the broken rule. */
    Registration bind(String profileId, Deck submitted);
}
