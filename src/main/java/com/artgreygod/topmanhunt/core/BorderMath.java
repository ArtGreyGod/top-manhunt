package com.artgreygod.topmanhunt.core;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;

import java.util.Random;

/**
 * Pure-Java world center, dimension border, and stronghold geometry helpers.
 */
public final class BorderMath {
    public static final double VANILLA_MAX_BORDER_SIZE = 60000000.0;
    public static final double BORDER_OFF_STRONGHOLD_WARN_DISTANCE = 3000.0;
    public static final double NETHER_SCALE = 8.0;

    private BorderMath() {
    }

    public static final class DimensionBorder {
        private final double centerX;
        private final double centerZ;
        private final double size;
        private final boolean enabled;

        public DimensionBorder(double centerX, double centerZ, double size, boolean enabled) {
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.size = size;
            this.enabled = enabled;
        }

        public static DimensionBorder disabled() {
            return new DimensionBorder(0.0, 0.0, VANILLA_MAX_BORDER_SIZE, false);
        }

        public double getCenterX() {
            return centerX;
        }

        public double getCenterZ() {
            return centerZ;
        }

        public double getSize() {
            return size;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public double getHalfSize() {
            return size / 2.0;
        }

        public double getMinX() {
            return centerX - getHalfSize();
        }

        public double getMaxX() {
            return centerX + getHalfSize();
        }

        public double getMinZ() {
            return centerZ - getHalfSize();
        }

        public double getMaxZ() {
            return centerZ + getHalfSize();
        }

        public boolean contains(double x, double z) {
            if (!enabled) {
                return true;
            }
            double half = getHalfSize();
            return Math.abs(x - centerX) <= half && Math.abs(z - centerZ) <= half;
        }

        public boolean containsWithMargin(double x, double z, double margin) {
            if (!enabled) {
                return true;
            }
            double effectiveHalf = Math.max(0.0, getHalfSize() - Math.max(0.0, margin));
            return Math.abs(x - centerX) <= effectiveHalf && Math.abs(z - centerZ) <= effectiveHalf;
        }

        public double distanceOutside(double x, double z) {
            if (!enabled) {
                return 0.0;
            }
            double half = getHalfSize();
            double dx = Math.max(0.0, Math.abs(x - centerX) - half);
            double dz = Math.max(0.0, Math.abs(z - centerZ) - half);
            return Math.max(dx, dz);
        }
    }

    public enum StrongholdStatus {
        OK,
        WARNING_NO_STRONGHOLD_IN_WORLD,
        WARNING_OUTSIDE_BORDER,
        WARNING_TOO_FAR_OFF_BORDER,
        RANDOM_DEFERRED
    }

    public static final class StrongholdCheckResult {
        private final StrongholdStatus status;
        private final boolean blocking;
        private final int checkedCenterX;
        private final int checkedCenterZ;
        private final boolean strongholdFound;
        private final int strongholdX;
        private final int strongholdZ;
        private final double distanceFromCenter;
        private final boolean insideBorderWithMargin;

        public StrongholdCheckResult(
                StrongholdStatus status,
                boolean blocking,
                int checkedCenterX,
                int checkedCenterZ,
                boolean strongholdFound,
                int strongholdX,
                int strongholdZ,
                double distanceFromCenter,
                boolean insideBorderWithMargin
        ) {
            this.status = status;
            this.blocking = blocking;
            this.checkedCenterX = checkedCenterX;
            this.checkedCenterZ = checkedCenterZ;
            this.strongholdFound = strongholdFound;
            this.strongholdX = strongholdX;
            this.strongholdZ = strongholdZ;
            this.distanceFromCenter = distanceFromCenter;
            this.insideBorderWithMargin = insideBorderWithMargin;
        }

        public static StrongholdCheckResult randomDeferred(int minDist, int maxDist) {
            return new StrongholdCheckResult(
                    StrongholdStatus.RANDOM_DEFERRED,
                    false,
                    minDist,
                    maxDist,
                    true,
                    0,
                    0,
                    0.0,
                    true
            );
        }

        public StrongholdStatus getStatus() {
            return status;
        }

        public boolean isBlocking() {
            return blocking;
        }

        public boolean isWarning() {
            return status != StrongholdStatus.OK && status != StrongholdStatus.RANDOM_DEFERRED;
        }

        public int getCheckedCenterX() {
            return checkedCenterX;
        }

        public int getCheckedCenterZ() {
            return checkedCenterZ;
        }

        public boolean isStrongholdFound() {
            return strongholdFound;
        }

        public int getStrongholdX() {
            return strongholdX;
        }

        public int getStrongholdZ() {
            return strongholdZ;
        }

        public double getDistanceFromCenter() {
            return distanceFromCenter;
        }

