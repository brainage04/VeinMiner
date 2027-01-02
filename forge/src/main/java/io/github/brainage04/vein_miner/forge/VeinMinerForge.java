package io.github.brainage04.vein_miner.forge;

import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(VeinMiner.MOD_ID)
public final class VeinMinerForge implements IServerPlatform {
    public VeinMinerForge() {
        VeinMiner.initialize(this);
    }

    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean canHarvest(
            final ServerPlayer player,
            final Level level,
            final BlockPos pos,
            final BlockState state) {
        return state.canHarvestBlock(level, pos, player);
    }

    @Override
    public void registerCommands(final ICommandRegistrar registrar) {
        RegisterCommandsEvent.BUS.addListener(
                event -> registrar.register(event.getDispatcher(), event.getBuildContext()));
    }

    @Override
    public void registerBlockBreak(final IBlockBreakCallback callback) {
        BlockEvent.BreakEvent.BUS.addListener(
                (BlockEvent.BreakEvent event) -> {
                    if (event.getLevel() instanceof ServerLevel level
                            && !callback.beforeBreak(
                                    level,
                                    event.getPlayer(),
                                    event.getPos(),
                                    event.getState(),
                                    level.getBlockEntity(event.getPos()))) {
                        event.setResult(Result.DENY);
                    }
                });
    }

    @Override
    public void registerServerTick(final Consumer<MinecraftServer> callback) {
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> callback.accept(event.server()));
    }

    @Override
    public void registerServerStarted(final Consumer<MinecraftServer> callback) {
        ServerStartedEvent.BUS.addListener(event -> callback.accept(event.getServer()));
    }

    @Override
    public void registerServerStopping(final Consumer<MinecraftServer> callback) {
        ServerStoppingEvent.BUS.addListener(event -> callback.accept(event.getServer()));
    }
}
