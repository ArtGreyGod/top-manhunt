package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.network.ClientSidePacketRegistry;
import net.fabricmc.fabric.api.network.PacketConsumer;
import net.fabricmc.fabric.api.network.PacketContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.TranslatableText;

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
                        MinecraftClient client = MinecraftClient.getInstance();
                        if (client.player != null) {
                            client.player.sendMessage(new TranslatableText("top-manhunt.gui.not_ready"), false);
                        }
                    }
                });
            }
        });
    }
}
