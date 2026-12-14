package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.BorderMath;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.SoftBorderTracker;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.Material;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.network.packet.s2c.play.WorldBorderS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.gen.feature.StructureFeature;

import java.util.Random;
import java.util.UUID;

/**
 * Server-side world center resolution, safe surface spot finder,
 * per-dimension HARD border management, SOFT border enforcement, and stronghold checks.
 */
public class WorldBorderManager {
    public static final int SAFE_SPOT_MAX_RADIUS = 256;
    public static final int RANDOM_CENTER_MAX_TRIES = 50;

    private static final class SoftBorderDamageSource extends DamageSource {
        SoftBorderDamageSource() {
            super("top_manhunt_soft_border");
            this.setBypassesArmor();
        }
    }

    public static final DamageSource SOFT_BORDER_DAMAGE = new SoftBorderDamageSource();

    public static final class CenterResolution {
        private final boolean ok;
        private final Text errorMessage;
        private final int centerX;
        private final int centerZ;
        private final BlockPos safeSpawn;
        private final BorderMath.StrongholdCheckResult strongholdCheck;

        private CenterResolution(
                boolean ok,
                Text errorMessage,
                int centerX,
                int centerZ,
                BlockPos safeSpawn,
                BorderMath.StrongholdCheckResult strongholdCheck
        ) {
            this.ok = ok;
            this.errorMessage = errorMessage;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.safeSpawn = safeSpawn;
            this.strongholdCheck = strongholdCheck;
        }

        public static CenterResolution ok(
                int centerX,
                int centerZ,
                BlockPos safeSpawn,
                BorderMath.StrongholdCheckResult strongholdCheck
        ) {
            return new CenterResolution(true, null, centerX, centerZ, safeSpawn, strongholdCheck);
        }

        public static CenterResolution fail(Text errorMessage) {
            return new CenterResolution(false, errorMessage, 0, 0, null, null);
        }

        public boolean isOk() {
            return ok;
        }

        public Text getErrorMessage() {
            return errorMessage;
        }

        public int getCenterX() {
            return centerX;
        }

        public int getCenterZ() {
            return centerZ;
        }

        public BlockPos getSafeSpawn() {
            return safeSpawn;
        }

        public BorderMath.StrongholdCheckResult getStrongholdCheck() {
            return strongholdCheck;
        }
    }

    private final SoftBorderTracker softBorderTracker = new SoftBorderTracker();
    private BorderMath.StrongholdCheckResult lastStrongholdCheck;

    public SoftBorderTracker getSoftBorderTracker() {
        return softBorderTracker;
    }

    public BorderMath.StrongholdCheckResult getLastStrongholdCheck() {
        return lastStrongholdCheck;
    }

    public BorderMath.StrongholdCheckResult checkStrongholdAt(
            ServerWorld overworld,
            int centerX,
            int centerZ,
            ManhuntSettings settings
    ) {
        BlockPos stronghold = overworld.locateStructure(
                StructureFeature.STRONGHOLD,
                new BlockPos(centerX, 32, centerZ),
                100,
                false
        );
        BorderMath.StrongholdCheckResult result = BorderMath.evaluateStronghold(
                centerX,
                centerZ,
                stronghold == null ? null : Integer.valueOf(stronghold.getX()),
                stronghold == null ? null : Integer.valueOf(stronghold.getZ()),
                settings
        );
        this.lastStrongholdCheck = result;
        return result;
    }

