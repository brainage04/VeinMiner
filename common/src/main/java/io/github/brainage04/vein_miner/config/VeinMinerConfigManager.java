package io.github.brainage04.vein_miner.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import io.github.brainage04.brainagelib.storage.JsonFile;
import io.github.brainage04.vein_miner.VeinMiner;
import java.nio.file.Path;
import java.util.List;

public final class VeinMinerConfigManager {
    public static final Gson GSON =
            new GsonBuilder()
                    .setPrettyPrinting()
                    .disableHtmlEscaping()
                    .registerTypeAdapterFactory(new UnknownKeyRejector())
                    .create();
    public static final String FILE_NAME = "vein_miner.json";
    private static Path configDirectory;
    private static ConfigFile<VeinMinerConfig> file;
    private static boolean rewriteLoadedDocument;

    private VeinMinerConfigManager() {}

    public static synchronized Path configDirectory() {
        return configDirectory;
    }

    public static synchronized void initialize(final Path directory) {
        configDirectory = directory;
        file =
                ConfigFile.builder(
                                directory.resolve(FILE_NAME),
                                GSON,
                                VeinMinerConfig.class,
                                VeinMinerConfig.createDefault())
                        .decoder(VeinMinerConfigManager::decode)
                        .description("VeinMiner config")
                        .logger(VeinMiner.LOGGER)
                        .build();
        reloadFromDisk();
    }

    public static synchronized VeinMinerConfig getConfig() {
        return file.value();
    }

    public static synchronized boolean saveToDisk() {
        return file.save();
    }

    public static synchronized boolean reloadFromDisk() {
        rewriteLoadedDocument = false;
        return switch (file.loadOrCreate()) {
            // loadOrCreate only logs a failed write of the default; the reload command reports it.
            case JsonFile.ILoadResult.Missing<VeinMinerConfig> missing -> file.save();
            case JsonFile.ILoadResult.Loaded<VeinMinerConfig> loaded -> {
                if (rewriteLoadedDocument) {
                    file.save();
                }
                yield true;
            }
            default -> false;
        };
    }

    private static VeinMinerConfig decode(final JsonElement element) {
        if (!(element instanceof JsonObject document)) {
            throw new JsonParseException("Expected a JSON object");
        }
        final VeinMinerConfig loadedConfig = GSON.fromJson(document, VeinMinerConfig.class);
        final List<String> corrections = loadedConfig.normalize();
        for (String correction : corrections) {
            VeinMiner.LOGGER.warn("VeinMiner config correction: {}", correction);
        }
        rewriteLoadedDocument = !corrections.isEmpty();
        return loadedConfig;
    }
}
