package io.github.brainage04.vein_miner.config;

import io.github.brainage04.vein_miner.VeinMiner;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The settings' names in chat. Players without the mod see the English ones. */
public final class SettingNames {
    private static final String PREFIX = "config." + VeinMiner.MOD_ID + ".";
    private static final Map<String, Component> NAMES = loadNames();

    private SettingNames() {}

    public static MutableComponent setting(final String key) {
        return name(PREFIX + key);
    }

    public static MutableComponent value(final String key) {
        return name(PREFIX + "value." + key);
    }

    private static MutableComponent name(final String key) {
        return Objects.requireNonNull(NAMES.get(key), () -> "en_us.json lacks " + key).copy();
    }

    private static Map<String, Component> loadNames() {
        final Map<String, Component> names = new HashMap<>();
        try (InputStream file =
                SettingNames.class.getResourceAsStream(
                        "/assets/" + VeinMiner.MOD_ID + "/lang/en_us.json")) {
            Language.loadFromJson(
                    file,
                    (key, english) ->
                            names.put(key, Component.translatableWithFallback(key, english)));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return names;
    }
}
