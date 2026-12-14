package com.artgreygod.topmanhunt.core;

import com.artgreygod.topmanhunt.config.SettingEnums;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CompassTrackerData {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public enum ResolutionMode {
        SAME_DIMENSION,
        LAST_PORTAL,
        SPIN,
        NO_TARGET
    }

    public static final class BlockCoord {
        private final int x;
        private final int y;
        private final int z;

        public BlockCoord(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof BlockCoord)) {
                return false;
            }
            BlockCoord that = (BlockCoord) o;
            return x == that.x && y == that.y && z == that.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    public static final class TrackedPosition {
        private final String dimensionId;
        private final int x;
        private final int y;
        private final int z;
        private final boolean online;

        public TrackedPosition(String dimensionId, int x, int y, int z, boolean online) {
            this.dimensionId = dimensionId == null ? "" : dimensionId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.online = online;
        }

        public String getDimensionId() {
            return dimensionId;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }

        public boolean isOnline() {
            return online;
        }
    }

    public static final class TrackingResolution {
        private final UUID targetUuid;
        private final String targetName;
        private final boolean targetOnline;
        private final String targetDimensionId;
        private final ResolutionMode mode;
        private final int targetX;
        private final int targetY;
        private final int targetZ;
        private final double distanceBlocks;

        public TrackingResolution(UUID targetUuid, String targetName, boolean targetOnline,
                                  String targetDimensionId, ResolutionMode mode,
                                  int targetX, int targetY, int targetZ, double distanceBlocks) {
            this.targetUuid = targetUuid;
            this.targetName = targetName == null ? "" : targetName;
            this.targetOnline = targetOnline;
            this.targetDimensionId = targetDimensionId == null ? "" : targetDimensionId;
            this.mode = mode == null ? ResolutionMode.NO_TARGET : mode;
            this.targetX = targetX;
            this.targetY = targetY;
            this.targetZ = targetZ;
            this.distanceBlocks = distanceBlocks;
        }

        public static TrackingResolution noTarget() {
            return new TrackingResolution(null, "", false, "", ResolutionMode.NO_TARGET, 0, 0, 0, -1.0);
        }

        public UUID getTargetUuid() {
            return targetUuid;
        }

        public String getTargetName() {
            return targetName;
        }

        public boolean isTargetOnline() {
            return targetOnline;
        }

        public String getTargetDimensionId() {
            return targetDimensionId;
        }

        public ResolutionMode getMode() {
            return mode;
        }

        public int getTargetX() {
            return targetX;
        }

        public int getTargetY() {
            return targetY;
        }

        public int getTargetZ() {
            return targetZ;
        }

        public double getDistanceBlocks() {
            return distanceBlocks;
        }
    }

    private final Map<UUID, TrackedPosition> lastKnownPositions = new LinkedHashMap<UUID, TrackedPosition>();
    private final Map<UUID, Map<String, BlockCoord>> lastPortalsByDimension = new LinkedHashMap<UUID, Map<String, BlockCoord>>();
    private final Map<UUID, UUID> selectedHunterTargets = new LinkedHashMap<UUID, UUID>();

    public void updatePosition(UUID playerUuid, String dimensionId, int x, int y, int z, boolean online) {
        if (playerUuid == null || dimensionId == null || dimensionId.trim().isEmpty()) {
            return;
        }
        lastKnownPositions.put(playerUuid, new TrackedPosition(dimensionId, x, y, z, online));
    }

    public void markOffline(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }
        TrackedPosition current = lastKnownPositions.get(playerUuid);
        if (current != null && current.isOnline()) {
            lastKnownPositions.put(playerUuid, new TrackedPosition(
                    current.getDimensionId(),
                    current.getX(),
                    current.getY(),
                    current.getZ(),
                    false
            ));
        }
    }

    public TrackedPosition getLastKnownPosition(UUID playerUuid) {
        return playerUuid == null ? null : lastKnownPositions.get(playerUuid);
    }

    public void recordPortalTransition(UUID playerUuid, String fromDimId, BlockCoord fromPos,
                                       String toDimId, BlockCoord toPos) {
        if (playerUuid == null) {
            return;
        }
        Map<String, BlockCoord> dimMap = lastPortalsByDimension.get(playerUuid);
        if (dimMap == null) {
            dimMap = new LinkedHashMap<String, BlockCoord>();
            lastPortalsByDimension.put(playerUuid, dimMap);
        }
        if (fromDimId != null && !fromDimId.trim().isEmpty() && fromPos != null) {
            dimMap.put(fromDimId, fromPos);
        }
        if (toDimId != null && !toDimId.trim().isEmpty() && toPos != null) {
            dimMap.put(toDimId, toPos);
        }
    }

    public BlockCoord getPortalPosition(UUID playerUuid, String dimensionId) {
        if (playerUuid == null || dimensionId == null) {
            return null;
        }
        Map<String, BlockCoord> dimMap = lastPortalsByDimension.get(playerUuid);
        return dimMap == null ? null : dimMap.get(dimensionId);
    }

    public UUID resolveSelectedRunner(UUID hunterUuid, List<UUID> livingRunners) {
        if (hunterUuid == null || livingRunners == null || livingRunners.isEmpty()) {
            if (hunterUuid != null) {
                selectedHunterTargets.remove(hunterUuid);
            }
            return null;
        }
        UUID current = selectedHunterTargets.get(hunterUuid);
        if (current != null && livingRunners.contains(current)) {
            return current;
        }
        UUID first = livingRunners.get(0);
        selectedHunterTargets.put(hunterUuid, first);
        return first;
    }

    public UUID cycleNextRunner(UUID hunterUuid, List<UUID> livingRunners) {
        if (hunterUuid == null || livingRunners == null || livingRunners.isEmpty()) {
            if (hunterUuid != null) {
                selectedHunterTargets.remove(hunterUuid);
            }
            return null;
        }
        UUID current = selectedHunterTargets.get(hunterUuid);
        int idx = current == null ? -1 : livingRunners.indexOf(current);
        int nextIdx = idx < 0 ? 0 : (idx + 1) % livingRunners.size();
        UUID next = livingRunners.get(nextIdx);
        selectedHunterTargets.put(hunterUuid, next);
        return next;
    }

    public TrackingResolution resolveForHunter(UUID hunterUuid, String holderDimId,
                                               double holderX, double holderY, double holderZ,
                                               List<UUID> livingRunners, Map<UUID, String> names,
                                               SettingEnums.CrossDimensionMode crossDimMode) {
        UUID targetId = resolveSelectedRunner(hunterUuid, livingRunners);
        if (targetId == null) {
            return TrackingResolution.noTarget();
        }
        String targetName = resolveName(targetId, names);
        TrackedPosition pos = lastKnownPositions.get(targetId);
        if (pos == null) {
            return new TrackingResolution(targetId, targetName, false, "", ResolutionMode.NO_TARGET, 0, 0, 0, -1.0);
        }
        return resolvePoint(holderDimId, holderX, holderY, holderZ, targetId, targetName, pos, crossDimMode);
    }

    public TrackingResolution resolveNearestHunterForRunner(String holderDimId,
                                                            double holderX, double holderY, double holderZ,
                                                            List<UUID> onlineHunters, Map<UUID, String> names,
                                                            SettingEnums.CrossDimensionMode crossDimMode) {
        if (onlineHunters == null || onlineHunters.isEmpty() || holderDimId == null) {
            return TrackingResolution.noTarget();
        }

        UUID bestSameDimId = null;
        TrackedPosition bestSameDimPos = null;
        double bestSameDistSq = Double.MAX_VALUE;

        UUID bestPortalId = null;
        TrackedPosition bestPortalTargetPos = null;
        BlockCoord bestPortalCoord = null;
        double bestPortalDistSq = Double.MAX_VALUE;

        UUID firstAnyId = null;
        TrackedPosition firstAnyPos = null;

        for (UUID hunterId : onlineHunters) {
            TrackedPosition pos = lastKnownPositions.get(hunterId);
            if (pos == null) {
                continue;
            }
            if (firstAnyId == null) {
                firstAnyId = hunterId;
                firstAnyPos = pos;
            }
            if (holderDimId.equals(pos.getDimensionId())) {
                double dx = (pos.getX() + 0.5) - holderX;
                double dy = pos.getY() - holderY;
                double dz = (pos.getZ() + 0.5) - holderZ;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq < bestSameDistSq) {
                    bestSameDistSq = distSq;
                    bestSameDimId = hunterId;
                    bestSameDimPos = pos;
                }
            } else if (crossDimMode == SettingEnums.CrossDimensionMode.LAST_PORTAL) {
                BlockCoord portal = getPortalPosition(hunterId, holderDimId);
                if (portal != null) {
                    double dx = (portal.getX() + 0.5) - holderX;
                    double dy = portal.getY() - holderY;
                    double dz = (portal.getZ() + 0.5) - holderZ;
                    double distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq < bestPortalDistSq) {
                        bestPortalDistSq = distSq;
                        bestPortalId = hunterId;
                        bestPortalTargetPos = pos;
                        bestPortalCoord = portal;
                    }
                }
            }
        }

        if (bestSameDimId != null) {
            return new TrackingResolution(
                    bestSameDimId,
                    resolveName(bestSameDimId, names),
                    bestSameDimPos.isOnline(),
                    bestSameDimPos.getDimensionId(),
                    ResolutionMode.SAME_DIMENSION,
                    bestSameDimPos.getX(),
                    bestSameDimPos.getY(),
                    bestSameDimPos.getZ(),
                    Math.sqrt(bestSameDistSq)
            );
        }
        if (bestPortalId != null) {
            return new TrackingResolution(
                    bestPortalId,
                    resolveName(bestPortalId, names),
                    bestPortalTargetPos.isOnline(),
                    bestPortalTargetPos.getDimensionId(),
                    ResolutionMode.LAST_PORTAL,
                    bestPortalCoord.getX(),
                    bestPortalCoord.getY(),
                    bestPortalCoord.getZ(),
                    Math.sqrt(bestPortalDistSq)
            );
        }
        if (firstAnyId != null) {
            return new TrackingResolution(
                    firstAnyId,
                    resolveName(firstAnyId, names),
                    firstAnyPos.isOnline(),
                    firstAnyPos.getDimensionId(),
                    ResolutionMode.SPIN,
                    0, 0, 0, -1.0
            );
        }
        return TrackingResolution.noTarget();
    }

    private TrackingResolution resolvePoint(String holderDimId, double holderX, double holderY, double holderZ,
                                            UUID targetId, String targetName, TrackedPosition targetPos,
                                            SettingEnums.CrossDimensionMode crossDimMode) {
        if (holderDimId != null && holderDimId.equals(targetPos.getDimensionId())) {
            double dx = (targetPos.getX() + 0.5) - holderX;
            double dy = targetPos.getY() - holderY;
            double dz = (targetPos.getZ() + 0.5) - holderZ;
            return new TrackingResolution(
                    targetId,
                    targetName,
                    targetPos.isOnline(),
                    targetPos.getDimensionId(),
                    ResolutionMode.SAME_DIMENSION,
                    targetPos.getX(),
                    targetPos.getY(),
                    targetPos.getZ(),
                    Math.sqrt(dx * dx + dy * dy + dz * dz)
            );
        }
        if (crossDimMode == SettingEnums.CrossDimensionMode.LAST_PORTAL) {
            BlockCoord portal = getPortalPosition(targetId, holderDimId);
            if (portal != null) {
                double dx = (portal.getX() + 0.5) - holderX;
                double dy = portal.getY() - holderY;
                double dz = (portal.getZ() + 0.5) - holderZ;
                return new TrackingResolution(
                        targetId,
                        targetName,
                        targetPos.isOnline(),
                        targetPos.getDimensionId(),
                        ResolutionMode.LAST_PORTAL,
                        portal.getX(),
                        portal.getY(),
                        portal.getZ(),
                        Math.sqrt(dx * dx + dy * dy + dz * dz)
                );
            }
        }
        return new TrackingResolution(
                targetId,
                targetName,
                targetPos.isOnline(),
                targetPos.getDimensionId(),
                ResolutionMode.SPIN,
                0, 0, 0, -1.0
        );
    }

    private static String resolveName(UUID uuid, Map<UUID, String> names) {
        if (names != null && uuid != null) {
            String name = names.get(uuid);
            if (name != null) {
                return name;
            }
        }
        return uuid == null ? "" : uuid.toString();
    }

    public void clearForReset() {
        lastKnownPositions.clear();
        lastPortalsByDimension.clear();
        selectedHunterTargets.clear();
    }

    public String toJson() {
        Data data = new Data();
        for (Map.Entry<UUID, TrackedPosition> entry : lastKnownPositions.entrySet()) {
            TrackedPosition p = entry.getValue();
            PositionData pd = new PositionData();
            pd.dimensionId = p.getDimensionId();
            pd.x = p.getX();
            pd.y = p.getY();
            pd.z = p.getZ();
            pd.online = p.isOnline();
            data.lastKnownPositions.put(entry.getKey().toString(), pd);
        }
        for (Map.Entry<UUID, Map<String, BlockCoord>> entry : lastPortalsByDimension.entrySet()) {
            Map<String, CoordData> dims = new LinkedHashMap<String, CoordData>();
            for (Map.Entry<String, BlockCoord> dimEntry : entry.getValue().entrySet()) {
                CoordData cd = new CoordData();
                cd.x = dimEntry.getValue().getX();
                cd.y = dimEntry.getValue().getY();
                cd.z = dimEntry.getValue().getZ();
                dims.put(dimEntry.getKey(), cd);
            }
            data.lastPortalsByDimension.put(entry.getKey().toString(), dims);
        }
        for (Map.Entry<UUID, UUID> entry : selectedHunterTargets.entrySet()) {
            if (entry.getValue() != null) {
                data.selectedHunterTargets.put(entry.getKey().toString(), entry.getValue().toString());
            }
        }
        return GSON.toJson(data);
    }

    public static CompassTrackerData fromJson(String json) {
        CompassTrackerData tracker = new CompassTrackerData();
        if (json == null || json.trim().isEmpty()) {
            return tracker;
        }
        try {
            Data data = GSON.fromJson(json, Data.class);
            if (data == null) {
                return tracker;
            }
            if (data.lastKnownPositions != null) {
                for (Map.Entry<String, PositionData> entry : data.lastKnownPositions.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    PositionData pd = entry.getValue();
                    if (id != null && pd != null && pd.dimensionId != null) {
                        tracker.lastKnownPositions.put(id, new TrackedPosition(
                                pd.dimensionId, pd.x, pd.y, pd.z, false
                        ));
                    }
                }
            }
            if (data.lastPortalsByDimension != null) {
                for (Map.Entry<String, Map<String, CoordData>> entry : data.lastPortalsByDimension.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null && entry.getValue() != null) {
                        Map<String, BlockCoord> dims = new LinkedHashMap<String, BlockCoord>();
                        for (Map.Entry<String, CoordData> dimEntry : entry.getValue().entrySet()) {
                            CoordData cd = dimEntry.getValue();
                            if (dimEntry.getKey() != null && cd != null) {
                                dims.put(dimEntry.getKey(), new BlockCoord(cd.x, cd.y, cd.z));
                            }
                        }
                        tracker.lastPortalsByDimension.put(id, dims);
                    }
                }
            }
            if (data.selectedHunterTargets != null) {
                for (Map.Entry<String, String> entry : data.selectedHunterTargets.entrySet()) {
                    UUID hunterId = parseUuid(entry.getKey());
                    UUID targetId = parseUuid(entry.getValue());
                    if (hunterId != null && targetId != null) {
                        tracker.selectedHunterTargets.put(hunterId, targetId);
                    }
                }
            }
        } catch (JsonSyntaxException ignored) {
            return new CompassTrackerData();
        }
        return tracker;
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

    private static final class PositionData {
        String dimensionId = "";
        int x;
        int y;
        int z;
        boolean online;
    }

    private static final class CoordData {
        int x;
        int y;
        int z;
    }

    private static final class Data {
        Map<String, PositionData> lastKnownPositions = new LinkedHashMap<String, PositionData>();
        Map<String, Map<String, CoordData>> lastPortalsByDimension = new LinkedHashMap<String, Map<String, CoordData>>();
        Map<String, String> selectedHunterTargets = new LinkedHashMap<String, String>();
    }
}
