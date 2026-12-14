package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.core.DeathRecord;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.WinOutcome;
import com.artgreygod.topmanhunt.core.WinReason;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AnnouncementHelper {
    private AnnouncementHelper() {
    }

    public static void sendTitle(ServerPlayerEntity player, Text title, Text subtitle, int fadeIn, int stay, int fadeOut) {
        if (player == null || player.networkHandler == null) {
            return;
        }
        player.networkHandler.sendPacket(new TitleS2CPacket(fadeIn, stay, fadeOut));
        if (subtitle != null) {
            player.networkHandler.sendPacket(new TitleS2CPacket(TitleS2CPacket.Action.SUBTITLE, subtitle));
        }
        if (title != null) {
            player.networkHandler.sendPacket(new TitleS2CPacket(TitleS2CPacket.Action.TITLE, title));
        }
    }

    public static void sendActionBar(ServerPlayerEntity player, Text text) {
        if (player == null || player.networkHandler == null || text == null) {
            return;
        }
        player.networkHandler.sendPacket(new TitleS2CPacket(TitleS2CPacket.Action.ACTIONBAR, text));
    }

    public static void broadcastTitle(MinecraftServer server, Text title, Text subtitle, int fadeIn, int stay, int fadeOut) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            sendTitle(player, title, subtitle, fadeIn, stay, fadeOut);
        }
    }

    public static void broadcastSound(MinecraftServer server, SoundEvent sound, float volume, float pitch) {
        if (sound == null) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            player.playSound(sound, SoundCategory.MASTER, volume, pitch);
        }
    }

    public static void broadcastChat(MinecraftServer server, Text text) {
        if (text == null) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            player.sendMessage(text, false);
        }
        TopManhuntMod.LOGGER.info(text.getString());
    }

    public static void announceLifeLoss(MinecraftServer server, ManhuntManager manager, String runnerName, int livesLeft) {
        if (!manager.getSettings().announceLifeLoss) {
            return;
        }
        boolean hideFromHunters = manager.getSettings().hudHideRunnerLivesFromHunters;
        Text withCountChat = new TranslatableText("top-manhunt.announce.life_lost.with_count",
                runnerName, Integer.valueOf(livesLeft)).formatted(Formatting.YELLOW);
        Text withCountTitle = new TranslatableText("top-manhunt.announce.life_lost.title", runnerName)
                .formatted(Formatting.YELLOW);
        Text withCountSub = new TranslatableText(livesLeft == 1
                        ? "top-manhunt.announce.life_lost.subtitle_one"
                        : "top-manhunt.announce.life_lost.subtitle", Integer.valueOf(livesLeft))
                .formatted(Formatting.GOLD);

        Text hiddenChat = new TranslatableText("top-manhunt.announce.life_lost.no_count", runnerName)
                .formatted(Formatting.YELLOW);

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            boolean isHunter = manager.getTeams().getTeam(player.getUuid()) == ManhuntTeam.HUNTER;
            if (hideFromHunters && isHunter) {
                player.sendMessage(hiddenChat, false);
                sendTitle(player, withCountTitle, new TranslatableText("top-manhunt.announce.life_lost.subtitle_hidden").formatted(Formatting.GRAY), 5, 40, 10);
            } else {
                player.sendMessage(withCountChat, false);
                sendTitle(player, withCountTitle, withCountSub, 5, 40, 10);
            }
            player.playSound(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.MASTER, 0.7f, 1.2f);
        }
        TopManhuntMod.LOGGER.info("{} lost a life ({} left)", runnerName, Integer.valueOf(livesLeft));
    }

    public static void announceElimination(MinecraftServer server, String runnerName) {
        Text chat = new TranslatableText("top-manhunt.announce.eliminated.chat", runnerName)
                .formatted(Formatting.RED, Formatting.BOLD);
        Text title = new TranslatableText("top-manhunt.announce.eliminated.title", runnerName)
                .formatted(Formatting.RED, Formatting.BOLD);
        Text subtitle = new TranslatableText("top-manhunt.announce.eliminated.subtitle")
                .formatted(Formatting.GRAY);
        broadcastChat(server, chat);
        broadcastTitle(server, title, subtitle, 5, 60, 15);
        broadcastSound(server, SoundEvents.ENTITY_WITHER_SPAWN, 0.8f, 1.0f);
    }

    public static void broadcastEndSummary(MinecraftServer server, ManhuntManager manager) {
        MatchRuntimeData runtime = manager.getRuntimeData();
        WinOutcome outcome = runtime.getWinOutcome();
        WinReason reason = runtime.getWinReason();

        Text title;
        SoundEvent sound;
        if (outcome == WinOutcome.RUNNERS_WIN) {
            title = new TranslatableText("top-manhunt.end.title.runners_win").formatted(Formatting.GREEN, Formatting.BOLD);
            sound = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
        } else if (outcome == WinOutcome.HUNTERS_WIN) {
            title = new TranslatableText("top-manhunt.end.title.hunters_win").formatted(Formatting.RED, Formatting.BOLD);
            sound = SoundEvents.ENTITY_ENDER_DRAGON_GROWL;
        } else {
            title = new TranslatableText("top-manhunt.end.title.ended").formatted(Formatting.GRAY, Formatting.BOLD);
            sound = SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
        }

        Text subtitle = getWinReasonText(reason);
        broadcastTitle(server, title, subtitle, 10, 80, 20);
        broadcastSound(server, sound, 1.0f, 1.0f);

        String formattedTime = DeathRecord.formatTimestamp(manager.getStateMachine().getElapsedMatchTicks());
        broadcastChat(server, new TranslatableText("top-manhunt.end.summary.header").formatted(Formatting.GOLD, Formatting.BOLD));
        broadcastChat(server, new TranslatableText("top-manhunt.end.summary.outcome", title, subtitle));
        broadcastChat(server, new TranslatableText("top-manhunt.end.summary.time", formattedTime));
        if (reason == WinReason.DRAGON_KILLED) {
            String killer = runtime.getDragonKiller().isEmpty() ? "unknown" : runtime.getDragonKiller();
            broadcastChat(server, new TranslatableText("top-manhunt.end.summary.dragon_killer", killer));
        }

        List<UUID> runners = manager.getTeams().getPlayersOnTeam(ManhuntTeam.RUNNER);
        if (!runners.isEmpty()) {
            broadcastChat(server, new TranslatableText("top-manhunt.end.summary.runners_header").formatted(Formatting.GREEN));
            for (UUID runnerId : runners) {
                String name = manager.getDisplayNameForUuid(runnerId);
                if (runtime.isEliminated(runnerId)) {
                    broadcastChat(server, new TranslatableText("top-manhunt.end.summary.runner_eliminated", name));
                } else {
                    broadcastChat(server, new TranslatableText("top-manhunt.end.summary.runner_alive",
                            name, Integer.valueOf(runtime.getLives(runnerId))));
                }
            }
        }

        List<DeathRecord> deaths = runtime.getRunnerDeaths();
        if (deaths.isEmpty()) {
            broadcastChat(server, new TranslatableText("top-manhunt.end.summary.deaths_none"));
        } else {
            broadcastChat(server, new TranslatableText("top-manhunt.end.summary.deaths_header", Integer.valueOf(deaths.size()))
                    .formatted(Formatting.YELLOW));
            for (DeathRecord record : deaths) {
                String killerOrCause = record.getKillerName().isEmpty() ? record.getCauseText() : record.getKillerName();
                broadcastChat(server, new TranslatableText("top-manhunt.end.summary.death_entry",
                        DeathRecord.formatTimestamp(record.getMatchTick()),
                        record.getRunnerName(),
                        killerOrCause,
                        Integer.valueOf(record.getLivesRemainingAfter())));
            }
        }

        Map<UUID, Integer> kills = runtime.getHunterKills();
        if (!kills.isEmpty()) {
            broadcastChat(server, new TranslatableText("top-manhunt.end.summary.hunter_kills_header").formatted(Formatting.RED));
            for (Map.Entry<UUID, Integer> entry : kills.entrySet()) {
                broadcastChat(server, new TranslatableText("top-manhunt.end.summary.hunter_kill_entry",
                        manager.getDisplayNameForUuid(entry.getKey()),
                        entry.getValue()));
            }
        }
    }

    private static Text getWinReasonText(WinReason reason) {
        if (reason == null) {
            return new TranslatableText("top-manhunt.end.reason.ended_early");
        }
        switch (reason) {
            case DRAGON_KILLED:
                return new TranslatableText("top-manhunt.end.reason.dragon_killed");
            case ALL_RUNNERS_ELIMINATED:
                return new TranslatableText("top-manhunt.end.reason.all_runners_eliminated");
            case TIME_LIMIT_EXPIRED:
                return new TranslatableText("top-manhunt.end.reason.time_limit_expired");
            case ENDED_EARLY:
            case NONE:
            default:
                return new TranslatableText("top-manhunt.end.reason.ended_early");
        }
    }
}
