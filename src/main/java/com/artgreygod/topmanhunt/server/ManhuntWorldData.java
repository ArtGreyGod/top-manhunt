package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import com.artgreygod.topmanhunt.core.DisconnectPenaltyTracker;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import com.artgreygod.topmanhunt.core.PermissionManager;
import com.artgreygod.topmanhunt.core.TeamManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.function.Supplier;

public class ManhuntWorldData extends PersistentState {
    public static final String STATE_ID = TopManhuntMod.MOD_ID;
    private static final int DATA_VERSION = 1;

    private ManhuntSettings settings = new ManhuntSettings();
    private PermissionManager permissions = new PermissionManager();
    private TeamManager teams = new TeamManager();
    private MatchStateMachine stateMachine = new MatchStateMachine();
    private MatchRuntimeData runtimeData = new MatchRuntimeData();
    private CompassTrackerData compassData = new CompassTrackerData();
    private DisconnectPenaltyTracker disconnectTracker = new DisconnectPenaltyTracker();

    public ManhuntWorldData() {
        super(STATE_ID);
    }

    public static ManhuntWorldData getOrCreate(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(new Supplier<ManhuntWorldData>() {
            @Override
            public ManhuntWorldData get() {
                return new ManhuntWorldData();
            }
        }, STATE_ID);
    }

    public ManhuntSettings getSettings() {
        return settings;
    }

    public void setSettings(ManhuntSettings settings) {
        this.settings = settings == null ? new ManhuntSettings() : settings;
        this.settings.validateAndSanitize();
        markDirty();
    }

    public PermissionManager getPermissions() {
        return permissions;
    }

    public TeamManager getTeams() {
        return teams;
    }

    public MatchStateMachine getStateMachine() {
        return stateMachine;
    }

    public MatchRuntimeData getRuntimeData() {
        return runtimeData;
    }

    public CompassTrackerData getCompassData() {
        return compassData;
    }

    public DisconnectPenaltyTracker getDisconnectTracker() {
        return disconnectTracker;
    }

    @Override
    public void fromTag(CompoundTag tag) {
        if (tag == null) {
            return;
        }
        if (tag.contains("settings")) {
            try {
                settings = ManhuntSettings.fromJson(tag.getString("settings"));
            } catch (RuntimeException ex) {
                TopManhuntMod.LOGGER.warn("Failed to parse saved settings, using defaults", ex);
                settings = new ManhuntSettings();
            }
        }
        if (tag.contains("permissions")) {
            permissions = PermissionManager.fromJson(tag.getString("permissions"));
        }
        if (tag.contains("teams")) {
            teams = TeamManager.fromJson(tag.getString("teams"));
        }
        if (tag.contains("matchState")) {
            stateMachine = MatchStateMachine.fromJson(tag.getString("matchState"));
        }
        if (tag.contains("runtimeData")) {
            runtimeData = MatchRuntimeData.fromJson(tag.getString("runtimeData"));
        }
        if (tag.contains("compassData")) {
            compassData = CompassTrackerData.fromJson(tag.getString("compassData"));
        }
        if (tag.contains("disconnectTracker")) {
            disconnectTracker = DisconnectPenaltyTracker.fromJson(tag.getString("disconnectTracker"));
        }
        if (stateMachine.onWorldReload()) {
            markDirty();
        }
    }

    @Override
    public CompoundTag toTag(CompoundTag tag) {
        tag.putInt("dataVersion", DATA_VERSION);
        tag.putString("settings", settings.toJson());
        tag.putString("permissions", permissions.toJson());
        tag.putString("teams", teams.toJson());
        tag.putString("matchState", stateMachine.toJson());
        tag.putString("runtimeData", runtimeData.toJson());
        tag.putString("compassData", compassData.toJson());
        tag.putString("disconnectTracker", disconnectTracker.toJson());
        return tag;
    }
}