        public boolean isInsideBorderWithMargin() {
            return insideBorderWithMargin;
        }
    }

    public static DimensionBorder forDimension(
            String dimensionId,
            double overworldCenterX,
            double overworldCenterZ,
            ManhuntSettings settings
    ) {
        if (settings == null || settings.borderType == SettingEnums.BorderType.OFF || dimensionId == null) {
            return DimensionBorder.disabled();
        }
        if ("minecraft:the_end".equals(dimensionId)) {
            return DimensionBorder.disabled();
        }
        if ("minecraft:overworld".equals(dimensionId)) {
            return new DimensionBorder(overworldCenterX, overworldCenterZ, Math.max(16.0, settings.borderSize), true);
        }
        if ("minecraft:the_nether".equals(dimensionId)) {
            double netherCenterX = overworldCenterX / NETHER_SCALE;
            double netherCenterZ = overworldCenterZ / NETHER_SCALE;
            double netherSize;
            SettingEnums.NetherBorderMode mode = settings.borderNetherMode;
            if (mode == SettingEnums.NetherBorderMode.SAME_AS_OVERWORLD) {
                netherSize = Math.max(16.0, settings.borderSize);
            } else if (mode == SettingEnums.NetherBorderMode.CUSTOM) {
                netherSize = Math.max(16.0, settings.borderNetherCustomSize);
            } else {
                netherSize = Math.max(16.0, settings.borderSize / NETHER_SCALE);
            }
            return new DimensionBorder(netherCenterX, netherCenterZ, netherSize, true);
        }
        return DimensionBorder.disabled();
    }

    public static StrongholdCheckResult evaluateStronghold(
            int centerX,
            int centerZ,
            Integer strongholdX,
            Integer strongholdZ,
            ManhuntSettings settings
    ) {
        if (strongholdX == null || strongholdZ == null) {
            return new StrongholdCheckResult(
                    StrongholdStatus.WARNING_NO_STRONGHOLD_IN_WORLD,
                    true,
                    centerX,
                    centerZ,
                    false,
                    0,
                    0,
                    Double.POSITIVE_INFINITY,
                    false
            );
        }

        int sx = strongholdX.intValue();
        int sz = strongholdZ.intValue();
        double dist = Math.hypot((double) sx - centerX, (double) sz - centerZ);

        if (settings == null || settings.borderType == SettingEnums.BorderType.OFF) {
            if (dist > BORDER_OFF_STRONGHOLD_WARN_DISTANCE) {
                return new StrongholdCheckResult(
                        StrongholdStatus.WARNING_TOO_FAR_OFF_BORDER,
                        false,
                        centerX,
                        centerZ,
                        true,
                        sx,
                        sz,
                        dist,
                        true
                );
            }
            return new StrongholdCheckResult(
                    StrongholdStatus.OK,
                    false,
                    centerX,
                    centerZ,
                    true,
                    sx,
                    sz,
                    dist,
                    true
            );
        }

        DimensionBorder ow = forDimension("minecraft:overworld", centerX, centerZ, settings);
        boolean inside = ow.containsWithMargin(sx + 0.5, sz + 0.5, settings.borderStrongholdMargin);
        if (inside) {
            return new StrongholdCheckResult(
                    StrongholdStatus.OK,
                    false,
                    centerX,
                    centerZ,
                    true,
                    sx,
                    sz,
                    dist,
                    true
            );
        }
        return new StrongholdCheckResult(
                StrongholdStatus.WARNING_OUTSIDE_BORDER,
                true,
                centerX,
                centerZ,
                true,
                sx,
                sz,
                dist,
                false
        );
    }

    public static int[] sampleRandomPoint(Random random, int minDistance, int maxDistance) {
        Random rng = random == null ? new Random() : random;
        int minDist = Math.max(0, Math.min(minDistance, ManhuntSettings.MAX_COORD));
        int maxDist = Math.max(minDist, Math.min(maxDistance, ManhuntSettings.MAX_COORD));
        if (maxDist == 0) {
            return new int[]{0, 0};
        }
        double angle = rng.nextDouble() * Math.PI * 2.0;
        double minSq = (double) minDist * (double) minDist;
        double maxSq = (double) maxDist * (double) maxDist;
        double r = Math.sqrt(minSq + rng.nextDouble() * (maxSq - minSq));
        int x = clampCoord((int) Math.round(Math.cos(angle) * r));
        int z = clampCoord((int) Math.round(Math.sin(angle) * r));
        return new int[]{x, z};
    }

    private static int clampCoord(int coord) {
        if (coord < -ManhuntSettings.MAX_COORD) {
            return -ManhuntSettings.MAX_COORD;
        }
        if (coord > ManhuntSettings.MAX_COORD) {
            return ManhuntSettings.MAX_COORD;
        }
        return coord;
    }
}
