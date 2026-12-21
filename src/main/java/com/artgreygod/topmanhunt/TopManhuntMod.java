package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.command.ManhuntCommands;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import com.artgreygod.topmanhunt.server.CompassManager;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Optional;

public class TopManhuntMod implements ModInitializer {
    public static final String MOD_ID = "top-manhunt";
    public static final int PROTOCOL_VERSION = 3;
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    public static String getModVersion() {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(MOD_ID);
        if (container.isPresent()) {
            return container.get().getMetadata().getVersion().getFriendlyString();
        }
        return "0.2.4";
    }

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing TOP Manhunt {} (protocol v{})", getModVersion(), PROTOCOL_VERSION);
        ManhuntPackets.registerServerReceivers();
        ManhuntCommands.register();
        registerInteractionCallbacks();

        ServerLifecycleEvents.SERVER_STARTED.register(new ServerLifecycleEvents.ServerStarted() {
            @Override
            public void onServerStarted(MinecraftServer server) {
                ManhuntManager.onServerStarted(server);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(new ServerTickEvents.EndTick() {
            @Override
            public void onEndTick(MinecraftServer server) {
                ManhuntManager manager = ManhuntManager.get(server);
                if (manager != null) {
                    manager.tick();
                }
            }
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(new ServerLifecycleEvents.ServerStopped() {
            @Override
            public void onServerStopped(MinecraftServer server) {
                ManhuntManager.onServerStopped(server);
            }
        });
    }

    private void registerInteractionCallbacks() {
        AttackBlockCallback.EVENT.register(new AttackBlockCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, BlockPos pos, Direction direction) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null && manager.shouldBlockInteraction(sp)) {
                        return ActionResult.FAIL;
                    }
                }
                return ActionResult.PASS;
            }
        });

        PlayerBlockBreakEvents.BEFORE.register(new PlayerBlockBreakEvents.Before() {
            @Override
            public boolean beforeBlockBreak(World world, PlayerEntity player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null && manager.shouldBlockInteraction(sp)) {
                        return false;
                    }
                }
                return true;
            }
        });

        UseBlockCallback.EVENT.register(new UseBlockCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, BlockHitResult hitResult) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.getSpectatorManager().isLockedSpectator(manager, sp)) {
                            manager.getSpectatorManager().cycleTarget(sp.server, manager, sp, 1);
                            return ActionResult.FAIL;
                        }
                        if (manager.shouldBlockInteraction(sp)) {
                            return ActionResult.FAIL;
                        }
                    }
                }
                return ActionResult.PASS;
            }
        });

        UseItemCallback.EVENT.register(new UseItemCallback() {
            @Override
            public TypedActionResult<ItemStack> interact(PlayerEntity player, World world, Hand hand) {
                ItemStack stack = player.getStackInHand(hand);
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.shouldBlockInteraction(sp)) {
                            return TypedActionResult.fail(stack);
                        }
                        if (CompassManager.isTrackerCompass(stack)
                                && manager.getCompassManager().onTrackerRightClick(sp.server, manager, sp)) {
                            return TypedActionResult.success(stack);
                        }
                    }
                }
                return TypedActionResult.pass(stack);
            }
        });

        UseEntityCallback.EVENT.register(new UseEntityCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.getSpectatorManager().isLockedSpectator(manager, sp)) {
                            manager.getSpectatorManager().cycleTarget(sp.server, manager, sp, 1);
                            return ActionResult.FAIL;
                        }
                        if (manager.shouldBlockInteraction(sp)) {
                            return ActionResult.FAIL;
                        }
                        ItemStack held = sp.getStackInHand(hand);
                        if (CompassManager.isTrackerCompass(held)
                                && manager.getCompassManager().isBoundProtectionActive(manager, sp)
                                && (entity instanceof ItemFrameEntity || entity instanceof ArmorStandEntity)) {
                            manager.getCompassManager().resyncInventoryAfterBlockedClick(sp.currentScreenHandler, sp);
                            return ActionResult.FAIL;
                        }
                    }
                }
                return ActionResult.PASS;
            }
        });

        AttackEntityCallback.EVENT.register(new AttackEntityCallback() {
            @Override
            public ActionResult interact(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
                if (player instanceof ServerPlayerEntity) {
                    ServerPlayerEntity sp = (ServerPlayerEntity) player;
                    ManhuntManager manager = ManhuntManager.get(sp.server);
                    if (manager != null) {
                        if (manager.getSpectatorManager().isLockedSpectator(manager, sp)) {
                            manager.getSpectatorManager().cycleTarget(sp.server, manager, sp, -1);
                            return ActionResult.FAIL;
                        }
                        if (manager.shouldBlockInteraction(sp)) {
                            return ActionResult.FAIL;
                        }
                        manager.onPlayerAttackEntity(sp);
                    }
                }
                return ActionResult.PASS;
            }
        });
    }
}
