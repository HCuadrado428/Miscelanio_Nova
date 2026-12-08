package com.miscelanea.mixin.mapas;

import com.miscelanea.client.admin.MapasCliente;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Para un minimapa, quien está en vanish es invisible y está agachado: los radares no pintan ni lo uno ni lo otro.
 * Al juego (que lo dibuja en el mundo) y a los demás mods se les responde la verdad. Ver {@link MapasCliente}.
 */
@Mixin(Entity.class)
public abstract class MapaEntidadMixin {

    private boolean miscelanea$tapar() {
        return MapasCliente.ocultaParaQuienPregunta((Entity) (Object) this);
    }

    @Inject(method = "isInvisibleTo", at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$invisibleParaElMapa(Player quien, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && miscelanea$tapar()) cir.setReturnValue(true);
    }

    @Inject(method = "isInvisible", at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$invisibleDelTodoParaElMapa(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && miscelanea$tapar()) cir.setReturnValue(true);
    }

    @Inject(method = "isShiftKeyDown", at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$agachadoParaElMapa(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && miscelanea$tapar()) cir.setReturnValue(true);
    }

    @Inject(method = "isCrouching", at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$enCuclillasParaElMapa(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && miscelanea$tapar()) cir.setReturnValue(true);
    }
}
