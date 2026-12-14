package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.ChatPolicy;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatPolicyTest {
    @Test
    void muteRulesApplyToEliminatedAndSpectatorsDuringActiveMatchOnly() {
        assertFalse(ChatPolicy.isMuted(ManhuntTeam.SPECTATOR, MatchState.LOBBY, false));
        assertFalse(ChatPolicy.isMuted(ManhuntTeam.RUNNER, MatchState.LOBBY, true));

        assertTrue(ChatPolicy.isMuted(ManhuntTeam.SPECTATOR, MatchState.RUNNING, false));
        assertTrue(ChatPolicy.isMuted(ManhuntTeam.SPECTATOR, MatchState.PAUSED, false));
        assertTrue(ChatPolicy.isMuted(ManhuntTeam.RUNNER, MatchState.RUNNING, true));
        assertFalse(ChatPolicy.isMuted(ManhuntTeam.RUNNER, MatchState.RUNNING, false));
        assertFalse(ChatPolicy.isMuted(ManhuntTeam.HUNTER, MatchState.RUNNING, false));

        // Lifted in ENDED (END-3)
        assertFalse(ChatPolicy.isMuted(ManhuntTeam.RUNNER, MatchState.ENDED, true));
        assertFalse(ChatPolicy.isMuted(ManhuntTeam.SPECTATOR, MatchState.ENDED, false));
    }

    @Test
    void blockedCommandsAndDefaultChannelRouting() {
        assertTrue(ChatPolicy.isBlockedChatCommand("/msg Dream hi"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/tell Steve hi"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/w Steve hi"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/me waves"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/teammsg secret"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/tm secret"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/tc secret"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/gc hello"));
        assertTrue(ChatPolicy.isBlockedChatCommand("/minecraft:tell Steve hi"));
        assertFalse(ChatPolicy.isBlockedChatCommand("/manhunt status"));
        assertFalse(ChatPolicy.isBlockedChatCommand("/mh spectate free"));

        assertFalse(ChatPolicy.shouldRouteDefaultChatToTeam(SettingEnums.ChatChannel.GLOBAL, MatchState.RUNNING));
        assertTrue(ChatPolicy.shouldRouteDefaultChatToTeam(SettingEnums.ChatChannel.TEAM, MatchState.RUNNING));
    }
}
