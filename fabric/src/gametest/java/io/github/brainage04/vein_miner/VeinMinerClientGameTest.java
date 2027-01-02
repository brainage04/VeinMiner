package io.github.brainage04.vein_miner;

import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.configureOreMining;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.gametest.ChatFit;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.mixin.ParseBoxResultAccessMixin;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.GameTestRecorderEnvironment;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ConfigSnapshot;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.ValidationWrapper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FunctionCommand;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

@SuppressWarnings("UnstableApiUsage") // Fabric client GameTest API is marked unstable
public class VeinMinerClientGameTest implements FabricClientGameTest {
    private static final int SPAWN_PROTECTION_RADIUS = 2;
    // High above the world spawn, clear of the film's stage and the player.
    private static final int SPAWN_CHECK_HEIGHT = 30;

    private static void checkConfigAccess(final MinecraftServer server) {
        server.getWorldData().setAllowCommands(false);
        final ServerPlayer owner = server.getPlayerList().getPlayers().getFirst();
        final ServerPlayer guest =
                new ServerPlayer(
                        server,
                        owner.level(),
                        new GameProfile(UUID.randomUUID(), "LanGuest"),
                        owner.clientInformation());
        final CommandSourceStack block =
                new CommandBlockEntity(BlockPos.ZERO, Blocks.COMMAND_BLOCK.defaultBlockState())
                        .getCommandBlock()
                        .createCommandSourceStack(owner.level(), CommandSource.NULL);
        checkConfig(server, owner.createCommandSourceStack(), true, "owner with cheats off");
        checkConfig(server, guest.createCommandSourceStack(), false, "LAN guest");
        checkConfig(server, block, false, "command block");
        checkConfig(server, block.withEntity(owner), false, "command block executing as owner");
        checkConfig(
                server,
                server.getFunctions().getGameLoopSender().withEntity(owner),
                false,
                "function");
        checkConfig(
                server,
                FunctionCommand.modifySenderForExecution(owner.createCommandSourceStack()),
                false,
                "function called by owner");
        final CommandSourceStack operator =
                guest.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER);
        checkConfig(server, operator, true, "level 2 operator");
        checkConfig(
                server,
                guest.createCommandSourceStack().withPermission(LevelBasedPermissionSet.MODERATOR),
                false,
                "level 1 operator");
        checkConfig(
                server,
                FunctionCommand.modifySenderForExecution(operator),
                false,
                "function called by operator");
        checkConfig(server, server.createCommandSourceStack(), true, "console");
        checkConfig(
                server,
                new CommandSourceStack(
                        CommandSource.NULL,
                        Vec3.ZERO,
                        Vec2.ZERO,
                        null,
                        LevelBasedPermissionSet.OWNER,
                        Component.empty(),
                        null),
                false,
                "function compiled at the console's level");
        checkConfigRuns(server, owner);
    }

    /** Runs the command for the sources that have a chat to answer in. */
    private static void checkConfigRuns(final MinecraftServer server, final ServerPlayer owner) {
        for (CommandSourceStack source :
                List.of(owner.createCommandSourceStack(), server.createCommandSourceStack())) {
            try {
                if (CommandAnswers.execute(source, "veinminer config status") != 1) {
                    throw new AssertionError(source.getTextName() + " got no config status");
                }
            } catch (final CommandSyntaxException denied) {
                throw new AssertionError(source.getTextName() + " could not use config", denied);
            }
        }
    }

    /** Parses the whole command, which stops at a part that {@code source} may not use. */
    private static void checkConfig(
            final MinecraftServer server,
            final CommandSourceStack source,
            final boolean allowed,
            final String role) {
        final ParseContext context =
                source.getServer() != null
                        ? ParseContext.of(source)
                        : new ParseContext.Simple(
                                source.permissions(),
                                server.reloadableRegistries().lookup(),
                                source.enabledFeatures(),
                                ValidationWrapper.Provider.IMMEDIATE);
        final boolean usable =
                !((ParseBoxResultAccessMixin)
                                server.getCommands()
                                        .parseBox()
                                        .parse("veinminer config status", context))
                        .brainagelib$parseResults()
                        .getReader()
                        .canRead();
        if (usable != allowed) {
            throw new AssertionError(role + (usable ? " could" : " could not") + " use config");
        }
    }

    @Override
    public void runTest(final ClientGameTestContext context) {
        // The recorder takes the first world of a run for the film.
        if (!GameTestRecorderEnvironment.isEnabled()) {
            try (final TestSingleplayerContext world = context.worldBuilder().create()) {
                world.getServer().runOnServer(VeinMinerClientGameTest::checkConfigAccess);
                ClientGameTestCommands.clearChat(context);
                ClientGameTestCommands.runCommand(context, "veinminer config");
                ClientGameTestCommands.awaitChat(context, "[VeinMiner] Vein Mining: On");
                for (String command : List.of("veinminer", "veinminer config", "veinminer help")) {
                    final List<String> answer =
                            world.getServer()
                                    .computeOnServer(server -> ChatFit.answer(server, command));
                    context.runOnClient(_ -> ChatFit.check(answer));
                }
            }
        }
        ClientGameTestServers.withDedicatedServer(
                context,
                ClientGameTestServers.flatServerProperties(),
                "VeinMiner GameTest",
                server -> {
                    ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                    VeinMinerShowcase.film(context, server);
                    server.runOnServer(VeinMinerClientGameTest::spawnProtectedBlocksAreNotMined);
                });
    }

    /**
     * Spawn protection exists only on a dedicated server (DedicatedServer.java:512-535); the
     * GameTest server never protects anything (MinecraftServer.java:1413-1415).
     */
    private static void spawnProtectedBlocksAreNotMined(final MinecraftServer minecraftServer) {
        final DedicatedServer server = (DedicatedServer) minecraftServer;
        final ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        final ServerLevel level = player.level();
        final BlockPos spawn = level.getRespawnData().pos();
        final BlockPos base = spawn.above(SPAWN_CHECK_HEIGHT);
        // Protected: at most SPAWN_PROTECTION_RADIUS blocks from the spawn on both axes.
        final BlockPos origin = base.east(SPAWN_PROTECTION_RADIUS + 2);
        final BlockPos outside = base.east(SPAWN_PROTECTION_RADIUS + 1);
        final BlockPos protectedEdge = base.east(SPAWN_PROTECTION_RADIUS);
        final BlockPos protectedInner = base.east(SPAWN_PROTECTION_RADIUS - 1);
        final List<BlockPos> vein = List.of(origin, outside, protectedEdge, protectedInner);
        final NameAndId operator = new NameAndId(UUID.randomUUID(), "VeinMinerOperator");
        final int previousRadius = server.spawnProtectionRadius();
        final GameType previousGameMode = player.gameMode.getGameModeForPlayer();
        final ItemStack previousTool = player.getMainHandItem();
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        try {
            configureOreMining(config, vein.size());
            server.setSpawnProtectionRadius(SPAWN_PROTECTION_RADIUS);
            // DedicatedServer.isUnderSpawnProtection protects nothing while the op list is empty.
            server.getPlayerList().op(operator);
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            player.setShiftKeyDown(true);
            for (BlockPos pos : vein) {
                level.setBlockAndUpdate(pos, Blocks.DIAMOND_ORE.defaultBlockState());
            }
            if (server.isUnderSpawnProtection(level, outside, player)
                    || !server.isUnderSpawnProtection(level, protectedEdge, player)) {
                throw new AssertionError("Expected spawn protection to start at " + protectedEdge);
            }

            if (!player.gameMode.destroyBlock(origin)) {
                throw new AssertionError("Expected the player to break the unprotected origin.");
            }

            if (!level.getBlockState(outside).isAir()) {
                throw new AssertionError("Expected the vein to mine the unprotected block.");
            }
            if (!level.getBlockState(protectedEdge).is(Blocks.DIAMOND_ORE)
                    || !level.getBlockState(protectedInner).is(Blocks.DIAMOND_ORE)) {
                throw new AssertionError("The vein mined blocks under spawn protection.");
            }
        } finally {
            for (BlockPos pos : vein) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            for (ItemEntity item :
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(4.0D))) {
                item.discard();
            }
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, previousTool);
            player.setGameMode(previousGameMode);
            server.getPlayerList().deop(operator);
            server.setSpawnProtectionRadius(previousRadius);
            snapshot.restore(config);
        }
    }
}
