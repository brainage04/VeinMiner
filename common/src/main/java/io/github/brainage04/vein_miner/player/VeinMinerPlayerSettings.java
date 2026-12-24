package io.github.brainage04.vein_miner.player;

import io.github.brainage04.brainagelib.storage.JsonFile;
import io.github.brainage04.brainagelib.storage.WorldPlayerStore;
import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class VeinMinerPlayerSettings {
    public static final int MAX_PERSONAL_WHITELIST_SIZE = 64;
    public static final String FILE_NAME = "vein_miner_players.json";
    private static WorldPlayerStore<PlayerPreference> store = newStore();
    private static boolean reloadFailed;

    private VeinMinerPlayerSettings() {}

    private static WorldPlayerStore<PlayerPreference> newStore() {
        return WorldPlayerStore.builder(FILE_NAME, PlayerPreference.class, PlayerPreference::new)
                .gson(VeinMinerConfigManager.GSON)
                .normalizer(PlayerPreference::normalize)
                .description("VeinMiner player settings")
                .logger(VeinMiner.LOGGER)
                .build();
    }

    public static Path configuredFile() {
        return VeinMinerConfigManager.configDirectory().resolve(FILE_NAME);
    }

    public static synchronized void load(final Path path) {
        store.load(path);
        reloadFailed = false;
    }

    /**
     * Re-reads the configured file. A file that cannot be read keeps the settings in memory and
     * blocks saving until a reload succeeds, so the file is not overwritten.
     */
    public static synchronized boolean reload() {
        final WorldPlayerStore<PlayerPreference> candidate = newStore();
        final JsonFile.ILoadResult<?> result = candidate.load(configuredFile());
        if (!(result instanceof JsonFile.ILoadResult.Loaded<?>
                || result instanceof JsonFile.ILoadResult.Missing<?> && candidate.save().saved())) {
            reloadFailed = true;
            return false;
        }
        store = candidate;
        reloadFailed = false;
        return true;
    }

    public static synchronized void shutdown(final MinecraftServer server) {
        if (!reloadFailed) {
            store.close();
        }
    }

    public static synchronized boolean isEnabled(final ServerPlayer player) {
        return preference(player).enabled;
    }

    public static synchronized EnumActivationMode activationMode(final ServerPlayer player) {
        final EnumActivationMode mode = preference(player).activationMode;
        return mode == null ? VeinMinerConfigManager.getConfig().defaultActivationMode : mode;
    }

    public static synchronized boolean shouldActivate(final ServerPlayer player) {
        return isEnabled(player) && activationMode(player).isActive(player);
    }

    public static synchronized boolean isPersonalWhitelistEnabled(final ServerPlayer player) {
        return preference(player).personalWhitelistEnabled;
    }

    public static synchronized boolean allowsBlock(
            final ServerPlayer player, final BlockState state) {
        final PlayerPreference preference = preference(player);
        if (!preference.personalWhitelistEnabled) {
            return true;
        }
        final Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return blockId != BuiltInRegistries.BLOCK.getDefaultKey()
                && preference.personalWhitelist.contains(blockId.toString());
    }

    public static synchronized boolean setEnabled(
            final ServerPlayer player, final boolean enabled) {
        mutablePreference(player).enabled = enabled;
        return save();
    }

    public static synchronized boolean setActivationMode(
            final ServerPlayer player, final EnumActivationMode mode) {
        mutablePreference(player).activationMode = mode;
        return save();
    }

    public static synchronized boolean setPersonalWhitelistEnabled(
            final ServerPlayer player, final boolean enabled) {
        mutablePreference(player).personalWhitelistEnabled = enabled;
        return save();
    }

    public static synchronized EnumWhitelistAddResult addPersonalBlock(
            final ServerPlayer player, final Block block) {
        final PlayerPreference preference = mutablePreference(player);
        final Identifier blockId = BuiltInRegistries.BLOCK.getKey(block);
        if (blockId == BuiltInRegistries.BLOCK.getDefaultKey()
                || !VeinMinerConfigManager.getConfig()
                        .isBlockWhitelisted(block.defaultBlockState())) {
            return EnumWhitelistAddResult.NOT_GLOBALLY_ALLOWED;
        }
        if (preference.personalWhitelist.contains(blockId.toString())) {
            return EnumWhitelistAddResult.ALREADY_PRESENT;
        }
        if (preference.personalWhitelist.size() >= MAX_PERSONAL_WHITELIST_SIZE) {
            return EnumWhitelistAddResult.LIMIT_REACHED;
        }
        preference.personalWhitelist.add(blockId.toString());
        preference.personalWhitelistEnabled = true;
        return save() ? EnumWhitelistAddResult.ADDED : EnumWhitelistAddResult.ADDED_NOT_SAVED;
    }

    public static synchronized EnumWhitelistRemoveResult removePersonalBlock(
            final ServerPlayer player, final Block block) {
        final Identifier blockId = BuiltInRegistries.BLOCK.getKey(block);
        final boolean removed =
                blockId != BuiltInRegistries.BLOCK.getDefaultKey()
                        && mutablePreference(player).personalWhitelist.remove(blockId.toString());
        if (!removed) {
            return EnumWhitelistRemoveResult.NOT_PRESENT;
        }
        return save()
                ? EnumWhitelistRemoveResult.REMOVED
                : EnumWhitelistRemoveResult.REMOVED_NOT_SAVED;
    }

    public static synchronized boolean clearPersonalWhitelist(final ServerPlayer player) {
        final PlayerPreference preference = mutablePreference(player);
        preference.personalWhitelist.clear();
        preference.personalWhitelistEnabled = true;
        return save();
    }

    public static synchronized List<String> personalWhitelist(final ServerPlayer player) {
        final List<String> entries = new ArrayList<>(preference(player).personalWhitelist);
        entries.sort(String::compareTo);
        return List.copyOf(entries);
    }

    private static PlayerPreference preference(final ServerPlayer player) {
        return store.get(player.getUUID());
    }

    private static PlayerPreference mutablePreference(final ServerPlayer player) {
        return store.getOrCreate(player.getUUID());
    }

    private static boolean save() {
        return !reloadFailed && store.save().saved();
    }

    public enum EnumWhitelistAddResult {
        ADDED,
        ADDED_NOT_SAVED,
        ALREADY_PRESENT,
        NOT_GLOBALLY_ALLOWED,
        LIMIT_REACHED
    }

    public enum EnumWhitelistRemoveResult {
        REMOVED,
        REMOVED_NOT_SAVED,
        NOT_PRESENT
    }

    private static final class PlayerPreference {
        private boolean enabled = true;
        private EnumActivationMode activationMode;
        private boolean personalWhitelistEnabled;
        private LinkedHashSet<String> personalWhitelist = new LinkedHashSet<>();

        private void normalize() {
            if (this.personalWhitelist == null) {
                this.personalWhitelist = new LinkedHashSet<>();
            }
            this.personalWhitelist.removeIf(id -> id == null || Identifier.tryParse(id) == null);
            while (this.personalWhitelist.size() > MAX_PERSONAL_WHITELIST_SIZE) {
                this.personalWhitelist.remove(this.personalWhitelist.getLast());
            }
        }
    }
}
