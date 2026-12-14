package com.artgreygod.topmanhunt.net;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.server.GuiActionHandler;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import com.artgreygod.topmanhunt.server.SyncPacketBuilder;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.network.PacketContext;
import net.fabricmc.fabric.api.network.PacketConsumer;
import net.fabricmc.fabric.api.network.ServerSidePacketRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public final class ManhuntPackets {
    public static final Identifier HELLO_S2C = new Identifier(TopManhuntMod.MOD_ID, "hello");
    public static final Identifier HELLO_ACK_C2S = new Identifier(TopManhuntMod.MOD_ID, "hello_ack");
    public static final Identifier OPEN_GUI_S2C = new Identifier(TopManhuntMod.MOD_ID, "open_gui");
    public static final Identifier HUD_SYNC_S2C = new Identifier(TopManhuntMod.MOD_ID, "hud_sync");
    public static final Identifier GUI_SYNC_S2C = new Identifier(TopManhuntMod.MOD_ID, "gui_sync");
    public static final Identifier REQUEST_GUI_SYNC_C2S = new Identifier(TopManhuntMod.MOD_ID, "request_gui_sync");
    public static final Identifier GUI_ACTION_C2S = new Identifier(TopManhuntMod.MOD_ID, "gui_action");
    public static final Identifier TOGGLE_SPECTATE_C2S = new Identifier(TopManhuntMod.MOD_ID, "toggle_spectate");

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

        ServerSidePacketRegistry.INSTANCE.register(REQUEST_GUI_SYNC_C2S, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                final boolean openScreen = buf.readBoolean();
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        PlayerEntity sender = context.getPlayer();
                        if (sender instanceof ServerPlayerEntity) {
                            ServerPlayerEntity serverPlayer = (ServerPlayerEntity) sender;
                            ManhuntManager manager = ManhuntManager.get(serverPlayer.server);
                            if (manager != null && !manager.getHandshakeManager().isPending(serverPlayer.getUuid())) {
                                GuiSyncData snapshot = SyncPacketBuilder.buildGuiSync(
                                        serverPlayer.server, manager, serverPlayer, "", null, false);
                                sendGuiSync(serverPlayer, snapshot, openScreen);
                            }
                        }
                    }
                });
            }
        });

        ServerSidePacketRegistry.INSTANCE.register(GUI_ACTION_C2S, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                final String actionType = buf.readString(64);
                final String arg1 = buf.readString(128);
                final String arg2 = buf.readString(128);
                final String arg3 = buf.readString(128);
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        PlayerEntity sender = context.getPlayer();
                        if (sender instanceof ServerPlayerEntity) {
                            ServerPlayerEntity serverPlayer = (ServerPlayerEntity) sender;
                            ManhuntManager manager = ManhuntManager.get(serverPlayer.server);
                            if (manager != null && !manager.getHandshakeManager().isPending(serverPlayer.getUuid())) {
                                GuiActionHandler.handle(serverPlayer.server, manager, serverPlayer, actionType, arg1, arg2, arg3);
                            }
                        }
                    }
                });
            }
        });

        ServerSidePacketRegistry.INSTANCE.register(TOGGLE_SPECTATE_C2S, new PacketConsumer() {
            @Override
            public void accept(final PacketContext context, PacketByteBuf buf) {
                context.getTaskQueue().execute(new Runnable() {
                    @Override
                    public void run() {
                        PlayerEntity sender = context.getPlayer();
                        if (sender instanceof ServerPlayerEntity) {
                            ServerPlayerEntity serverPlayer = (ServerPlayerEntity) sender;
                            ManhuntManager manager = ManhuntManager.get(serverPlayer.server);
                            if (manager == null || manager.getHandshakeManager().isPending(serverPlayer.getUuid())) {
                                return;
                            }
                            if (!manager.getSettings().spectatorAllowSecondaryMode) {
                                serverPlayer.sendMessage(new TranslatableText("top-manhunt.error.spectate_mode_disabled")
                                        .formatted(Formatting.RED), false);
                                return;
                            }
                            if (manager.getTeams().getTeam(serverPlayer.getUuid()) != ManhuntTeam.SPECTATOR
                                    && !serverPlayer.isSpectator()) {
                                serverPlayer.sendMessage(new TranslatableText("top-manhunt.error.spectators_only")
                                        .formatted(Formatting.RED), false);
                                return;
                            }
                            SettingEnums.SpectatorMode current = manager.getRuntimeData()
                                    .getSpectatorMode(serverPlayer.getUuid(), manager.getSettings());
                            SettingEnums.SpectatorMode next = current == SettingEnums.SpectatorMode.LOCKED
                                    ? SettingEnums.SpectatorMode.FREE
                                    : SettingEnums.SpectatorMode.LOCKED;
                            manager.getRuntimeData().setSpectatorModeOverride(serverPlayer.getUuid(), next);
                            manager.getSpectatorManager().onModeChanged(serverPlayer.server, manager, serverPlayer, next);
                            manager.saveWorldData();
                            manager.syncHudToPlayer(serverPlayer);
                            serverPlayer.sendMessage(new TranslatableText("top-manhunt.command.spectate.set", next.name())
                                    .formatted(Formatting.AQUA), false);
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

    public static void sendHudSync(ServerPlayerEntity player, HudSyncData data) {
        if (player == null || data == null) {
            return;
        }
        PacketByteBuf buf = createBuf();
        buf.writeString(data.toJson(), 65536);
        ServerSidePacketRegistry.INSTANCE.sendToPlayer(player, HUD_SYNC_S2C, buf);
    }

    public static void sendGuiSync(ServerPlayerEntity player, GuiSyncData data, boolean openScreen) {
        if (player == null || data == null) {
            return;
        }
        PacketByteBuf buf = createBuf();
        buf.writeBoolean(openScreen);
        buf.writeString(data.toJson(), 262144);
        ServerSidePacketRegistry.INSTANCE.sendToPlayer(player, GUI_SYNC_S2C, buf);
    }
}
