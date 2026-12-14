package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.command.ManhuntCommands;
import com.artgreygod.topmanhunt.config.ClientConfig;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.core.ChatPolicy;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import com.artgreygod.topmanhunt.core.HudMath;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.WinOutcome;
import com.artgreygod.topmanhunt.core.WinReason;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.HudSyncData;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import com.artgreygod.topmanhunt.server.CompassManager;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import com.artgreygod.topmanhunt.server.ScoreboardTeamSync;
import com.artgreygod.topmanhunt.server.SyncPacketBuilder;
import com.artgreygod.topmanhunt.server.WorldBorderManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class TopManhuntMod implements ModInitializer {
    public static final String MOD_ID = "top-manhunt";
    public static final int PROTOCOL_VERSION = 2;
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    private static final String SMOKE_TEST_PROPERTY = "top-manhunt.ciSmokeTest";
    private static final int SMOKE_TEST_WAIT_TICKS = 40;

    private boolean smokeServerStarted;
    private boolean smokeCompleted;
    private boolean smokeFailed;
    private int smokeTicksElapsed;

    public static String getModVersion() {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(MOD_ID);
        if (container.isPresent()) {
            return container.get().getMetadata().getVersion().getFriendlyString();
        }
        return "0.2.1";
    }

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing TOP Manhunt {} (protocol v{})", getModVersion(), PROTOCOL_VERSION);
        ManhuntPackets.registerServerReceivers();
        ManhuntCommands.register();
        registerInteractionCallbacks();

        ServerLifecycleEvents.SERVER_STARTED.register(new ServerLifecycleEvents.ServerStarted() {
            @Override
            public void onServerStarted(MinecraftServer server) {
                ManhuntManager.onServerStarted(server);
                if (Boolean.getBoolean(SMOKE_TEST_PROPERTY)) {
                    smokeServerStarted = true;
                    smokeTicksElapsed = 0;
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(new ServerTickEvents.EndTick() {
            @Override
            public void onEndTick(MinecraftServer server) {
                ManhuntManager manager = ManhuntManager.get(server);
                if (manager != null) {
                    manager.tick();
                }
                if (Boolean.getBoolean(SMOKE_TEST_PROPERTY) && smokeServerStarted && !smokeCompleted) {
                    smokeTicksElapsed++;
                    if (smokeTicksElapsed >= SMOKE_TEST_WAIT_TICKS) {
                        smokeCompleted = true;
                        runSmokeChecks(server);
                    }
                }
            }
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(new ServerLifecycleEvents.ServerStopped() {
            @Override
            public void onServerStopped(MinecraftServer server) {
                ManhuntManager.onServerStopped(server);
                if (Boolean.getBoolean(SMOKE_TEST_PROPERTY) && smokeFailed) {
                    System.exit(1);
                }
            }
        });
    }

    private void registerInteractionCallbacks() {
        AttackBlockCallback.EVENT.register(new AttackBlockCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, BlockPos pos, Direction direction) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null && manager.shouldFreezePlayer(sp)) {
                        return ActionResult.FAIL;
                    }
                }
                return ActionResult.PASS;
            }
        });

        PlayerBlockBreakEvents.BEFORE.register(new PlayerBlockBreakEvents.Before() {
            @Override
            public boolean beforeBlockBreak(World world, PlayerEntity player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null && manager.shouldFreezePlayer(sp)) {
                        return false;
                    }
                }
                return true;
            }
        });

        UseBlockCallback.EVENT.register(new UseBlockCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, BlockHitResult hitResult) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.getSpectatorManager().isLockedSpectator(manager, sp)) {
                            manager.getSpectatorManager().cycleTarget(sp.server, manager, sp, 1);
                            return ActionResult.FAIL;
                        }
                        if (manager.shouldFreezePlayer(sp)) {
                            return ActionResult.FAIL;
                        }
                    }
                }
                return ActionResult.PASS;
            }
        });

        UseItemCallback.EVENT.register(new UseItemCallback() {
            @Override
            public TypedActionResult<ItemStack> interact(PlayerEntity player, World world, Hand hand) {
                ItemStack stack = player.getStackInHand(hand);
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.shouldFreezePlayer(sp)) {
                            return TypedActionResult.fail(stack);
                        }
                        if (CompassManager.isTrackerCompass(stack)
                                && manager.getCompassManager().onTrackerRightClick(sp.server, manager, sp)) {
                            return TypedActionResult.success(stack);
                        }
                    }
                }
                return TypedActionResult.pass(stack);
            }
        });

        UseEntityCallback.EVENT.register(new UseEntityCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.getSpectatorManager().isLockedSpectator(manager, sp)) {
                            manager.getSpectatorManager().cycleTarget(sp.server, manager, sp, 1);
                            return ActionResult.FAIL;
                        }
                        if (manager.shouldFreezePlayer(sp)) {
                            return ActionResult.FAIL;
                        }
                        ItemStack held = sp.getStackInHand(hand);
                        if (CompassManager.isTrackerCompass(held)
                                && manager.getCompassManager().isBoundProtectionActive(manager, sp)
                                && (entity instanceof ItemFrameEntity || entity instanceof ArmorStandEntity)) {
                            manager.getCompassManager().resyncInventoryAfterBlockedClick(sp.currentScreenHandler, sp);
                            return ActionResult.FAIL;
                        }
                    }
                }
                return ActionResult.PASS;
            }
        });

        AttackEntityCallback.EVENT.register(new AttackEntityCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.getSpectatorManager().isLockedSpectator(manager, sp)) {
                            manager.getSpectatorManager().cycleTarget(sp.server, manager, sp, -1);
                            return ActionResult.FAIL;
                        }
                        if (manager.shouldFreezePlayer(sp)) {
                            return ActionResult.FAIL;
                        }
                        manager.onPlayerAttackEntity(sp);
                    }
                }
                return ActionResult.PASS;
            }
        });
    }

    private void runSmokeChecks(MinecraftServer server) {
        try {
            if (server.getOverworld() == null) {
                throw new IllegalStateException("Overworld is null");
            }
            Path configDir = FabricLoader.getInstance().getConfigDir();
            if (configDir == null) {
                throw new IllegalStateException("Config directory path is null");
            }
            ManhuntManager manager = ManhuntManager.get(server);
            if (manager == null) {
                throw new IllegalStateException("ManhuntManager is null");
            }
            if (server.getScoreboard().getTeam(ManhuntTeam.RUNNER.getScoreboardTeamName()) == null
                    || server.getScoreboard().getTeam(ManhuntTeam.HUNTER.getScoreboardTeamName()) == null
                    || server.getScoreboard().getTeam(ManhuntTeam.SPECTATOR.getScoreboardTeamName()) == null) {
                throw new IllegalStateException("Manhunt scoreboard teams missing");
            }

            UUID runnerId = UUID.nameUUIDFromBytes("SmokeRunner".getBytes(StandardCharsets.UTF_8));
            UUID hunterId = UUID.nameUUIDFromBytes("SmokeHunter".getBytes(StandardCharsets.UTF_8));
            manager.getTeams().setTeam(runnerId, "SmokeRunner", ManhuntTeam.RUNNER);
            manager.getTeams().setTeam(hunterId, "SmokeHunter", ManhuntTeam.HUNTER);
            ScoreboardTeamSync.syncPlayer(server, manager.getSettings(), "SmokeRunner", ManhuntTeam.RUNNER);
            ScoreboardTeamSync.syncPlayer(server, manager.getSettings(), "SmokeHunter", ManhuntTeam.HUNTER);

            SettingsRegistry.SetResult setFive = SettingsRegistry.set(manager.getSettings(), "lives.runner", "5");
            if (!setFive.isOk() || manager.getSettings().livesRunner != 5) {
                throw new IllegalStateException("Failed setting lives.runner=5");
            }
            manager.getPresetManager().save("ci_smoke_preset", manager.getSettings());
            List<String> presets = manager.getPresetManager().list();
            if (!presets.contains("ci_smoke_preset")) {
                throw new IllegalStateException("Preset ci_smoke_preset missing from list");
            }
            SettingsRegistry.SetResult setThree = SettingsRegistry.set(manager.getSettings(), "lives.runner", "3");
            if (!setThree.isOk() || manager.getSettings().livesRunner != 3) {
                throw new IllegalStateException("Failed resetting lives.runner=3");
            }
            manager.getWorldData().setSettings(manager.getPresetManager().load("ci_smoke_preset"));
            if (manager.getSettings().livesRunner != 5) {
                throw new IllegalStateException("Preset load did not restore lives.runner=5");
            }
            SettingsRegistry.set(manager.getSettings(), "lives.runner", "3");
            manager.getPresetManager().delete("ci_smoke_preset");

            SettingsRegistry.set(manager.getSettings(), "lives.overrides.SmokeRunner", "2");

            ServerCommandSource consoleSource = server.getCommandSource();
            server.getCommandManager().execute(consoleSource, "/manhunt status");
            server.getCommandManager().execute(consoleSource, "/manhunt settings get lives.runner");
            server.getCommandManager().execute(consoleSource, "/manhunt team list");

            if (!manager.startMatch() || !manager.getStateMachine().getState().isActiveMatch()) {
                throw new IllegalStateException("Failed to start match during smoke test");
            }
            if (manager.getRuntimeData().getLives(runnerId) != 2) {
                throw new IllegalStateException("Runner override lives did not initialize to 2");
            }
            if (!manager.pauseMatch("Smoke test pause") || manager.getStateMachine().getState() != MatchState.PAUSED) {
                throw new IllegalStateException("Failed to pause match during smoke test");
            }
            if (server.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE)) {
                throw new IllegalStateException("doDaylightCycle must be false while paused");
            }
            if (!manager.resumeMatch()) {
                throw new IllegalStateException("Failed to resume match during smoke test");
            }
            if (!ChatPolicy.isMuted(ManhuntTeam.RUNNER, MatchState.RUNNING, true)
                    || !ChatPolicy.isBlockedChatCommand("/msg Dream hi")) {
                throw new IllegalStateException("ChatPolicy self-check failed");
            }

            // M2 smoke: runner loses both lives -> elimination -> HUNTERS_WIN
            MatchRuntimeData.DeathOutcome d1 = manager.getRuntimeData().recordRunnerDeath(
                    runnerId, "SmokeRunner", 100L, hunterId, "SmokeHunter", "slain by SmokeHunter", manager.getTeams());
            if (d1.getRemainingLives() != 1 || d1.isNewlyEliminated() || d1.isAllRunnersEliminated()) {
                throw new IllegalStateException("Unexpected first runner death outcome");
            }
            MatchRuntimeData.DeathOutcome d2 = manager.getRuntimeData().recordRunnerDeath(
                    runnerId, "SmokeRunner", 200L, hunterId, "SmokeHunter", "slain by SmokeHunter", manager.getTeams());
            if (d2.getRemainingLives() != 0 || !d2.isNewlyEliminated() || !d2.isAllRunnersEliminated()) {
                throw new IllegalStateException("Unexpected elimination outcome");
            }
            manager.finishMatch(WinOutcome.HUNTERS_WIN, WinReason.ALL_RUNNERS_ELIMINATED);
            if (manager.getStateMachine().getState() != MatchState.ENDED) {
                throw new IllegalStateException("Match should be ENDED after elimination");
            }

            manager.resetMatch();
            if (manager.getStateMachine().getState() != MatchState.LOBBY || manager.getRuntimeData().getLives(runnerId) != 0) {
                throw new IllegalStateException("Failed to reset match and runtime data back to LOBBY");
            }

            // M2 smoke: dragon death during active match -> RUNNERS_WIN
            SettingsRegistry.set(manager.getSettings(), "start.countdownSeconds", "0");
            SettingsRegistry.set(manager.getSettings(), "start.headStartSeconds", "0");
            if (!manager.startMatch() || manager.getStateMachine().getState() != MatchState.RUNNING) {
                throw new IllegalStateException("Failed to start immediate RUNNING match");
            }
            manager.onDragonDied(null, DamageSource.OUT_OF_WORLD);
            if (manager.getStateMachine().getState() != MatchState.ENDED
                    || manager.getRuntimeData().getWinOutcome() != WinOutcome.RUNNERS_WIN
                    || manager.getRuntimeData().getWinReason() != WinReason.DRAGON_KILLED) {
                throw new IllegalStateException("Dragon death did not trigger RUNNERS_WIN");
            }

            manager.resetMatch();
            SettingsRegistry.set(manager.getSettings(), "start.countdownSeconds", "10");
            SettingsRegistry.set(manager.getSettings(), "start.headStartSeconds", "30");
            SettingsRegistry.set(manager.getSettings(), "lives.overrides", "clear");

            // M3 smoke: tracker compass NBT + SAME_DIMENSION / LAST_PORTAL / SPIN
            ItemStack tracker = CompassManager.createTrackerCompass();
            if (!CompassManager.isTrackerCompass(tracker)) {
                throw new IllegalStateException("Created compass missing top-manhunt:tracker tag");
            }
            CompassTrackerData compassData = manager.getCompassData();
            compassData.updatePosition(runnerId, "minecraft:overworld", 120, 64, -80, true);
            java.util.List<UUID> runnerList = java.util.Collections.singletonList(runnerId);
            java.util.Map<UUID, String> names = java.util.Collections.singletonMap(runnerId, "SmokeRunner");
            CompassTrackerData.TrackingResolution sameDim = compassData.resolveForHunter(
                    hunterId, "minecraft:overworld", 0, 64, 0, runnerList, names,
                    com.artgreygod.topmanhunt.config.SettingEnums.CrossDimensionMode.SPIN);
            if (sameDim.getMode() != CompassTrackerData.ResolutionMode.SAME_DIMENSION
                    || sameDim.getTargetX() != 120 || sameDim.getTargetZ() != -80) {
                throw new IllegalStateException("Unexpected SAME_DIMENSION compass resolution");
            }
            CompassManager.applyResolutionToStack(tracker, "minecraft:overworld", false, sameDim);
            CompoundTag trackerTag = tracker.getTag();
            if (trackerTag == null || trackerTag.getBoolean("LodestoneTracked")
                    || !"minecraft:overworld".equals(trackerTag.getString("LodestoneDimension"))
                    || trackerTag.getCompound("LodestonePos").getInt("X") != 120) {
                throw new IllegalStateException("Tracker NBT mismatch after SAME_DIMENSION apply");
            }

            compassData.recordPortalTransition(
                    runnerId,
                    "minecraft:overworld", new CompassTrackerData.BlockCoord(200, 70, 300),
                    "minecraft:the_nether", new CompassTrackerData.BlockCoord(25, 70, 37)
            );
            compassData.updatePosition(runnerId, "minecraft:the_nether", 50, 64, 60, true);
            CompassTrackerData.TrackingResolution spinRes = compassData.resolveForHunter(
                    hunterId, "minecraft:overworld", 0, 64, 0, runnerList, names,
                    com.artgreygod.topmanhunt.config.SettingEnums.CrossDimensionMode.SPIN);
            if (spinRes.getMode() != CompassTrackerData.ResolutionMode.SPIN) {
                throw new IllegalStateException("Expected SPIN cross-dimension resolution");
            }
            CompassManager.applyResolutionToStack(tracker, "minecraft:overworld", false, spinRes);
            if ("minecraft:overworld".equals(tracker.getTag().getString("LodestoneDimension"))) {
                throw new IllegalStateException("SPIN mode must point LodestoneDimension to another dimension");
            }
            CompassTrackerData.TrackingResolution portalRes = compassData.resolveForHunter(
                    hunterId, "minecraft:overworld", 0, 64, 0, runnerList, names,
                    com.artgreygod.topmanhunt.config.SettingEnums.CrossDimensionMode.LAST_PORTAL);
            if (portalRes.getMode() != CompassTrackerData.ResolutionMode.LAST_PORTAL
                    || portalRes.getTargetX() != 200 || portalRes.getTargetZ() != 300) {
                throw new IllegalStateException("Expected LAST_PORTAL resolution pointing to (200, 70, 300)");
            }
            CompassManager.applyResolutionToStack(tracker, "minecraft:overworld", false, portalRes);
            if (!"minecraft:overworld".equals(tracker.getTag().getString("LodestoneDimension"))
                    || tracker.getTag().getCompound("LodestonePos").getInt("X") != 200) {
                throw new IllegalStateException("LAST_PORTAL NBT mismatch");
            }
            compassData.clearForReset();

            // M5 smoke: border check command, stronghold start-blocking, HARD border decoupling & Nether World$1 scaling
            server.getCommandManager().execute(consoleSource, "/manhunt border check");

            SettingsRegistry.set(manager.getSettings(), "center.mode", "FIXED");
            SettingsRegistry.set(manager.getSettings(), "center.x", "100000");
            SettingsRegistry.set(manager.getSettings(), "center.z", "100000");
            SettingsRegistry.set(manager.getSettings(), "border.type", "HARD");
            SettingsRegistry.set(manager.getSettings(), "border.size", "10000");
            SettingsRegistry.set(manager.getSettings(), "border.allowStartWithoutStronghold", "false");
            if (manager.startMatchDetailed().isOk()) {
                throw new IllegalStateException("Expected match start at 100k/100k to be blocked by stronghold check");
            }

            SettingsRegistry.set(manager.getSettings(), "start.countdownSeconds", "0");
            SettingsRegistry.set(manager.getSettings(), "start.headStartSeconds", "0");
            SettingsRegistry.set(manager.getSettings(), "border.allowStartWithoutStronghold", "true");
            if (!manager.startMatchDetailed().isOk()) {
                throw new IllegalStateException("Expected match start to succeed with border.allowStartWithoutStronghold=true");
            }
            if (manager.getSettings().borderAllowStartWithoutStronghold) {
                throw new IllegalStateException("Expected border.allowStartWithoutStronghold to reset to false after start");
            }
            manager.resetMatch();

            SettingsRegistry.set(manager.getSettings(), "center.x", "8000");
            SettingsRegistry.set(manager.getSettings(), "center.z", "-4000");
            SettingsRegistry.set(manager.getSettings(), "border.nether.mode", "DIVIDE_BY_8");
            SettingsRegistry.set(manager.getSettings(), "border.allowStartWithoutStronghold", "true");
            if (!manager.startMatchDetailed().isOk()) {
                throw new IllegalStateException("Expected match start at (8000, -4000) to succeed");
            }

            net.minecraft.world.border.WorldBorder owBorder = server.getOverworld().getWorldBorder();
            net.minecraft.server.world.ServerWorld netherWorld = server.getWorld(World.NETHER);
            net.minecraft.server.world.ServerWorld endWorld = server.getWorld(World.END);
            if (netherWorld == null || endWorld == null) {
                throw new IllegalStateException("Expected Nether and End worlds to be initialized");
            }
            if (Math.abs(owBorder.getCenterX() - 8000.0) > 0.01
                    || Math.abs(owBorder.getCenterZ() - (-4000.0)) > 0.01
                    || Math.abs(owBorder.getSize() - 10000.0) > 0.01) {
                throw new IllegalStateException("Overworld HARD border mismatch: "
                        + owBorder.getCenterX() + "," + owBorder.getCenterZ() + " size " + owBorder.getSize());
            }

            net.minecraft.world.border.WorldBorder netherBorder = netherWorld.getWorldBorder();
            if (Math.abs(netherBorder.getCenterX() - 1000.0) > 0.01
                    || Math.abs(netherBorder.getCenterZ() - (-500.0)) > 0.01
                    || Math.abs(netherBorder.getSize() - 1250.0) > 0.01) {
                throw new IllegalStateException("Nether DIVIDE_BY_8 HARD border mismatch: "
                        + netherBorder.getCenterX() + "," + netherBorder.getCenterZ() + " size " + netherBorder.getSize());
            }

            net.minecraft.world.border.WorldBorder netherPacketBorder = WorldBorderManager.buildPacketBorder(netherWorld);
            if (Math.abs(netherPacketBorder.getCenterX() - 8000.0) > 0.01
                    || Math.abs(netherPacketBorder.getCenterZ() - (-4000.0)) > 0.01
                    || Math.abs(netherPacketBorder.getSize() - 1250.0) > 0.01) {
                throw new IllegalStateException("Nether packet border scaling mismatch");
            }

            if (Math.abs(endWorld.getWorldBorder().getSize() - 60000000.0) > 1.0) {
                throw new IllegalStateException("End border must remain unconstrained (60M)");
            }
            manager.resetMatch();

            if (Math.abs(owBorder.getSize() - 60000000.0) > 1.0
                    || Math.abs(netherBorder.getSize() - 60000000.0) > 1.0
                    || Math.abs(endWorld.getWorldBorder().getSize() - 60000000.0) > 1.0) {
                throw new IllegalStateException("Vanilla borders were not restored on resetMatch");
            }

            SettingsRegistry.set(manager.getSettings(), "border.nether.mode", "SAME_AS_OVERWORLD");
            SettingsRegistry.set(manager.getSettings(), "border.allowStartWithoutStronghold", "true");
            if (!manager.startMatchDetailed().isOk()) {
                throw new IllegalStateException("Expected match start for SAME_AS_OVERWORLD check to succeed");
            }
            if (Math.abs(netherBorder.getCenterX() - 1000.0) > 0.01
                    || Math.abs(netherBorder.getCenterZ() - (-500.0)) > 0.01
                    || Math.abs(netherBorder.getSize() - 10000.0) > 0.01) {
                throw new IllegalStateException("Nether SAME_AS_OVERWORLD border mismatch: "
                        + netherBorder.getCenterX() + "," + netherBorder.getCenterZ() + " size " + netherBorder.getSize());
            }
            manager.resetMatch();

            SettingsRegistry.set(manager.getSettings(), "center.mode", "WORLD_SPAWN");
            SettingsRegistry.set(manager.getSettings(), "center.x", "0");
            SettingsRegistry.set(manager.getSettings(), "center.z", "0");
            SettingsRegistry.set(manager.getSettings(), "border.type", "SOFT");
            SettingsRegistry.set(manager.getSettings(), "border.size", "10000");
            SettingsRegistry.set(manager.getSettings(), "border.nether.mode", "DIVIDE_BY_8");
            SettingsRegistry.set(manager.getSettings(), "border.allowStartWithoutStronghold", "false");
            SettingsRegistry.set(manager.getSettings(), "start.countdownSeconds", "10");
            SettingsRegistry.set(manager.getSettings(), "start.headStartSeconds", "30");

            // M6 smoke: verify sync DTOs, ClientConfig, HudMath, and ARCH-4 redaction load cleanly on dedicated server
            ClientConfig smokeClientCfg = ClientConfig.fromJson(new ClientConfig().toJson());
            if (smokeClientCfg.hudCorner != ClientConfig.HudCorner.TOP_RIGHT || smokeClientCfg.hudScale != 1.0f) {
                throw new IllegalStateException("ClientConfig round-trip mismatch");
            }
            if (!"Nether".equals(HudMath.formatDimensionLabel("minecraft:the_nether"))) {
                throw new IllegalStateException("HudMath label mismatch");
            }
            manager.getSettings().hudHideRunnerLivesFromHunters = true;
            HudSyncData redacted = SyncPacketBuilder.buildHudSyncForTest(
                    manager.getSettings(),
                    manager.getTeams(),
                    manager.getStateMachine(),
                    manager.getRuntimeData(),
                    manager.getDisconnectTracker(),
                    java.util.Collections.<UUID>emptySet(),
                    hunterId,
                    ManhuntTeam.HUNTER,
                    null,
                    false,
                    0.0,
                    0.0,
                    null
            );
            if (!HudSyncData.fromJson(redacted.toJson()).runners.isEmpty()
                    && HudSyncData.fromJson(redacted.toJson()).runners.get(0).lives != -1) {
                throw new IllegalStateException("M6 dedicated-server ARCH-4 redaction check failed");
            }
            if (!GuiSyncData.fromJson(new GuiSyncData().toJson()).matchState.equals("LOBBY")) {
                throw new IllegalStateException("GuiSyncData round-trip mismatch");
            }
            manager.getSettings().hudHideRunnerLivesFromHunters = false;

            manager.getTeams().setTeam(runnerId, "SmokeRunner", ManhuntTeam.SPECTATOR);
            manager.getTeams().setTeam(hunterId, "SmokeHunter", ManhuntTeam.SPECTATOR);
            ScoreboardTeamSync.removePlayerFromManhuntTeams(server, "SmokeRunner");
            ScoreboardTeamSync.removePlayerFromManhuntTeams(server, "SmokeHunter");
            manager.saveWorldData();

            LOGGER.info("SMOKE TEST PASSED");
        } catch (Throwable t) {
            smokeFailed = true;
            LOGGER.error("SMOKE TEST FAILED", t);
        } finally {
            server.stop(false);
        }
    }
}
