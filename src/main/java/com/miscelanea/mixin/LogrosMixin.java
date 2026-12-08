package com.miscelanea.mixin;

import com.miscelanea.admin.Vanish;
import net.minecraft.advancements.Advancement;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Los logros de quien está en vanish no se anuncian en el chat de los demás (ver {@link Vanish#callarSiguiente}). */
@Mixin(PlayerAdvancements.class)
public abstract class LogrosMixin {

    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$logroEnVanish(Advancement logro, String criterio, CallbackInfoReturnable<Boolean> cir) {
        if (Vanish.esta(player)) Vanish.callarSiguiente(player, false);
    }

    @Inject(method = "award", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$logroEnVanishHecho(Advancement logro, String criterio, CallbackInfoReturnable<Boolean> cir) {
        Vanish.dejarDeCallar();
    }
}