    public BorderMath.StrongholdCheckResult checkCurrentSetup(MinecraftServer server, ManhuntManager manager) {
        ServerWorld overworld = server.getOverworld();
        ManhuntSettings settings = manager.getSettings();
        if (manager.getStateMachine().getState().isActiveMatch() && manager.getRuntimeData().hasActiveCenter()) {
            return checkStrongholdAt(
                    overworld,
                    manager.getRuntimeData().getActiveCenterX(),
                    manager.getRuntimeData().getActiveCenterZ(),
                    settings
            );
        }
        if (settings.centerMode == SettingEnums.CenterMode.WORLD_SPAWN) {
            BlockPos spawn = overworld.getSpawnPos();
            return checkStrongholdAt(overworld, spawn.getX(), spawn.getZ(), settings);
        }
        if (settings.centerMode == SettingEnums.CenterMode.FIXED) {
            return checkStrongholdAt(overworld, settings.centerX, settings.centerZ, settings);
        }

        Random probeRng = new Random();
        BorderMath.StrongholdCheckResult lastBlocking = null;
        for (int i = 0; i < RANDOM_CENTER_MAX_TRIES; i++) {
            int[] pt = BorderMath.sampleRandomPoint(probeRng, settings.centerRandomMinDistance, settings.centerRandomMaxDistance);
            BorderMath.StrongholdCheckResult eval = checkStrongholdAt(overworld, pt[0], pt[1], settings);
            if (!eval.isBlocking() || settings.borderAllowStartWithoutStronghold) {
                BorderMath.StrongholdCheckResult deferred = BorderMath.StrongholdCheckResult.randomDeferred(
                        settings.centerRandomMinDistance,
                        settings.centerRandomMaxDistance
                );
                this.lastStrongholdCheck = deferred;
                return deferred;
            }
            lastBlocking = eval;
        }
        if (lastBlocking != null) {
            this.lastStrongholdCheck = lastBlocking;
            return lastBlocking;
        }
        BorderMath.StrongholdCheckResult fallback = BorderMath.evaluateStronghold(0, 0, null, null, settings);
        this.lastStrongholdCheck = fallback;
        return fallback;
    }

    public CenterResolution resolveCenterAndSpawnForStart(
            MinecraftServer server,
            ManhuntSettings settings,
            Random random
    ) {
        ServerWorld overworld = server.getOverworld();
        if (settings.centerMode == SettingEnums.CenterMode.WORLD_SPAWN) {
            BlockPos spawn = overworld.getSpawnPos();
            int cx = spawn.getX();
            int cz = spawn.getZ();
            BorderMath.StrongholdCheckResult check = checkStrongholdAt(overworld, cx, cz, settings);
            if (check.isBlocking() && !settings.borderAllowStartWithoutStronghold) {
                return CenterResolution.fail(formatStrongholdBlockError(check));
            }
            BlockPos safe = findSafeSurfaceSpotOrFallback(overworld, cx, cz, SAFE_SPOT_MAX_RADIUS);
            return CenterResolution.ok(cx, cz, safe, check);
        }

        if (settings.centerMode == SettingEnums.CenterMode.FIXED) {
            int cx = settings.centerX;
            int cz = settings.centerZ;
            BorderMath.StrongholdCheckResult check = checkStrongholdAt(overworld, cx, cz, settings);
            if (check.isBlocking() && !settings.borderAllowStartWithoutStronghold) {
                return CenterResolution.fail(formatStrongholdBlockError(check));
            }
            BlockPos safe = findSafeSurfaceSpotOrFallback(overworld, cx, cz, SAFE_SPOT_MAX_RADIUS);
            return CenterResolution.ok(cx, cz, safe, check);
        }

        BiomeSource biomeSource = overworld.getChunkManager().getChunkGenerator().getBiomeSource();
        for (int attempt = 0; attempt < RANDOM_CENTER_MAX_TRIES; attempt++) {
            int[] pt = BorderMath.sampleRandomPoint(random, settings.centerRandomMinDistance, settings.centerRandomMaxDistance);
            int cx = pt[0];
            int cz = pt[1];
            BorderMath.StrongholdCheckResult check = checkStrongholdAt(overworld, cx, cz, settings);
            if (check.isBlocking() && !settings.borderAllowStartWithoutStronghold) {
                continue;
            }
            if (isLikelyAllOcean(biomeSource, cx, cz)) {
                continue;
            }
            BlockPos safe = findSafeSurfaceSpot(overworld, cx, cz, SAFE_SPOT_MAX_RADIUS);
            if (safe == null) {
                continue;
            }
            this.lastStrongholdCheck = check;
            return CenterResolution.ok(cx, cz, safe, check);
        }

        return CenterResolution.fail(
                new TranslatableText("top-manhunt.error.random_center_failed", Integer.valueOf(RANDOM_CENTER_MAX_TRIES))
        );
    }

