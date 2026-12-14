package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.command.ManhuntCommands;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import com.artgreygod.topmanhunt.server.ScoreboardTeamSync;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class TopManhuntMod implements ModInitializer {
    public static final String MOD_ID = "top-manhunt";
    public static final int PROTOCOL_VERSION = 1;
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
        return "0.1.0";
    }

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing TOP Manhunt {} (protocol v{})", getModVersion(), PROTOCOL_VERSION);
        ManhuntPackets.registerServerReceivers();
        ManhuntCommands.register();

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

            ServerCommandSource consoleSource = server.getCommandSource();
            server.getCommandManager().execute(consoleSource, "/manhunt status");
            server.getCommandManager().execute(consoleSource, "/manhunt settings get lives.runner");
            server.getCommandManager().execute(consoleSource, "/manhunt team list");

            if (!manager.startMatch() || !manager.getStateMachine().getState().isActiveMatch()) {
                throw new IllegalStateException("Failed to start match during smoke test");
            }
            if (!manager.pauseMatch("Smoke test pause") || manager.getStateMachine().getState() != MatchState.PAUSED) {
                throw new IllegalStateException("Failed to pause match during smoke test");
            }
            if (!manager.resumeMatch()) {
                throw new IllegalStateException("Failed to resume match during smoke test");
            }
            manager.resetMatch();
            if (manager.getStateMachine().getState() != MatchState.LOBBY) {
                throw new IllegalStateException("Failed to reset match back to LOBBY");
            }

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
