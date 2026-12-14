package com.artgreygod.topmanhunt.core;

import com.artgreygod.topmanhunt.config.SettingEnums;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class ChatPolicy {
    private static final Set<String> BLOCKED_CHAT_COMMANDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "msg", "tell", "w", "me", "teammsg", "tm", "tc", "gc", "say"
    )));

    private ChatPolicy() {
    }

    public static boolean isMuted(ManhuntTeam team, MatchState state, boolean isEliminated) {
        if (state == null || !state.isActiveMatch()) {
            return false;
        }
        if (team == ManhuntTeam.SPECTATOR) {
            return true;
        }
        return team == ManhuntTeam.RUNNER && isEliminated;
    }

    public static boolean isBlockedChatCommand(String rawMessage) {
        if (rawMessage == null) {
            return false;
        }
        String trimmed = rawMessage.trim();
        if (!trimmed.startsWith("/")) {
            return false;
        }
        String body = trimmed.substring(1).trim();
        if (body.isEmpty()) {
            return false;
        }
        int spaceIdx = body.indexOf(' ');
        String command = spaceIdx >= 0 ? body.substring(0, spaceIdx) : body;
        int colonIdx = command.indexOf(':');
        if (colonIdx >= 0 && colonIdx + 1 < command.length()) {
            command = command.substring(colonIdx + 1);
        }
        return BLOCKED_CHAT_COMMANDS.contains(command.toLowerCase(Locale.ROOT));
    }

    public static boolean shouldRouteDefaultChatToTeam(SettingEnums.ChatChannel defaultChannel, MatchState state) {
        return defaultChannel == SettingEnums.ChatChannel.TEAM;
    }
}
