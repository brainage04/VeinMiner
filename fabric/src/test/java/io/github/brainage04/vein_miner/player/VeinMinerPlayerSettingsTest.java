package io.github.brainage04.vein_miner.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VeinMinerPlayerSettingsTest {
    @TempDir private Path directory;

    @Test
    void reloadFailsWhenTheMissingFileCannotBeWritten() throws IOException {
        final Path config = this.directory.resolve("config");
        VeinMinerConfigManager.initialize(config);
        Files.delete(config.resolve(VeinMinerConfigManager.FILE_NAME));
        Files.delete(config);
        Files.writeString(config, "a file where the folder should be");

        assertFalse(VeinMinerPlayerSettings.reload());

        Files.delete(config);
        assertTrue(VeinMinerPlayerSettings.reload());
        assertTrue(Files.exists(VeinMinerPlayerSettings.configuredFile()));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"schemaVersion\":1,\"playres\":{},\"players\":{}}",
                "{\"schemaVersion\":1,\"players\":{\"00000000-0000-0000-0000-000000000001\":"
                        + "{\"enabeld\":false}}}"
            })
    void fileWithAnUnknownKeyIsNotLoadedOrOverwritten(final String document) throws IOException {
        VeinMinerConfigManager.initialize(this.directory);
        final Path file = VeinMinerPlayerSettings.configuredFile();
        Files.writeString(file, document);

        assertFalse(VeinMinerPlayerSettings.reload());
        VeinMinerPlayerSettings.shutdown(null);
        assertEquals(document, Files.readString(file));

        VeinMinerPlayerSettings.load(file);
        VeinMinerPlayerSettings.shutdown(null);
        assertEquals(document, Files.readString(file));
    }
}
