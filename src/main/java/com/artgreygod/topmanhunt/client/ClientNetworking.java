package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.HudSyncData;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.network.ClientSidePacketRegistry;
import net.fabricmc.fabric.api.network.PacketConsumer;
import net.fabricmc.fabric.api.network.PacketContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;

@Environment(EnvType.CLIENT)
public final class ClientNetworking {
    private ClientNetworking() {
    }

    public static void registerClientReceivers() {
        ClientSidePacketRegistry.INSTANCE.register(ManhuntPackets.HELLO_S2C, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                buf.readString(64);
                buf.readVarInt();
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        PacketByteBuf reply = ManhuntPackets.createBuf();
                        reply.writeString(TopManhuntMod.getModVersion(), 64);
                        reply.writeVarInt(TopManhuntMod.PROTOCOL_VERSION);
                        ClientSidePacketRegistry.INSTANCE.sendToServer(ManhuntPackets.HELLO_ACK_C2S, reply);
                    }
                });
            }
        });

        ClientSidePacketRegistry.INSTANCE.register(ManhuntPackets.OPEN_GUI_S2C, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        sendRequestGuiSync(true);
                    }
                });
            }
        });

        ClientSidePacketRegistry.INSTANCE.register(ManhuntPackets.HUD_SYNC_S2C, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                final String json = buf.readString(65536);
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        ClientState.setHudData(HudSyncData.fromJson(json));
                    }
                });
            }
        });

        ClientSidePacketRegistry.INSTANCE.register(ManhuntPackets.GUI_SYNC_S2C, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                final boolean openScreen = buf.readBoolean();
                final String json = buf.readString(262144);
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        GuiSyncData snapshot = GuiSyncData.fromJson(json);
                        ClientState.setGuiData(snapshot);
                        MinecraftClient client = MinecraftClient.getInstance();
                        if (openScreen) {
                            client.openScreen(new ManhuntMainScreen());
                        } else if (client.currentScreen instanceof ManhuntMainScreen) {
                            ((ManhuntMainScreen) client.currentScreen).refreshFromSync();
                        }
                    }
                });
            }
        });
    }

    public static void sendRequestGuiSync(boolean openScreen) {
        PacketByteBuf buf = ManhuntPackets.createBuf();
        buf.writeBoolean(openScreen);
        ClientSidePacketRegistry.INSTANCE.sendToServer(ManhuntPackets.REQUEST_GUI_SYNC_C2S, buf);
    }

    public static void sendGuiAction(String actionType, String arg1, String arg2, String arg3) {
        PacketByteBuf buf = ManhuntPackets.createBuf();
        buf.writeString(actionType == null ? "" : actionType, 64);
        buf.writeString(arg1 == null ? "" : arg1, 128);
        buf.writeString(arg2 == null ? "" : arg2, 128);
        buf.writeString(arg3 == null ? "" : arg3, 128);
        ClientSidePacketRegistry.INSTANCE.sendToServer(ManhuntPackets.GUI_ACTION_C2S, buf);
    }

    public static void sendToggleSpectate() {
        PacketByteBuf buf = ManhuntPackets.createBuf();
        ClientSidePacketRegistry.INSTANCE.sendToServer(ManhuntPackets.TOGGLE_SPECTATE_C2S, buf);
    }
}
