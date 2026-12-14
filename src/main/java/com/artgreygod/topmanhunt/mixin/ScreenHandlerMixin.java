package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ScreenHandler.class)
public abstract class ScreenHandlerMixin {
    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onSlotClick(int slotIndex, int clickData, SlotActionType actionType,
                                        PlayerEntity player, CallbackInfoReturnable<ItemStack> cir) {
        if (!(player instanceof ServerPlayerEntity)) {
            return;
        }
        ServerPlayerEntity serverPlayer = (ServerPlayerEntity) player;
        ManhuntManager manager = ManhuntManager.get(serverPlayer.server);
        if (manager == null) {
            return;
        }
        ScreenHandler handler = (ScreenHandler) (Object) this;
        if (manager.getStateMachine().getState() == MatchState.PAUSED
                || manager.getCompassManager().shouldCancelSlotClick(handler, slotIndex, clickData, actionType, serverPlayer, manager)) {
            manager.getCompassManager().resyncInventoryAfterBlockedClick(handler, serverPlayer);
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
