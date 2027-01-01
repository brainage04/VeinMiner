package io.github.brainage04.vein_miner.fabric;

import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class VeinMinerFabric implements ModInitializer, IServerPlatform {
    @Override
    public void onInitialize() {
        VeinMiner.initialize(this);
    }

    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public boolean canHarvest(
            final ServerPlayer player,
            final Level level,
            final BlockPos pos,
            final BlockState state) {
        return player.hasCorrectToolForDrops(state);
    }

    @Override
    public void registerCommands(final ICommandRegistrar registrar) {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, context, environment) -> registrar.register(dispatcher, context));
    }

    @Override
    public void registerBlockBreak(final IBlockBreakCallback callback) {
        PlayerBlockBreakEvents.BEFORE.register(callback::beforeBreak);
    }

    @Override
    public void registerServerTick(final Consumer<MinecraftServer> callback) {
        ServerTickEvents.END_SERVER_TICK.register(callback::accept);
    }

    @Override
    public void registerServerStarted(final Consumer<MinecraftServer> callback) {
        ServerLifecycleEvents.SERVER_STARTED.register(callback::accept);
    }

    @Override
    public void registerServerStopping(final Consumer<MinecraftServer> callback) {
        ServerLifecycleEvents.SERVER_STOPPING.register(callback::accept);
    }
}
