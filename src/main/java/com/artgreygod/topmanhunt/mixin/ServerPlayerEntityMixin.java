package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    @Inject(method = "onDeath", at = @At("HEAD"))
    private void topmanhunt$onDeath(DamageSource source, CallbackInfo ci) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null) {
            manager.onPlayerDeath(self, source);
        }
    }

    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void topmanhunt$onCopyFrom(ServerPlayerEntity oldPlayer, boolean alive, CallbackInfo ci) {
        if (alive) {
            return;
        }
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null && manager.shouldKeepInventory(oldPlayer)) {
            self.inventory.clone(oldPlayer.inventory);
            self.experienceLevel = oldPlayer.experienceLevel;
            self.totalExperience = oldPlayer.totalExperience;
            self.experienceProgress = oldPlayer.experienceProgress;
            self.setScore(oldPlayer.getScore());
        }
    }

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null && manager.isPlayerInvulnerable(self)) {
            cir.setReturnValue(Boolean.FALSE);
        }
    }

    @Inject(method = "setCameraEntity", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onSetCameraEntity(Entity entity, CallbackInfo ci) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null && manager.getSpectatorManager().shouldBlockCameraChange(manager, self, entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onDropItem(ItemStack stack, boolean throwRandomly, boolean retainOwnership,
                                       CallbackInfoReturnable<ItemEntity> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null && manager.getCompassManager().handleBoundDropPrevented(self, stack, manager)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "changeDimension", at = @At("HEAD"))
    private void topmanhunt$onChangeDimensionStart(ServerWorld destination, CallbackInfoReturnable<Entity> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null) {
            manager.getCompassManager().recordDimensionChangeStart(self, manager);
        }
    }

    @Inject(method = "changeDimension", at = @At("RETURN"))
    private void topmanhunt$onChangeDimensionEnd(ServerWorld destination, CallbackInfoReturnable<Entity> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null) {
            manager.getCompassManager().recordDimensionChangeEnd(self, manager);
        }
    }

    @Inject(method = "openHandledScreen(Lnet/minecraft/screen/NamedScreenHandlerFactory;)Ljava/util/OptionalInt;", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onOpenHandledScreen(NamedScreenHandlerFactory factory, CallbackInfoReturnable<OptionalInt> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ManhuntManager manager = ManhuntManager.get(self.server);
        if (manager != null && manager.getStateMachine().getState() == MatchState.PAUSED) {
            cir.setReturnValue(OptionalInt.empty());
        }
    }
}
