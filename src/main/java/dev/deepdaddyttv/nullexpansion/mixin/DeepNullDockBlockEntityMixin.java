package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.drain.DrainNullItem;
import dev.deepdaddyttv.nullexpansion.drain.LiquidXp;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.upgrade.NullEnergy;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import team.reborn.energy.api.EnergyStorage;

/** What pipes, hoppers and cables find at a dock with a Null of this mod. DeepNull's own storages are empty for them. */
@Mixin(DeepNullDockBlockEntity.class)
abstract class DeepNullDockBlockEntityMixin {
    @Inject(method = "getTransferItemHandler(Lnet/minecraft/core/Direction;)Lnet/fabricmc/fabric/api/transfer/v1/storage/SlottedStorage;", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$items(@Nullable Direction side, CallbackInfoReturnable<SlottedStorage<ItemVariant>> callback) {
        DeepNullDockBlockEntity dock = (DeepNullDockBlockEntity) (Object) this;
        if (dock.getStoredDeepNull().getItem() instanceof ShelfNullItem) {
            callback.setReturnValue(ShelfHandler.of(dock, side));
        }
    }

    @Inject(method = "getTransferFluidHandler(Lnet/minecraft/core/Direction;)Lnet/fabricmc/fabric/api/transfer/v1/storage/SlottedStorage;", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$liquids(@Nullable Direction side, CallbackInfoReturnable<SlottedStorage<FluidVariant>> callback) {
        DeepNullDockBlockEntity dock = (DeepNullDockBlockEntity) (Object) this;
        if (dock.getStoredDeepNull().getItem() instanceof DrainNullItem) {
            callback.setReturnValue(LiquidXp.tank(dock, side));
        }
    }

    @Inject(method = "getTransferEnergyHandler", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$energy(@Nullable Direction side, CallbackInfoReturnable<EnergyStorage> callback) {
        DeepNullDockBlockEntity dock = (DeepNullDockBlockEntity) (Object) this;
        if (dock.getStoredDeepNull().getItem() instanceof UpgradableNull) {
            callback.setReturnValue(NullEnergy.of(dock, side));
        }
    }
}
