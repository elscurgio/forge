package forge.ai.premodern;

import java.io.File;
import org.testng.annotations.Test;
import forge.ai.AITest;
import forge.ai.ability.DamageDealAi;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.deck.io.DeckSerializer;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;
import static org.testng.Assert.*;

public class PremodernSparringTest extends AITest {
    @Test
    public void tournamentLists() {
        for (String file : new String[]{"Sligh", "Moneyball_Black"}) {
            Deck deck = DeckSerializer.fromFile(new File(ForgeConstants.RES_DIR
                    + "career/premodern/decks/" + file + ".dck"));
            assertEquals(deck.getMain().countAll(), 60, file);
            assertEquals(deck.get(DeckSection.Sideboard).countAll(), 15, file);
            assertTrue(FModel.getFormats().get("Premodern").isDeckLegal(deck), file);
        }
    }

    @Test
    public void burnPrefersLethalOverCreature() {
        for (String name : new String[]{"Lightning Bolt", "Fireblast", "Incinerate"}) {
            Game game = initAndCreateGame();
            Player ai = game.getPlayers().get(1);
            Player opp = game.getPlayers().get(0);
            addCard("Grizzly Bears", opp);
            int damage = name.equals("Fireblast") ? 4 : 3;
            opp.setLife(damage, null);
            SpellAbility spell = addCardToZone(name, ai, ZoneType.Hand).getFirstSpellAbility();
            spell.setActivatingPlayer(ai);
            assertTrue(DamageDealAi.chooseBurnTargets(ai, spell, damage), name);
            assertTrue(spell.getTargets().contains(opp), name);
        }
    }

    @Test
    public void therapyUsesRevealedHand() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opp = game.getPlayers().get(0);
        addCards("Grizzly Bears", 3, opp);
        CardCollection shown = new CardCollection();
        shown.add(addCardToZone("Counterspell", opp, ZoneType.Hand));
        shown.add(addCardToZone("Counterspell", opp, ZoneType.Hand));
        shown.add(addCardToZone("Island", opp, ZoneType.Hand));
        for (int i = 0; i < 4; i++) {
            addCardToZone("Lightning Bolt", opp, ZoneType.Hand);
        }
        Card therapy = addCardToZone("Cabal Therapy", ai, ZoneType.Hand);
        SpellAbility spell = therapy.getFirstSpellAbility();
        spell.setActivatingPlayer(ai);
        spell.getSubAbility().getTargets().add(opp);
        assertEquals(ai.getController().chooseCardName(spell, f -> true, "Card.nonLand", ""), "Grizzly Bears");
        ai.getController().reveal(shown, ZoneType.Hand, opp, "", false);
        assertEquals(ai.getController().chooseCardName(spell, f -> true, "Card.nonLand", ""), "Counterspell");
    }
}
