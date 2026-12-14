package com.artgreygod.topmanhunt.core;

/**
 * Pure-Java directional bearing and label helpers for the HUD tracker.
 */
public final class HudMath {
    private HudMath() {
    }

    /**
     * Computes Minecraft yaw angle (degrees, 0 = +Z South, +90 = -X West, +/-180 = -Z North, -90 = +X East)
     * from (fromX, fromZ) toward (toX, toZ).
     */
    public static float computeTargetYawDegrees(double fromX, double fromZ, double toX, double toZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /**
     * Normalizes (targetYawDegrees - playerYawDegrees) into (-180, 180].
     * 0 = straight ahead, +90 = to player's right, -90 = to player's left, +-180 = behind.
     */
    public static float computeRelativeArrowAngle(float targetYawDegrees, float playerYawDegrees) {
        float diff = (targetYawDegrees - playerYawDegrees) % 360.0f;
        if (diff > 180.0f) {
            diff -= 360.0f;
        }
        if (diff <= -180.0f) {
            diff += 360.0f;
        }
        if (diff > 180.0f) {
            diff -= 360.0f;
        }
        return diff;
    }

    public static String formatDimensionLabel(String dimensionId) {
        if (dimensionId == null || dimensionId.trim().isEmpty()) {
            return "";
        }
        String trimmed = dimensionId.trim();
        if ("minecraft:overworld".equals(trimmed)) {
            return "Overworld";
        }
        if ("minecraft:the_nether".equals(trimmed)) {
            return "Nether";
        }
        if ("minecraft:the_end".equals(trimmed)) {
            return "The End";
        }
        int colon = trimmed.indexOf(':');
        return colon >= 0 && colon < trimmed.length() - 1 ? trimmed.substring(colon + 1) : trimmed;
    }
}
