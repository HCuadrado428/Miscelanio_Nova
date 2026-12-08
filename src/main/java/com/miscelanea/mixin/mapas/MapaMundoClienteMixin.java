package com.miscelanea.mixin.mapas;

import com.miscelanea.client.admin.MapasCliente;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Cuando un minimapa pide lo que hay a la vista o los jugadores del mundo, no le llegan los que están en vanish. Ver {@link MapasCliente}. */
@Mixin(ClientLevel.class)
public abstract class MapaMundoClienteMixin {

    @Inject(method = "entitiesForRendering", at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$sinVanishParaElMapa(CallbackInfoReturnable<Iterable<Entity>> cir) {
        Iterable<Entity> antes = cir.getReturnValue(), ahora = MapasCliente.sinOcultosAlRecorrer(antes);
        if (ahora != antes) cir.setReturnValue(ahora);
    }

    @Inject(method = "players", at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$jugadoresSinVanishParaElMapa(CallbackInfoReturnable<List<AbstractClientPlayer>> cir) {
        List<AbstractClientPlayer> antes = cir.getReturnValue(), ahora = MapasCliente.sinOcultos(antes);
        if (ahora != antes) cir.setReturnValue(ahora);
    }
}
