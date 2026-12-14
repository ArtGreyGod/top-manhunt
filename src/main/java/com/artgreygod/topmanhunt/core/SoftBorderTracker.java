package com.artgreygod.topmanhunt.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks per-player soft-border grace countdowns and periodic damage intervals.
 */
public class SoftBorderTracker {
    public enum Phase {
        INSIDE,
        GRACE,
        DAMAGING
    }

    public static final class PlayerBorderState {
        private final boolean outside;
        private Phase phase;
        private double distanceOutside;
        private int graceRemainingTicks;
        private int damageCooldownTicks;

        public PlayerBorderState(
                boolean outside,
                Phase phase,
                double distanceOutside,
                int graceRemainingTicks,
                int damageCooldownTicks
        ) {
            this.outside = outside;
            this.phase = phase;
            this.distanceOutside = distanceOutside;
            this.graceRemainingTicks = graceRemainingTicks;
            this.damageCooldownTicks = damageCooldownTicks;
        }

        public boolean isOutside() {
            return outside;
        }

        public Phase getPhase() {
            return phase;
        }

        public double getDistanceOutside() {
            return distanceOutside;
        }

        public int getGraceRemainingTicks() {
            return graceRemainingTicks;
        }

        public int getDamageCooldownTicks() {
            return damageCooldownTicks;
        }
    }

    public static final class TickOutcome {
        private final Phase phase;
        private final boolean newlyOutside;
        private final boolean returnedInside;
        private final boolean shouldDamage;
        private final int graceRemainingTicks;
        private final double distanceOutside;

        public TickOutcome(
                Phase phase,
                boolean newlyOutside,
                boolean returnedInside,
                boolean shouldDamage,
                int graceRemainingTicks,
                double distanceOutside
        ) {
            this.phase = phase;
            this.newlyOutside = newlyOutside;
            this.returnedInside = returnedInside;
            this.shouldDamage = shouldDamage;
            this.graceRemainingTicks = graceRemainingTicks;
            this.distanceOutside = distanceOutside;
        }

        public Phase getPhase() {
            return phase;
        }

        public boolean isNewlyOutside() {
            return newlyOutside;
        }

        public boolean isReturnedInside() {
            return returnedInside;
        }

        public boolean isShouldDamage() {
            return shouldDamage;
        }

        public int getGraceRemainingTicks() {
            return graceRemainingTicks;
        }

        public double getDistanceOutside() {
            return distanceOutside;
        }
    }

    private final Map<UUID, PlayerBorderState> states = new HashMap<UUID, PlayerBorderState>();

    public TickOutcome tickPlayer(
            UUID playerId,
            boolean isOutside,
            double distanceOutside,
            int graceSeconds,
            int damageIntervalSeconds
    ) {
        if (playerId == null) {
            return new TickOutcome(Phase.INSIDE, false, false, false, 0, 0.0);
        }
        if (!isOutside) {
            PlayerBorderState prev = states.remove(playerId);
            boolean returned = prev != null && prev.outside;
            return new TickOutcome(Phase.INSIDE, false, returned, false, 0, 0.0);
        }

        int intervalTicks = Math.max(1, damageIntervalSeconds) * 20;
        PlayerBorderState state = states.get(playerId);
        if (state == null) {
            int graceTicks = Math.max(0, graceSeconds) * 20;
            if (graceTicks == 0) {
                states.put(playerId, new PlayerBorderState(true, Phase.DAMAGING, distanceOutside, 0, intervalTicks));
                return new TickOutcome(Phase.DAMAGING, true, false, true, 0, distanceOutside);
            }
            states.put(playerId, new PlayerBorderState(true, Phase.GRACE, distanceOutside, graceTicks, 0));
            return new TickOutcome(Phase.GRACE, true, false, false, graceTicks, distanceOutside);
        }

        state.distanceOutside = distanceOutside;
        if (state.graceRemainingTicks > 0) {
            state.graceRemainingTicks--;
            if (state.graceRemainingTicks == 0) {
                state.phase = Phase.DAMAGING;
                state.damageCooldownTicks = intervalTicks;
                return new TickOutcome(Phase.DAMAGING, false, false, true, 0, distanceOutside);
            }
            return new TickOutcome(Phase.GRACE, false, false, false, state.graceRemainingTicks, distanceOutside);
        }

        state.phase = Phase.DAMAGING;
        state.damageCooldownTicks--;
        if (state.damageCooldownTicks <= 0) {
            state.damageCooldownTicks = intervalTicks;
            return new TickOutcome(Phase.DAMAGING, false, false, true, 0, distanceOutside);
        }
        return new TickOutcome(Phase.DAMAGING, false, false, false, 0, distanceOutside);
    }

    public PlayerBorderState getState(UUID playerId) {
        return playerId == null ? null : states.get(playerId);
    }

    public void removePlayer(UUID playerId) {
        if (playerId != null) {
            states.remove(playerId);
        }
    }

    public void clear() {
        states.clear();
    }
}
