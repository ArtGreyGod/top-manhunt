package com.artgreygod.topmanhunt.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.artgreygod.topmanhunt.TopManhuntMod;

@Environment(EnvType.CLIENT)
public class TopManhuntClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TopManhuntMod.LOGGER.info("Initializing TOP Manhunt client");
    }
}
