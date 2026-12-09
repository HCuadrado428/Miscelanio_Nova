package com.miscelanea.mixin;

import com.miscelanea.pociones.Movimiento;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rebote: al caer sobre un bloque normal (lo que hace el juego al chocar al caer, que es pararse) se rebota como en un
 * bloque de slime. Los que ya hacen algo propio (slime, cama...) no pasan por aquí.
 */
@Mixin(Block.class)
public abstract class BloqueReboteMixin {

    @Inject(method = "updateEntityAfterFallOn", at = @At("HEAD"), cancellable = true)
    private void miscelanea$rebote(BlockGetter nivel, Entity entidad, CallbackInfo ci) {
        if (Movimiento.rebota(entidad)) ci.cancel();
    }
}
