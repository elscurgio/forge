package forge.card;

import forge.StaticData;
import forge.ai.AITest;
import forge.model.FModel;
import org.testng.annotations.Test;

import static org.testng.Assert.assertNotSame;
import static org.testng.Assert.assertSame;

public class CardMockIsolationTest extends AITest {
    @Test
    public void restoresTheModelDatabaseAfterUsingCardMocks() throws Exception {
        final StaticData modelDatabase = FModel.getMagicDb();
        final CardMockTestCase fixture = new CardMockTestCase();
        try {
            fixture.initMocks();
            assertSame(StaticData.instance(), FModel.getMagicDb());
            assertNotSame(StaticData.instance(), modelDatabase);
            // Game simulation tests can initialise the same fixture again mid-test.
            fixture.initMocks();
            assertSame(StaticData.instance(), FModel.getMagicDb());
        } finally {
            fixture.releaseMocks();
        }
        assertSame(StaticData.instance(), modelDatabase);
    }
}
