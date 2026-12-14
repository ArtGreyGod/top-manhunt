package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.TopManhuntMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class TopManhuntClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TopManhuntMod.LOGGER.info("Initializing TOP Manhunt client");
        ClientNetworking.registerClientReceivers();
    }
}
