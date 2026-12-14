package io.github.brainage04.vein_miner.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import io.github.brainage04.brainagelib.storage.JsonFile;
import io.github.brainage04.vein_miner.VeinMiner;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

public final class VeinMinerConfigManager {
    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final String FILE_NAME = "vein_miner.json";
    private static final Set<String> KEYS =
            Arrays.stream(VeinMinerConfig.class.getFields())
                    .map(field -> field.getAnnotation(SerializedName.class))
                    .filter(Objects::nonNull)
                    .map(SerializedName::value)
                    .collect(Collectors.toUnmodifiableSet());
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
                        .description("Vein Miner config")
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
            case JsonFile.LoadResult.Missing<VeinMinerConfig> missing -> file.save();
            case JsonFile.LoadResult.Loaded<VeinMinerConfig> loaded -> {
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
        final Set<String> unknown = new TreeSet<>(document.keySet());
        unknown.removeAll(KEYS);
        if (!unknown.isEmpty()) {
            throw new JsonParseException(
                    "Unknown keys in " + FILE_NAME + ": " + String.join(", ", unknown));
        }
        final VeinMinerConfig loadedConfig = GSON.fromJson(document, VeinMinerConfig.class);
        final List<String> corrections = loadedConfig.normalize();
        for (String correction : corrections) {
            VeinMiner.LOGGER.warn("Vein Miner config correction: {}", correction);
        }
        rewriteLoadedDocument = !corrections.isEmpty();
        return loadedConfig;
    }
}
