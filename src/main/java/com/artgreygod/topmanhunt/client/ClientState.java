package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.ClientConfig;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.HudSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Path;

@Environment(EnvType.CLIENT)
public final class ClientState {
    private static ClientConfig clientConfig = new ClientConfig();
    private static HudSyncData hudData;
    private static GuiSyncData guiData;
    private static long lastHudUpdateMs = 0L;

    private ClientState() {
    }

    public static void loadConfig() {
        try {
            Path configDir = FabricLoader.getInstance().getConfigDir();
            clientConfig = ClientConfig.loadOrCreate(configDir);
        } catch (IOException ex) {
            TopManhuntMod.LOGGER.error("Failed to load config/top-manhunt-client.json; falling back to defaults", ex);
            clientConfig = new ClientConfig();
            clientConfig.validateAndSanitize();
        }
    }

    public static void saveConfig() {
        try {
            Path configDir = FabricLoader.getInstance().getConfigDir();
            clientConfig.save(configDir);
        } catch (IOException ex) {
            TopManhuntMod.LOGGER.error("Failed to save config/top-manhunt-client.json", ex);
        }
    }

    public static ClientConfig getClientConfig() {
        return clientConfig;
    }

    public static HudSyncData getHudData() {
        return hudData;
    }

    public static void setHudData(HudSyncData hudData) {
        ClientState.hudData = hudData;
        ClientState.lastHudUpdateMs = System.currentTimeMillis();
    }

    public static GuiSyncData getGuiData() {
        return guiData;
    }

    public static void setGuiData(GuiSyncData guiData) {
        ClientState.guiData = guiData;
    }

    public static long getLastHudUpdateMs() {
        return lastHudUpdateMs;
    }

    public static void clearSession() {
        hudData = null;
        guiData = null;
        lastHudUpdateMs = 0L;
    }
}
