package com.artgreygod.topmanhunt;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;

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

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing TOP Manhunt (protocol v{})", PROTOCOL_VERSION);
        if (Boolean.getBoolean(SMOKE_TEST_PROPERTY)) {
            registerSmokeTest();
        }
    }

    private void registerSmokeTest() {
        LOGGER.info("CI smoke test mode enabled");
        ServerLifecycleEvents.SERVER_STARTED.register(new ServerLifecycleEvents.ServerStarted() {
            @Override
            public void onServerStarted(MinecraftServer server) {
                smokeServerStarted = true;
                smokeTicksElapsed = 0;
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(new ServerTickEvents.EndTick() {
            @Override
            public void onEndTick(MinecraftServer server) {
                if (!smokeServerStarted || smokeCompleted) {
                    return;
                }
                smokeTicksElapsed++;
                if (smokeTicksElapsed < SMOKE_TEST_WAIT_TICKS) {
                    return;
                }
                smokeCompleted = true;
                runSmokeChecks(server);
            }
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(new ServerLifecycleEvents.ServerStopped() {
            @Override
            public void onServerStopped(MinecraftServer server) {
                if (smokeFailed) {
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
            if (server.getScoreboard() == null) {
                throw new IllegalStateException("Scoreboard is null");
            }
            Path configDir = FabricLoader.getInstance().getConfigDir();
            if (configDir == null) {
                throw new IllegalStateException("Config directory path is null");
            }
            LOGGER.info("Smoke check verified overworld={}, scoreboard={}, configDir={}",
                    server.getOverworld().getRegistryKey().getValue(),
                    server.getScoreboard().getClass().getSimpleName(),
                    configDir.toAbsolutePath());
            LOGGER.info("SMOKE TEST PASSED");
        } catch (Throwable t) {
            smokeFailed = true;
            LOGGER.error("SMOKE TEST FAILED", t);
        } finally {
            server.stop(false);
        }
    }
}
