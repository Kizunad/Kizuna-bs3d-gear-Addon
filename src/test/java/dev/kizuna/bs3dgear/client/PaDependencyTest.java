package dev.kizuna.bs3dgear.client;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Kizuna 附属一律硬依赖：PA 写在 depends，代码里不留「没装 PA」的分支。 */
class PaDependencyTest {
    private static final String PA = "kizuna_players_animation";
    private static final Path MANIFEST = Path.of("src/main/resources/fabric.mod.json");
    private static final Path CLIENT = Path.of("src/main/java/dev/kizuna/bs3dgear/client/GearClient.java");

    @Test
    void manifestDependsOnPlayersAnimation() throws Exception {
        JsonObject manifest = JsonParser.parseString(Files.readString(MANIFEST)).getAsJsonObject();
        assertTrue(manifest.getAsJsonObject("depends").has(PA), "fabric.mod.json 的 depends 没写 PA");
        assertFalse(manifest.has("suggests") && manifest.getAsJsonObject("suggests").has(PA), "PA 还写在 suggests 里");
    }

    @Test
    void clientDoesNotProbeForPlayersAnimation() throws Exception {
        assertFalse(Files.readString(CLIENT).contains("isModLoaded"), "GearClient 还在按是否装了 PA 分支");
    }
}