    private static Text formatStrongholdBlockError(BorderMath.StrongholdCheckResult check) {
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_NO_STRONGHOLD_IN_WORLD) {
            return new TranslatableText("top-manhunt.error.stronghold_blocked_none");
        }
        return new TranslatableText(
                "top-manhunt.error.stronghold_blocked_outside",
                Integer.valueOf((int) Math.round(check.getDistanceFromCenter())),
                Integer.valueOf(check.getCheckedCenterX()),
                Integer.valueOf(check.getCheckedCenterZ())
        );
    }

    private static boolean isLikelyAllOcean(BiomeSource biomeSource, int cx, int cz) {
        int[][] offsets = {
                {0, 0},
                {96, 0},
                {-96, 0},
                {0, 96},
                {0, -96}
        };
        for (int[] off : offsets) {
            int bx = (cx + off[0]) >> 2;
            int bz = (cz + off[1]) >> 2;
            if (biomeSource.getBiomeForNoiseGen(bx, 16, bz).getCategory() != Biome.Category.OCEAN) {
                return false;
            }
        }
        return true;
    }

    public BlockPos findSafeSurfaceSpotOrFallback(ServerWorld world, int centerX, int centerZ, int maxRadius) {
        BlockPos found = findSafeSurfaceSpot(world, centerX, centerZ, maxRadius);
        if (found != null) {
            return found;
        }
        world.getChunk(centerX >> 4, centerZ >> 4);
        int y = Math.max(64, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ));
        return new BlockPos(centerX, Math.min(250, y), centerZ);
    }

    public BlockPos findSafeSurfaceSpot(ServerWorld world, int centerX, int centerZ, int maxRadius) {
        BiomeSource biomeSource = world.getChunkManager().getChunkGenerator().getBiomeSource();
        if (isNonOceanSurfaceCandidate(biomeSource, centerX, centerZ) && isSafeSurfaceAt(world, centerX, centerZ)) {
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ);
            return new BlockPos(centerX, y, centerZ);
        }

        BlockPos found = searchRingBand(world, biomeSource, centerX, centerZ, 2, Math.min(32, maxRadius), 2);
        if (found != null) {
            return found;
        }
        if (maxRadius > 32) {
            found = searchRingBand(world, biomeSource, centerX, centerZ, 36, Math.min(128, maxRadius), 4);
            if (found != null) {
                return found;
            }
        }
        if (maxRadius > 128) {
            found = searchRingBand(world, biomeSource, centerX, centerZ, 136, maxRadius, 8);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private BlockPos searchRingBand(
            ServerWorld world,
            BiomeSource biomeSource,
            int centerX,
            int centerZ,
            int startRadius,
            int endRadius,
            int step
    ) {
        for (int r = startRadius; r <= endRadius; r += step) {
            for (int dx = -r; dx <= r; dx += step) {
                BlockPos hit = checkCandidate(world, biomeSource, centerX + dx, centerZ - r);
                if (hit != null) {
                    return hit;
                }
                hit = checkCandidate(world, biomeSource, centerX + dx, centerZ + r);
                if (hit != null) {
                    return hit;
                }
            }
            for (int dz = -r + step; dz <= r - step; dz += step) {
                BlockPos hit = checkCandidate(world, biomeSource, centerX - r, centerZ + dz);
                if (hit != null) {
                    return hit;
                }
                hit = checkCandidate(world, biomeSource, centerX + r, centerZ + dz);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private BlockPos checkCandidate(ServerWorld world, BiomeSource biomeSource, int x, int z) {
        if (!isNonOceanSurfaceCandidate(biomeSource, x, z)) {
            return null;
        }
        if (!isSafeSurfaceAt(world, x, z)) {
            return null;
        }
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y, z);
    }

    private static boolean isNonOceanSurfaceCandidate(BiomeSource biomeSource, int x, int z) {
        return biomeSource.getBiomeForNoiseGen(x >> 2, 16, z >> 2).getCategory() != Biome.Category.OCEAN;
    }

    private boolean isSafeSurfaceAt(ServerWorld world, int x, int z) {
        world.getChunk(x >> 4, z >> 4);
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= 1 || y >= 254) {
            return false;
        }
        BlockPos feetPos = new BlockPos(x, y, z);
        if (world.getBiome(feetPos).getCategory() == Biome.Category.OCEAN) {
            return false;
        }
        BlockPos groundPos = new BlockPos(x, y - 1, z);
        BlockPos headPos = new BlockPos(x, y + 1, z);
        BlockState ground = world.getBlockState(groundPos);
        BlockState feet = world.getBlockState(feetPos);
        BlockState head = world.getBlockState(headPos);

        if (ground.isAir() || !ground.getMaterial().isSolid() || !ground.getFluidState().isEmpty() || isHazardousBlock(ground)) {
            return false;
        }
        return isBreathableEmptySpace(world, feetPos, feet) && isBreathableEmptySpace(world, headPos, head);
    }

    private static boolean isBreathableEmptySpace(ServerWorld world, BlockPos pos, BlockState state) {
        if (isHazardousBlock(state) || !state.getFluidState().isEmpty()) {
            return false;
        }
        if (!state.getCollisionShape(world, pos).isEmpty()) {
            return false;
        }
        return state.isAir() || state.getMaterial().isReplaceable();
    }

    private static boolean isHazardousBlock(BlockState state) {
        Block block = state.getBlock();
        Material material = state.getMaterial();
        return block == Blocks.LAVA
                || block == Blocks.WATER
                || block == Blocks.FIRE
                || block == Blocks.SOUL_FIRE
                || block == Blocks.MAGMA_BLOCK
                || block == Blocks.CACTUS
                || block == Blocks.CAMPFIRE
                || block == Blocks.SOUL_CAMPFIRE
                || block == Blocks.SWEET_BERRY_BUSH
                || block == Blocks.WITHER_ROSE
                || block == Blocks.COBWEB
                || material == Material.LAVA
                || material == Material.WATER
                || material == Material.FIRE
                || material == Material.CACTUS;
    }

    /**
     * In MC 1.16.1, shrunk dimensions wrap WorldBorder in World$1 which divides getCenterX/Z by 8.0,
     * while WorldBorderS2CPacket constructor reads getCenterX/Z and the client's World$1 divides by 8.0 again.
     * Multiplying back by 8.0 for shrunk dimensions ensures the client receives exact coordinates.
     */
    public static WorldBorder buildPacketBorder(ServerWorld world) {
        WorldBorder actual = world.getWorldBorder();
        if (!world.getDimension().isShrunk()) {
            return actual;
        }
        WorldBorder copy = new WorldBorder();
        copy.setCenter(actual.getCenterX() * BorderMath.NETHER_SCALE, actual.getCenterZ() * BorderMath.NETHER_SCALE);
        copy.setSize(actual.getSize());
        copy.setWarningBlocks(actual.getWarningBlocks());
        copy.setWarningTime(actual.getWarningTime());
        copy.setMaxWorldBorderRadius(actual.getMaxWorldBorderRadius());
        return copy;
    }

    public static void syncBorderToPlayer(ServerPlayerEntity player, ServerWorld world) {
        if (player == null || world == null || player.networkHandler == null) {
            return;
        }
        player.networkHandler.sendPacket(new WorldBorderS2CPacket(buildPacketBorder(world), WorldBorderS2CPacket.Type.INITIALIZE));
    }

    public static void syncAllOnlinePlayerBorders(MinecraftServer server) {
        if (server == null || server.getPlayerManager() == null) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            syncBorderToPlayer(player, player.getServerWorld());
        }
    }

    public void applyBordersForMatch(MinecraftServer server, int centerX, int centerZ, ManhuntSettings settings) {
        if (server == null || settings == null) {
            return;
        }
        if (settings.borderType != SettingEnums.BorderType.HARD) {
            restoreVanillaBorders(server);
            return;
        }

        ServerWorld overworld = server.getOverworld();
        if (overworld != null) {
            BorderMath.DimensionBorder ow = BorderMath.forDimension("minecraft:overworld", centerX, centerZ, settings);
            WorldBorder owBorder = overworld.getWorldBorder();
            owBorder.setCenter(ow.getCenterX(), ow.getCenterZ());
            owBorder.setSize(ow.getSize());
        }

        ServerWorld nether = server.getWorld(World.NETHER);
        if (nether != null) {
            BorderMath.DimensionBorder nb = BorderMath.forDimension("minecraft:the_nether", centerX, centerZ, settings);
            WorldBorder netherBorder = nether.getWorldBorder();
            double rawX = nether.getDimension().isShrunk() ? nb.getCenterX() * BorderMath.NETHER_SCALE : nb.getCenterX();
            double rawZ = nether.getDimension().isShrunk() ? nb.getCenterZ() * BorderMath.NETHER_SCALE : nb.getCenterZ();
            netherBorder.setCenter(rawX, rawZ);
            netherBorder.setSize(nb.getSize());
        }

        ServerWorld end = server.getWorld(World.END);
        if (end != null) {
            WorldBorder endBorder = end.getWorldBorder();
            endBorder.setCenter(0.0, 0.0);
            endBorder.setSize(BorderMath.VANILLA_MAX_BORDER_SIZE);
        }

        syncAllOnlinePlayerBorders(server);
    }

    public void restoreVanillaBorders(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerWorld world : server.getWorlds()) {
            WorldBorder border = world.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(BorderMath.VANILLA_MAX_BORDER_SIZE);
        }
        syncAllOnlinePlayerBorders(server);
    }

    public void tickSoftBorder(MinecraftServer server, ManhuntManager manager) {
        if (server == null || manager == null) {
            return;
        }
        MatchState state = manager.getStateMachine().getState();
        ManhuntSettings settings = manager.getSettings();
        if (!state.isActiveMatch() || settings.borderType != SettingEnums.BorderType.SOFT) {
            softBorderTracker.clear();
            return;
        }
        if (state != MatchState.HEAD_START && state != MatchState.RUNNING) {
            return;
        }
        if (!manager.getRuntimeData().hasActiveCenter()) {
            return;
        }

        int cx = manager.getRuntimeData().getActiveCenterX();
        int cz = manager.getRuntimeData().getActiveCenterZ();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID uuid = player.getUuid();
            if (manager.getHandshakeManager().isPending(uuid)
                    || player.isSpectator()
                    || player.isCreative()
                    || !player.isAlive()) {
                softBorderTracker.removePlayer(uuid);
                continue;
            }
            String dimId = player.getServerWorld().getRegistryKey().getValue().toString();
            BorderMath.DimensionBorder dimBorder = BorderMath.forDimension(dimId, cx, cz, settings);
            boolean outside = !dimBorder.contains(player.getX(), player.getZ());
            double distOut = dimBorder.distanceOutside(player.getX(), player.getZ());

            SoftBorderTracker.TickOutcome outcome = softBorderTracker.tickPlayer(
                    uuid,
                    outside,
                    distOut,
                    settings.borderSoftGraceSeconds,
                    settings.borderSoftDamageIntervalSeconds
            );

            int roundedDist = Math.max(1, (int) Math.ceil(outcome.getDistanceOutside()));
            if (outcome.isReturnedInside()) {
                AnnouncementHelper.sendActionBar(
                        player,
                        new TranslatableText("top-manhunt.border.soft.returned").formatted(Formatting.GREEN)
                );
            } else if (outcome.getPhase() == SoftBorderTracker.Phase.GRACE) {
                if (outcome.isNewlyOutside() || outcome.getGraceRemainingTicks() % 20 == 0) {
                    int secLeft = Math.max(1, (outcome.getGraceRemainingTicks() + 19) / 20);
                    AnnouncementHelper.sendActionBar(
                            player,
                            new TranslatableText(
                                    "top-manhunt.border.soft.warning_grace",
                                    Integer.valueOf(secLeft),
                                    Integer.valueOf(roundedDist)
                            ).formatted(Formatting.RED, Formatting.BOLD)
                    );
                    if (outcome.isNewlyOutside() || secLeft <= 3) {
                        player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.7f, 0.8f);
                    }
                }
            } else if (outcome.getPhase() == SoftBorderTracker.Phase.DAMAGING && outcome.isShouldDamage()) {
                AnnouncementHelper.sendActionBar(
                        player,
                        new TranslatableText(
                                "top-manhunt.border.soft.warning_damage",
                                Integer.valueOf(roundedDist)
                        ).formatted(Formatting.DARK_RED, Formatting.BOLD)
                );
                player.damage(SOFT_BORDER_DAMAGE, settings.borderSoftDamageAmount);
            }
        }
    }

    public void clearPlayer(UUID playerId) {
        softBorderTracker.removePlayer(playerId);
    }

    public void clearTransientState() {
        softBorderTracker.clear();
    }
}
