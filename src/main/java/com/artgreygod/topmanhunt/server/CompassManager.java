package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CompassManager {
    public static final String TRACKER_TAG = "top-manhunt:tracker";
    private static final long CLICK_DEBOUNCE_TICKS = 4L;

    private static final class PendingDeparture {
        final String fromDimId;
        final CompassTrackerData.BlockCoord fromPos;

        PendingDeparture(String fromDimId, CompassTrackerData.BlockCoord fromPos) {
            this.fromDimId = fromDimId;
            this.fromPos = fromPos;
        }
    }

    private final Map<UUID, Long> lastClickTick = new HashMap<UUID, Long>();
    private final Map<UUID, PendingDeparture> pendingDepartures = new HashMap<UUID, PendingDeparture>();

    public static boolean isTrackerCompass(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() != Items.COMPASS || !stack.hasTag()) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(TRACKER_TAG);
    }

    public static ItemStack createTrackerCompass() {
        ItemStack stack = new ItemStack(Items.COMPASS);
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(TRACKER_TAG, true);
        tag.putBoolean("LodestoneTracked", false);
        tag.put("LodestonePos", NbtHelper.fromBlockPos(BlockPos.ORIGIN));
        tag.putString("LodestoneDimension", World.NETHER.getValue().toString());
        stack.setCustomName(new TranslatableText("top-manhunt.compass.default_name").formatted(Formatting.GOLD));
        return stack;
    }

    public boolean isBoundProtectionActive(ManhuntManager manager, ServerPlayerEntity player) {
        return manager != null
                && player != null
                && manager.getSettings().compassBound
                && manager.getStateMachine().getState().isActiveMatch();
    }

    public boolean isEligibleForCompass(ManhuntManager manager, ServerPlayerEntity player) {
        if (manager == null || player == null || manager.getHandshakeManager().isPending(player.getUuid())) {
            return false;
        }
        MatchStateMachine sm = manager.getStateMachine();
        MatchState state = sm.getState();
        if (!state.isActiveMatch()) {
            return false;
        }
        MatchState effective = state == MatchState.PAUSED ? sm.getPausedFromState() : state;
        if (effective == null) {
            effective = state;
        }
        ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
        if (team == ManhuntTeam.HUNTER) {
            return effective == MatchState.RUNNING;
        }
        if (team == ManhuntTeam.RUNNER) {
            return manager.getSettings().compassRunnerTracker
                    && !manager.getRuntimeData().isEliminated(player.getUuid())
                    && (effective == MatchState.HEAD_START || effective == MatchState.RUNNING);
        }
        return false;
    }

    public void tick(MinecraftServer server, ManhuntManager manager) {
        MatchState state = manager.getStateMachine().getState();
        if (!state.isActiveMatch()) {
            return;
        }

        // Keep last-known positions current for all online verified runners and hunters.
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (manager.getHandshakeManager().isPending(player.getUuid())) {
                continue;
            }
            ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
            if (team == ManhuntTeam.RUNNER || team == ManhuntTeam.HUNTER) {
                if (team == ManhuntTeam.RUNNER && manager.getRuntimeData().isEliminated(player.getUuid())) {
                    continue;
                }
                String dimId = player.getServerWorld().getRegistryKey().getValue().toString();
                BlockPos bp = player.getBlockPos();
                manager.getCompassData().updatePosition(player.getUuid(), dimId, bp.getX(), bp.getY(), bp.getZ(), true);
            }
        }

        long serverTick = manager.getServerTick();
        ManhuntSettings settings = manager.getSettings();

        if (serverTick % 20L == 0L && settings.compassBound) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (shouldAutoIssueFor(manager, player)) {
                    giveCompassIfMissing(server, manager, player);
                }
            }
        }

        if (settings.compassUpdateMode == SettingEnums.CompassUpdateMode.AUTO
                && (serverTick % (long) Math.max(1, settings.compassUpdateIntervalTicks) == 0L)) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (isEligibleForCompass(manager, player)) {
                    updatePlayerCompass(server, manager, player, false);
                }
            }
        }
    }

    private boolean shouldAutoIssueFor(ManhuntManager manager, ServerPlayerEntity player) {
        if (!isEligibleForCompass(manager, player)) {
            return false;
        }
        ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
        if (team == ManhuntTeam.HUNTER) {
            return manager.getSettings().compassGiveOnRelease;
        }
        return team == ManhuntTeam.RUNNER && manager.getSettings().compassRunnerTracker;
    }

    public void giveCompassToHuntersOnRelease(MinecraftServer server, ManhuntManager manager) {
        if (!manager.getSettings().compassGiveOnRelease) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!manager.getHandshakeManager().isPending(player.getUuid())
                    && manager.getTeams().getTeam(player.getUuid()) == ManhuntTeam.HUNTER) {
                giveCompassIfMissing(server, manager, player);
            }
        }
    }

    public void giveCompassToRunnersIfEnabled(MinecraftServer server, ManhuntManager manager) {
        if (!manager.getSettings().compassRunnerTracker) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!manager.getHandshakeManager().isPending(player.getUuid())
                    && manager.getTeams().getTeam(player.getUuid()) == ManhuntTeam.RUNNER
                    && !manager.getRuntimeData().isEliminated(player.getUuid())) {
                giveCompassIfMissing(server, manager, player);
            }
        }
    }

    public void onPlayerRespawn(MinecraftServer server, ManhuntManager manager, ServerPlayerEntity player) {
        if (!isEligibleForCompass(manager, player)) {
            return;
        }
        ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
        if (team == ManhuntTeam.HUNTER) {
            giveCompassIfMissing(server, manager, player);
        } else if (team == ManhuntTeam.RUNNER && manager.getSettings().compassRunnerTracker) {
            giveCompassIfMissing(server, manager, player);
        }
    }

    public void giveCompassIfMissing(MinecraftServer server, ManhuntManager manager, ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        boolean found = false;
        boolean enforceSingle = manager.getSettings().compassBound;
        PlayerInventory inv = player.inventory;

        if (isTrackerCompass(inv.getCursorStack())) {
            found = true;
        }
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (isTrackerCompass(stack)) {
                if (!found) {
                    found = true;
                } else if (enforceSingle) {
                    inv.setStack(i, ItemStack.EMPTY);
                }
            }
        }

        if (!found) {
            ItemStack compass = createTrackerCompass();
            CompassTrackerData.TrackingResolution res = resolveForPlayer(server, manager, player);
            applyResolutionToStack(compass, player.getServerWorld().getRegistryKey().getValue().toString(),
                    manager.getTeams().getTeam(player.getUuid()) == ManhuntTeam.RUNNER, res);
            if (!inv.insertStack(compass)) {
                // Inventory is temporarily full; keep waiting for a free slot if bound, or drop only if unbound.
                if (!enforceSingle) {
                    player.dropItem(compass, false);
                }
            }
            player.currentScreenHandler.sendContentUpdates();
        } else {
            updatePlayerCompass(server, manager, player, false);
        }
    }

    public void removeAllTrackers(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            removeTrackersFromPlayer(player);
        }
    }

    public void removeTrackersFromPlayer(ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        PlayerInventory inv = player.inventory;
        if (isTrackerCompass(inv.getCursorStack())) {
            inv.setCursorStack(ItemStack.EMPTY);
        }
        for (int i = 0; i < inv.size(); i++) {
            if (isTrackerCompass(inv.getStack(i))) {
                inv.setStack(i, ItemStack.EMPTY);
            }
        }
        player.currentScreenHandler.sendContentUpdates();
    }

    public void stripBoundTrackersBeforeDeathDrop(ServerPlayerEntity player, ManhuntManager manager) {
        if (isBoundProtectionActive(manager, player) && !manager.shouldKeepInventory(player)) {
            removeTrackersFromPlayer(player);
        }
    }

    public boolean onTrackerRightClick(MinecraftServer server, ManhuntManager manager, ServerPlayerEntity player) {
        if (player == null || !isEligibleForCompass(manager, player)) {
            return false;
        }
        long tick = manager.getServerTick();
        Long last = lastClickTick.get(player.getUuid());
        if (last != null && (tick - last.longValue()) < CLICK_DEBOUNCE_TICKS) {
            return true;
        }
        lastClickTick.put(player.getUuid(), Long.valueOf(tick));

        ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
        if (team == ManhuntTeam.HUNTER) {
            boolean shouldSwitch = manager.getSettings().compassUpdateMode == SettingEnums.CompassUpdateMode.AUTO
                    || player.isSneaking();
            if (shouldSwitch) {
                List<UUID> livingRunners = getLivingRunnerIds(manager);
                manager.getCompassData().cycleNextRunner(player.getUuid(), livingRunners);
                manager.saveWorldData();
            }
            updatePlayerCompass(server, manager, player, true);
            return true;
        }
        if (team == ManhuntTeam.RUNNER && manager.getSettings().compassRunnerTracker) {
            updatePlayerCompass(server, manager, player, true);
            return true;
        }
        return false;
    }

    public void updatePlayerCompass(MinecraftServer server, ManhuntManager manager,
                                    ServerPlayerEntity player, boolean sendActionBar) {
        if (player == null) {
            return;
        }
        String holderDimId = player.getServerWorld().getRegistryKey().getValue().toString();
        boolean isRunnerTracker = manager.getTeams().getTeam(player.getUuid()) == ManhuntTeam.RUNNER;
        CompassTrackerData.TrackingResolution res = resolveForPlayer(server, manager, player);

        boolean changed = false;
        PlayerInventory inv = player.inventory;
        if (isTrackerCompass(inv.getCursorStack())) {
            changed |= applyResolutionToStack(inv.getCursorStack(), holderDimId, isRunnerTracker, res);
        }
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (isTrackerCompass(stack)) {
                changed |= applyResolutionToStack(stack, holderDimId, isRunnerTracker, res);
            }
        }
        if (changed) {
            player.currentScreenHandler.sendContentUpdates();
        }

        if (sendActionBar) {
            sendTrackingActionBar(player, isRunnerTracker, res);
        }
    }

    public CompassTrackerData.TrackingResolution resolveForPlayer(MinecraftServer server, ManhuntManager manager,
                                                                    ServerPlayerEntity player) {
        if (player == null || manager == null) {
            return CompassTrackerData.TrackingResolution.noTarget();
        }
        ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
        String holderDimId = player.getServerWorld().getRegistryKey().getValue().toString();
        Map<UUID, String> names = buildNameLookup(manager);
        SettingEnums.CrossDimensionMode crossMode = manager.getSettings().compassCrossDimensionMode;

        if (team == ManhuntTeam.HUNTER) {
            List<UUID> livingRunners = getLivingRunnerIds(manager);
            return manager.getCompassData().resolveForHunter(
                    player.getUuid(),
                    holderDimId,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    livingRunners,
                    names,
                    crossMode
            );
        }
        if (team == ManhuntTeam.RUNNER && manager.getSettings().compassRunnerTracker) {
            List<UUID> onlineHunters = getOnlineHunterIds(server, manager);
            return manager.getCompassData().resolveNearestHunterForRunner(
                    holderDimId,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    onlineHunters,
                    names,
                    crossMode
            );
        }
        return CompassTrackerData.TrackingResolution.noTarget();
    }

    public static boolean applyResolutionToStack(ItemStack stack, String holderDimId, boolean isRunnerTracker,
                                                 CompassTrackerData.TrackingResolution res) {
        if (!isTrackerCompass(stack) || res == null) {
            return false;
        }
        BlockPos desiredPos;
        String desiredDim;
        if (res.getMode() == CompassTrackerData.ResolutionMode.SAME_DIMENSION
                || res.getMode() == CompassTrackerData.ResolutionMode.LAST_PORTAL) {
            desiredPos = new BlockPos(res.getTargetX(), res.getTargetY(), res.getTargetZ());
            desiredDim = holderDimId;
        } else {
            desiredPos = BlockPos.ORIGIN;
            desiredDim = World.NETHER.getValue().toString().equals(holderDimId)
                    ? World.OVERWORLD.getValue().toString()
                    : World.NETHER.getValue().toString();
        }

        Text desiredName;
        if (res.getMode() == CompassTrackerData.ResolutionMode.NO_TARGET) {
            desiredName = new TranslatableText(
                    isRunnerTracker ? "top-manhunt.compass.runner_no_target" : "top-manhunt.compass.no_target"
            ).formatted(Formatting.GRAY);
        } else if (!res.isTargetOnline()) {
            desiredName = new TranslatableText(
                    isRunnerTracker ? "top-manhunt.compass.runner_target_offline" : "top-manhunt.compass.target_offline",
                    res.getTargetName()
            ).formatted(Formatting.YELLOW);
        } else {
            desiredName = new TranslatableText(
                    isRunnerTracker ? "top-manhunt.compass.runner_target" : "top-manhunt.compass.target",
                    res.getTargetName()
            ).formatted(isRunnerTracker ? Formatting.GREEN : Formatting.GOLD);
        }

        CompoundTag tag = stack.getOrCreateTag();
        boolean changed = false;

        if (!tag.contains("LodestoneTracked") || tag.getBoolean("LodestoneTracked")) {
            tag.putBoolean("LodestoneTracked", false);
            changed = true;
        }
        if (!desiredDim.equals(tag.getString("LodestoneDimension"))) {
            tag.putString("LodestoneDimension", desiredDim);
            changed = true;
        }
        CompoundTag desiredPosTag = NbtHelper.fromBlockPos(desiredPos);
        if (!desiredPosTag.equals(tag.getCompound("LodestonePos"))) {
            tag.put("LodestonePos", desiredPosTag);
            changed = true;
        }
        if (!stack.hasCustomName() || !Text.Serializer.toJson(desiredName).equals(tag.getCompound("display").getString("Name"))) {
            stack.setCustomName(desiredName);
            changed = true;
        }
        return changed;
    }

    private void sendTrackingActionBar(ServerPlayerEntity player, boolean isRunnerTracker,
                                       CompassTrackerData.TrackingResolution res) {
        if (res.getMode() == CompassTrackerData.ResolutionMode.NO_TARGET) {
            AnnouncementHelper.sendActionBar(player, new TranslatableText(
                    isRunnerTracker ? "top-manhunt.compass.action.no_hunters" : "top-manhunt.compass.action.no_runners"
            ).formatted(Formatting.GRAY));
            return;
        }

        String displayTarget = res.isTargetOnline()
                ? res.getTargetName()
                : res.getTargetName() + " (offline)";

        if (res.getMode() == CompassTrackerData.ResolutionMode.SAME_DIMENSION) {
            AnnouncementHelper.sendActionBar(player, new TranslatableText(
                    "top-manhunt.compass.action.tracking",
                    displayTarget
            ).formatted(res.isTargetOnline() ? Formatting.GREEN : Formatting.YELLOW));
        } else if (res.getMode() == CompassTrackerData.ResolutionMode.LAST_PORTAL) {
            AnnouncementHelper.sendActionBar(player, new TranslatableText(
                    "top-manhunt.compass.action.last_portal",
                    displayTarget
            ).formatted(Formatting.AQUA));
        } else {
            AnnouncementHelper.sendActionBar(player, new TranslatableText(
                    "top-manhunt.compass.action.other_dimension",
                    displayTarget
            ).formatted(Formatting.LIGHT_PURPLE));
        }
    }

    public boolean shouldCancelSlotClick(ScreenHandler handler, int slotIndex, int clickData,
                                         SlotActionType actionType, ServerPlayerEntity player, ManhuntManager manager) {
        if (!isBoundProtectionActive(manager, player)) {
            return false;
        }

        ItemStack cursor = player.inventory.getCursorStack();
        boolean cursorIsTracker = isTrackerCompass(cursor);

        if (slotIndex == -999 && cursorIsTracker) {
            return true;
        }

        Slot slot = (slotIndex >= 0 && slotIndex < handler.slots.size()) ? handler.slots.get(slotIndex) : null;
        boolean slotIsTracker = slot != null && isTrackerCompass(slot.getStack());
        boolean isExternalSlot = slot != null && slot.inventory != player.inventory;

        if (actionType == SlotActionType.THROW && slotIsTracker) {
            return true;
        }
        if (actionType == SlotActionType.QUICK_MOVE && slotIsTracker && !(handler instanceof PlayerScreenHandler)) {
            return true;
        }
        if (actionType == SlotActionType.SWAP && isExternalSlot) {
            if (slotIsTracker) {
                return true;
            }
            if (clickData >= 0 && clickData < 9 && isTrackerCompass(player.inventory.getStack(clickData))) {
                return true;
            }
            if (clickData == 40 && isTrackerCompass(player.getOffHandStack())) {
                return true;
            }
        }
        if (isExternalSlot && (cursorIsTracker || slotIsTracker)) {
            return true;
        }
        if (actionType == SlotActionType.QUICK_CRAFT && cursorIsTracker && !(handler instanceof PlayerScreenHandler)) {
            return true;
        }
        return false;
    }

    public void resyncInventoryAfterBlockedClick(ScreenHandler handler, ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        if (handler != null) {
            player.onHandlerRegistered(handler, handler.getStacks());
        }
        player.updateCursorStack();
    }

    public boolean handleBoundDropPrevented(ServerPlayerEntity player, ItemStack droppedStack, ManhuntManager manager) {
        if (!isBoundProtectionActive(manager, player) || !isTrackerCompass(droppedStack)) {
            return false;
        }
        if (!hasTrackerInInventory(player)) {
            player.inventory.insertStack(droppedStack.copy());
        }
        resyncInventoryAfterBlockedClick(player.currentScreenHandler, player);
        return true;
    }

    private static boolean hasTrackerInInventory(ServerPlayerEntity player) {
        PlayerInventory inv = player.inventory;
        if (isTrackerCompass(inv.getCursorStack())) {
            return true;
        }
        for (int i = 0; i < inv.size(); i++) {
            if (isTrackerCompass(inv.getStack(i))) {
                return true;
            }
        }
        return false;
    }

    public void recordDimensionChangeStart(ServerPlayerEntity player, ManhuntManager manager) {
        if (player == null || manager == null || !manager.getStateMachine().getState().isActiveMatch()) {
            return;
        }
        String fromDimId = player.getServerWorld().getRegistryKey().getValue().toString();
        BlockPos bp = player.getBlockPos();
        pendingDepartures.put(player.getUuid(), new PendingDeparture(
                fromDimId,
                new CompassTrackerData.BlockCoord(bp.getX(), bp.getY(), bp.getZ())
        ));
    }

    public void recordDimensionChangeEnd(ServerPlayerEntity player, ManhuntManager manager) {
        if (player == null || manager == null) {
            return;
        }
        PendingDeparture dep = pendingDepartures.remove(player.getUuid());
        if (dep == null || !manager.getStateMachine().getState().isActiveMatch()) {
            return;
        }
        String toDimId = player.getServerWorld().getRegistryKey().getValue().toString();
        if (dep.fromDimId.equals(toDimId)) {
            return;
        }
        BlockPos bp = player.getBlockPos();
        manager.getCompassData().recordPortalTransition(
                player.getUuid(),
                dep.fromDimId,
                dep.fromPos,
                toDimId,
                new CompassTrackerData.BlockCoord(bp.getX(), bp.getY(), bp.getZ())
        );
        manager.getCompassData().updatePosition(player.getUuid(), toDimId, bp.getX(), bp.getY(), bp.getZ(), true);
        manager.saveWorldData();
    }

    public void clearTransientState() {
        lastClickTick.clear();
        pendingDepartures.clear();
    }

    public void onPlayerDisconnect(UUID uuid) {
        if (uuid != null) {
            lastClickTick.remove(uuid);
            pendingDepartures.remove(uuid);
        }
    }

    private List<UUID> getLivingRunnerIds(ManhuntManager manager) {
        List<UUID> living = new ArrayList<UUID>();
        for (UUID id : manager.getTeams().getPlayersOnTeam(ManhuntTeam.RUNNER)) {
            if (!manager.getRuntimeData().isEliminated(id)) {
                living.add(id);
            }
        }
        return living;
    }

    private List<UUID> getOnlineHunterIds(MinecraftServer server, ManhuntManager manager) {
        List<UUID> hunters = new ArrayList<UUID>();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!manager.getHandshakeManager().isPending(p.getUuid())
                    && manager.getTeams().getTeam(p.getUuid()) == ManhuntTeam.HUNTER) {
                hunters.add(p.getUuid());
            }
        }
        return hunters;
    }

    private Map<UUID, String> buildNameLookup(ManhuntManager manager) {
        Map<UUID, String> map = new LinkedHashMap<UUID, String>();
        for (UUID id : manager.getTeams().getPlayersOnTeam(ManhuntTeam.RUNNER)) {
            map.put(id, manager.getDisplayNameForUuid(id));
        }
        for (UUID id : manager.getTeams().getPlayersOnTeam(ManhuntTeam.HUNTER)) {
            map.put(id, manager.getDisplayNameForUuid(id));
        }
        return map;
    }
}
