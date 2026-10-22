package forge.ai.invasion;

import java.util.List;

import forge.ai.AITest;
import forge.ai.ComputerUtilCard;
import forge.card.MagicColor;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** The AI never reads an opponent's hidden hand or library when it picks a color or a card name. */
public class KnownCardsAiTest extends AITest {

    @Test
    public void testOpponentHandIsNotKnown() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);

        Card bears = addCard("Grizzly Bears", opponent);
        Card bolt = addCardToZone("Lightning Bolt", opponent, ZoneType.Hand);
        Card dragon = addCardToZone("Shivan Dragon", opponent, ZoneType.Library);
        Card ownHand = addCardToZone("Counterspell", ai, ZoneType.Hand);

        CardCollectionView known = ComputerUtilCard.getCardsKnownTo(ai, game.getPlayers());
        AssertJUnit.assertTrue(known.contains(bears));
        AssertJUnit.assertTrue(known.contains(ownHand));
        AssertJUnit.assertFalse(known.contains(bolt));
        AssertJUnit.assertFalse(known.contains(dragon));
    }

    @Test
    public void testAddleNamesAColorTheAiHasSeen() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);

        Card addle = addCardToZone("Addle", ai, ZoneType.Hand);
        addCards("Swamp", 2, ai);
        addCard("Grizzly Bears", opponent);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Lightning Bolt", opponent, ZoneType.Hand);
            addCardToZone("Shivan Dragon", opponent, ZoneType.Library);
        }

        SpellAbility sa = addle.getSpellAbilities().stream().filter(s -> s.hasParam("AILogic")).findFirst().get();
        sa.setActivatingPlayer(ai);
        List<String> colors = MagicColor.Constant.ONLY_COLORS;
        AssertJUnit.assertEquals(List.of(MagicColor.Constant.GREEN), ComputerUtilCard.chooseColor(sa, 1, 1, colors));
    }
}
