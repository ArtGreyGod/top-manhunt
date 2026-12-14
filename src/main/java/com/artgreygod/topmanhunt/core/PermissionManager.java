package com.artgreygod.topmanhunt.core;

import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PermissionManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class ActorContext {
        private final UUID uuid;
        private final String name;
        private final int vanillaOpLevel;
        private final boolean console;
        private final boolean integratedHost;
        private final boolean dedicated;
        private final String configuredMainHost;

        public ActorContext(UUID uuid, String name, int vanillaOpLevel, boolean console,
                            boolean integratedHost, boolean dedicated, String configuredMainHost) {
            this.uuid = uuid;
            this.name = name == null ? "" : name;
            this.vanillaOpLevel = vanillaOpLevel;
            this.console = console;
            this.integratedHost = integratedHost;
            this.dedicated = dedicated;
            this.configuredMainHost = configuredMainHost == null ? "" : configuredMainHost.trim();
        }

        public static ActorContext console(String configuredMainHost) {
            return new ActorContext(null, "CONSOLE", 4, true, false, true, configuredMainHost);
        }

        public UUID getUuid() {
            return uuid;
        }

        public String getName() {
            return name;
        }

        public int getVanillaOpLevel() {
            return vanillaOpLevel;
        }

        public boolean isConsole() {
            return console;
        }

        public boolean isIntegratedHost() {
            return integratedHost;
        }

        public boolean isDedicated() {
            return dedicated;
        }

        public String getConfiguredMainHost() {
            return configuredMainHost;
        }
    }

    private UUID mainHostUuid;
    private String mainHostName = "";
    private final Map<UUID, CoHostPermissions> coHostOverrides = new LinkedHashMap<UUID, CoHostPermissions>();
    private final Set<UUID> explicitCoHosts = new LinkedHashSet<UUID>();
    private final Set<UUID> revokedOpCoHosts = new LinkedHashSet<UUID>();
    private final Map<UUID, String> knownNames = new LinkedHashMap<UUID, String>();

    public boolean isMainHost(ActorContext actor) {
        if (actor == null) {
            return false;
        }
        if (actor.isConsole()) {
            return true;
        }
        if (mainHostUuid != null) {
            return mainHostUuid.equals(actor.getUuid());
        }
        if (!actor.isDedicated()) {
            return actor.isIntegratedHost();
        }
        if (!actor.getConfiguredMainHost().isEmpty()) {
            return actor.getName().equalsIgnoreCase(actor.getConfiguredMainHost());
        }
        return actor.getVanillaOpLevel() >= 4;
    }

    public boolean isCoHost(ActorContext actor) {
        if (actor == null || actor.getUuid() == null) {
            return false;
        }
        if (isMainHost(actor)) {
            return false;
        }
        if (explicitCoHosts.contains(actor.getUuid())) {
            return true;
        }
        return actor.getVanillaOpLevel() >= 2 && !revokedOpCoHosts.contains(actor.getUuid());
    }

    public boolean hasPermission(ActorContext actor, HostPermission permission) {
        if (permission == null) {
            return false;
        }
        if (isMainHost(actor)) {
            return true;
        }
        if (!isCoHost(actor)) {
            return false;
        }
        return getEffectiveCoHostPermissions(actor.getUuid()).has(permission);
    }

    public boolean canEditSetting(ActorContext actor, String settingKey) {
        if (SettingsRegistry.isMainHostOnly(settingKey)) {
            return isMainHost(actor);
        }
        return hasPermission(actor, HostPermission.CHANGE_SETTINGS);
    }

    public CoHostPermissions getEffectiveCoHostPermissions(UUID uuid) {
        CoHostPermissions perms = coHostOverrides.get(uuid);
        if (perms == null) {
            return CoHostPermissions.allGranted();
        }
        return perms.copy();
    }

    public void recordKnownPlayer(UUID uuid, String name) {
        if (uuid != null && name != null && !name.trim().isEmpty()) {
            knownNames.put(uuid, name.trim());
        }
    }

    public String getKnownName(UUID uuid) {
        return knownNames.get(uuid);
    }

    public Map<UUID, String> getKnownNames() {
        return Collections.unmodifiableMap(knownNames);
    }

    public void addCoHost(UUID uuid, String name) {
        if (uuid == null) {
            return;
        }
        recordKnownPlayer(uuid, name);
        revokedOpCoHosts.remove(uuid);
        explicitCoHosts.add(uuid);
        if (!coHostOverrides.containsKey(uuid)) {
            coHostOverrides.put(uuid, CoHostPermissions.allGranted());
        }
    }

    public boolean removeCoHost(UUID uuid, String name, boolean targetIsOpLevelTwoOrHigher) {
        if (uuid == null) {
            return false;
        }
        recordKnownPlayer(uuid, name);
        boolean wasExplicit = explicitCoHosts.remove(uuid);
        boolean hadOverride = coHostOverrides.remove(uuid) != null;
        if (targetIsOpLevelTwoOrHigher) {
            boolean newlyRevoked = revokedOpCoHosts.add(uuid);
            return wasExplicit || hadOverride || newlyRevoked;
        }
        return wasExplicit || hadOverride;
    }

    public void setCoHostPermission(UUID uuid, String name, HostPermission perm, boolean allowed) {
        if (uuid == null || perm == null) {
            return;
        }
        recordKnownPlayer(uuid, name);
        CoHostPermissions perms = coHostOverrides.get(uuid);
        if (perms == null) {
            perms = CoHostPermissions.allGranted();
            coHostOverrides.put(uuid, perms);
        }
        perms.set(perm, allowed);
    }

    public void transferMainHost(UUID newMainHostUuid, String newMainHostName) {
        if (newMainHostUuid == null) {
            return;
        }
        this.mainHostUuid = newMainHostUuid;
        this.mainHostName = newMainHostName == null ? "" : newMainHostName.trim();
        recordKnownPlayer(newMainHostUuid, this.mainHostName);
        explicitCoHosts.remove(newMainHostUuid);
        coHostOverrides.remove(newMainHostUuid);
        revokedOpCoHosts.remove(newMainHostUuid);
    }

    public UUID getMainHostUuid() {
        return mainHostUuid;
    }

    public String getMainHostName() {
        return mainHostName;
    }

    public Set<UUID> getExplicitCoHosts() {
        return Collections.unmodifiableSet(explicitCoHosts);
    }

    public Set<UUID> getRevokedOpCoHosts() {
        return Collections.unmodifiableSet(revokedOpCoHosts);
    }

    public boolean isExplicitOrModifiedCoHost(UUID uuid) {
        return explicitCoHosts.contains(uuid) || coHostOverrides.containsKey(uuid);
    }

    public String toJson() {
        Data data = new Data();
        data.mainHostUuid = mainHostUuid == null ? null : mainHostUuid.toString();
        data.mainHostName = mainHostName;
        for (UUID uuid : explicitCoHosts) {
            data.explicitCoHosts.add(uuid.toString());
        }
        for (UUID uuid : revokedOpCoHosts) {
            data.revokedOpCoHosts.add(uuid.toString());
        }
        for (Map.Entry<UUID, CoHostPermissions> entry : coHostOverrides.entrySet()) {
            data.coHostOverrides.put(entry.getKey().toString(), entry.getValue().toKeyMap());
        }
        for (Map.Entry<UUID, String> entry : knownNames.entrySet()) {
            data.knownNames.put(entry.getKey().toString(), entry.getValue());
        }
        return GSON.toJson(data);
    }

    public static PermissionManager fromJson(String json) {
        PermissionManager manager = new PermissionManager();
        if (json == null || json.trim().isEmpty()) {
            return manager;
        }
        try {
            Data data = GSON.fromJson(json, Data.class);
            if (data == null) {
                return manager;
            }
            manager.mainHostUuid = parseUuid(data.mainHostUuid);
            manager.mainHostName = data.mainHostName == null ? "" : data.mainHostName;
            if (data.explicitCoHosts != null) {
                for (String s : data.explicitCoHosts) {
                    UUID id = parseUuid(s);
                    if (id != null) {
                        manager.explicitCoHosts.add(id);
                    }
                }
            }
            if (data.revokedOpCoHosts != null) {
                for (String s : data.revokedOpCoHosts) {
                    UUID id = parseUuid(s);
                    if (id != null) {
                        manager.revokedOpCoHosts.add(id);
                    }
                }
            }
            if (data.coHostOverrides != null) {
                for (Map.Entry<String, Map<String, Boolean>> entry : data.coHostOverrides.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null) {
                        manager.coHostOverrides.put(id, CoHostPermissions.fromKeyMap(entry.getValue()));
                    }
                }
            }
            if (data.knownNames != null) {
                for (Map.Entry<String, String> entry : data.knownNames.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null && entry.getValue() != null) {
                        manager.knownNames.put(id, entry.getValue());
                    }
                }
            }
        } catch (JsonSyntaxException ignored) {
            return new PermissionManager();
        }
        return manager;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static final class Data {
        String mainHostUuid;
        String mainHostName = "";
        Set<String> explicitCoHosts = new LinkedHashSet<String>();
        Set<String> revokedOpCoHosts = new LinkedHashSet<String>();
        Map<String, Map<String, Boolean>> coHostOverrides = new LinkedHashMap<String, Map<String, Boolean>>();
        Map<String, String> knownNames = new LinkedHashMap<String, String>();
    }
}
