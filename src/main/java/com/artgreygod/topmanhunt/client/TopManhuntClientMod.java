package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.TopManhuntMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public class TopManhuntClientMod implements ClientModInitializer {
    private static KeyBinding openGuiKey;
    private static KeyBinding toggleSpectateKey;

    @Override
    public void onInitializeClient() {
        TopManhuntMod.LOGGER.info("Initializing TOP Manhunt client");
        ClientState.loadConfig();
        ClientNetworking.registerClientReceivers();
        HudRenderCallback.EVENT.register(new ManhuntHudRenderer());

        openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.top-manhunt.open_gui",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_M,
                "key.categories.top-manhunt"
        ));
        toggleSpectateKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.top-manhunt.toggle_spectate",
                InputUtil.Type.KEYSYM,
                InputUtil.UNKNOWN_KEY.getCode(),
                "key.categories.top-manhunt"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(new ClientTickEvents.EndTick() {
            @Override
            public void onEndTick(MinecraftClient client) {
                if (client.world == null || client.player == null) {
                    ClientState.clearSession();
                    return;
                }
                while (openGuiKey.wasPressed()) {
                    if (client.currentScreen == null) {
                        ClientNetworking.sendRequestGuiSync(true);
                    }
                }
                while (toggleSpectateKey.wasPressed()) {
                    if (client.currentScreen == null) {
                        ClientNetworking.sendToggleSpectate();
                    }
                }
            }
        });
    }
}
