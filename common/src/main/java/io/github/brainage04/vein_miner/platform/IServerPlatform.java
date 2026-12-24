package io.github.brainage04.vein_miner.platform;

import com.mojang.brigadier.CommandDispatcher;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public interface IServerPlatform {
    Path configDirectory();

    boolean canHarvest(ServerPlayer player, Level level, BlockPos pos, BlockState state);

    void registerCommands(ICommandRegistrar registrar);

    void registerBlockBreak(IBlockBreakCallback callback);

    void registerServerTick(Consumer<MinecraftServer> callback);

    void registerServerStarted(Consumer<MinecraftServer> callback);

    void registerServerStopping(Consumer<MinecraftServer> callback);

    @FunctionalInterface
    interface ICommandRegistrar {
        void register(
                CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context);
    }

    @FunctionalInterface
    interface IBlockBreakCallback {
        boolean beforeBreak(
                Level level,
                Player player,
                BlockPos pos,
                BlockState state,
                BlockEntity blockEntity);
    }
}
