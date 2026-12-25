package io.github.brainage04.vein_miner;

import io.github.brainage04.brainagelib.help.ServerModHelpEntry;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.vein_miner.command.VeinMinerCommand;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.leaf.LeafDecayRateHandler;
import io.github.brainage04.vein_miner.platform.IServerPlatform;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import io.github.brainage04.vein_miner.vein.VeinMiningHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VeinMiner {
    public static final String MOD_ID = "vein_miner";
    public static final String MOD_NAME = "VeinMiner";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    private static IServerPlatform platform;

    private VeinMiner() {}

    public static IServerPlatform platform() {
        return platform;
    }

    public static void initialize(final IServerPlatform serverPlatform) {
        platform = serverPlatform;
        VeinMinerConfigManager.initialize(platform.configDirectory());
        platform.registerCommands(VeinMinerCommand::initialize);
        platform.registerBlockBreak(VeinMiningHandler::beforeBlockBreak);
        platform.registerServerTick(VeinMinerCommand::tick);
        platform.registerServerTick(LeafDecayRateHandler::tick);
        platform.registerServerStarted(
                server -> VeinMinerPlayerSettings.load(VeinMinerPlayerSettings.configuredFile()));
        platform.registerServerStopping(VeinMinerPlayerSettings::shutdown);
        platform.registerServerStopping(VeinMinerCommand::shutdown);
        platform.registerServerStopping(LeafDecayRateHandler::shutdown);
        ServerModHelpRegistry.register(
                new ServerModHelpEntry(
                        MOD_ID,
                        MOD_NAME,
                        "Mines connected ore and tree blocks using per-player activation and selection controls.",
                        "/veinminer help",
                        "/veinminer config"));
        LOGGER.info("{} initialised.", MOD_NAME);
    }
}
