package CoflCore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/** The protocol version must follow mod_version; it used to be a second, hand-maintained constant. */
class ModVersionTest {
    @Test
    void coreVersionIsTheModVersion() {
        String modVersion = System.getProperty("skycofl.modVersion");
        assertNotNull(modVersion, "the Gradle test task passes mod_version");
        assertEquals(modVersion, CoflCore.VERSION);
    }
}
