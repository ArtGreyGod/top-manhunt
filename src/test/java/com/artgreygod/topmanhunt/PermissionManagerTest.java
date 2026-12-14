package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.PermissionManager;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionManagerTest {
    @Test
    void dedicatedMainHostAndOpFallback() {
        PermissionManager pm = new PermissionManager();
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        UUID u3 = UUID.randomUUID();

        // Configured main host overrides op4 fallback
        PermissionManager.ActorContext namedHost = new PermissionManager.ActorContext(u1, "ArtGreyGod", 0, false, false, true, "ArtGreyGod");
        PermissionManager.ActorContext otherOp4 = new PermissionManager.ActorContext(u2, "FriendOp", 4, false, false, true, "ArtGreyGod");
        PermissionManager.ActorContext normal = new PermissionManager.ActorContext(u3, "Regular", 0, false, false, true, "ArtGreyGod");

        assertTrue(pm.isMainHost(namedHost));
        assertFalse(pm.isMainHost(otherOp4));
        assertTrue(pm.isCoHost(otherOp4)); // op >= 2 auto co-host (Q2)
        assertFalse(pm.isCoHost(normal));

        // When configuredMainHost is empty, op >= 4 is main host
        PermissionManager.ActorContext fallbackOp4 = new PermissionManager.ActorContext(u2, "FriendOp", 4, false, false, true, "");
        assertTrue(pm.isMainHost(fallbackOp4));

        // Console always has main host power
        assertTrue(pm.isMainHost(PermissionManager.ActorContext.console("ArtGreyGod")));
    }

    @Test
    void coHostPermissionsAndRevokingOpCohost() {
        PermissionManager pm = new PermissionManager();
        UUID op2Id = UUID.randomUUID();
        UUID guestId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();

        PermissionManager.ActorContext lanHost = new PermissionManager.ActorContext(hostId, "Host", 0, false, true, false, "");
        PermissionManager.ActorContext op2 = new PermissionManager.ActorContext(op2Id, "ModFriend", 2, false, false, false, "");
        PermissionManager.ActorContext guest = new PermissionManager.ActorContext(guestId, "Guest", 0, false, false, false, "");

        assertTrue(pm.isMainHost(lanHost));
        assertTrue(pm.canEditSetting(lanHost, "spectator.defaultMode"));

        // Auto co-host op >= 2 starts with all 5 permissions
        assertTrue(pm.hasPermission(op2, HostPermission.START_MATCH));
        assertFalse(pm.canEditSetting(op2, "spectator.defaultMode")); // main-host only

        // Main host restricts startMatch for op2
        pm.setCoHostPermission(op2Id, "ModFriend", HostPermission.START_MATCH, false);
        assertFalse(pm.hasPermission(op2, HostPermission.START_MATCH));
        assertTrue(pm.hasPermission(op2, HostPermission.CHANGE_SETTINGS));

        // Main host revokes op2 co-host completely
        assertTrue(pm.removeCoHost(op2Id, "ModFriend", true));
        assertFalse(pm.isCoHost(op2));
        assertFalse(pm.hasPermission(op2, HostPermission.CHANGE_SETTINGS));

        // Explicit co-host add and transfer main host
        pm.addCoHost(guestId, "Guest");
        assertTrue(pm.hasPermission(guest, HostPermission.RESET));

        pm.transferMainHost(guestId, "Guest");
        assertTrue(pm.isMainHost(guest));
        assertFalse(pm.isMainHost(lanHost));

        // Persistence round-trip preserves transfer and revocations
        PermissionManager reloaded = PermissionManager.fromJson(pm.toJson());
        assertEquals(guestId, reloaded.getMainHostUuid());
        assertTrue(reloaded.isMainHost(guest));
        assertFalse(reloaded.isCoHost(op2));
    }
}
