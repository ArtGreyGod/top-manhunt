package com.artgreygod.topmanhunt.net;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.network.PacketContext;
import net.fabricmc.fabric.api.network.PacketConsumer;
import net.fabricmc.fabric.api.network.ServerSidePacketRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class ManhuntPackets {
    public static final Identifier HELLO_S2C = new Identifier(TopManhuntMod.MOD_ID, "hello");
    public static final Identifier HELLO_ACK_C2S = new Identifier(TopManhuntMod.MOD_ID, "hello_ack");
    public static final Identifier OPEN_GUI_S2C = new Identifier(TopManhuntMod.MOD_ID, "open_gui");

    private ManhuntPackets() {
    }

    public static PacketByteBuf createBuf() {
        return new PacketByteBuf(Unpooled.buffer());
    }

    public static void registerServerReceivers() {
        ServerSidePacketRegistry.INSTANCE.register(HELLO_ACK_C2S, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                final String clientVersion = buf.readString(64);
                final int clientProtocol = buf.readVarInt();
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        PlayerEntity sender = context.getPlayer();
                        if (sender instanceof ServerPlayerEntity) {
                            ServerPlayerEntity serverPlayer = (ServerPlayerEntity) sender;
                            ManhuntManager manager = ManhuntManager.get(serverPlayer.server);
                            if (manager != null) {
                                manager.getHandshakeManager().onClientAck(serverPlayer, clientVersion, clientProtocol);
                            }
                        }
                    }
                });
            }
        });
    }

    public static void sendHello(ServerPlayerEntity player, String serverVersion, int protocolVersion) {
        PacketByteBuf buf = createBuf();
        buf.writeString(serverVersion, 64);
        buf.writeVarInt(protocolVersion);
        ServerSidePacketRegistry.INSTANCE.sendToPlayer(player, HELLO_S2C, buf);
    }

    public static void sendOpenGui(ServerPlayerEntity player) {
        PacketByteBuf buf = createBuf();
        ServerSidePacketRegistry.INSTANCE.sendToPlayer(player, OPEN_GUI_S2C, buf);
    }
}
