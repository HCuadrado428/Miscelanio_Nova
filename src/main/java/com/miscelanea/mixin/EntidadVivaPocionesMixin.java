package com.miscelanea.mixin;

import com.miscelanea.pociones.DatosPociones;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Golpes;
import com.miscelanea.pociones.Movimiento;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import com.miscelanea.pociones.Tamanos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Las pociones en {@link LivingEntity}: el estado sincronizado (se define con la clase, antes que las subclases), los
 * datos del servidor de cada criatura, la caja a escala (modo propio), los empujones tras un golpe, la física de luna y
 * burbuja, los interruptores, el PvP de los efectos que se echan a otros y que el tamaño se guarde con la criatura (quien
 * sale siendo enano en un túnel vuelve siendo enano). Lo que tiene evento de Forge va en {@code pociones.PocionesEventos}.
 */
@Mixin(LivingEntity.class)
public abstract class EntidadVivaPocionesMixin implements DatosPociones.Con {

    @Unique
    private DatosPociones miscelanea$datos;

    @Override
    public DatosPociones miscelanea$datosPociones() {
        if (miscelanea$datos == null) miscelanea$datos = new DatosPociones();
        return miscelanea$datos;
    }

    @Override
    public DatosPociones miscelanea$datosPocionesSiHay() {
        return miscelanea$datos;
    }

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void miscelanea$definirEstado(CallbackInfo ci) {
        EstadoPociones.definir();
    }

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void miscelanea$iniciarEstado(CallbackInfo ci) {
        EstadoPociones.iniciar(((LivingEntity) (Object) this).getEntityData());
    }

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void miscelanea$tamano(Pose postura, CallbackInfoReturnable<EntityDimensions> cir) {
        Tamanos.tocarCaja();
        float s = Tamanos.escalaPropia((LivingEntity) (Object) this);
        if (s != 1.0F) cir.setReturnValue(cir.getReturnValue().scale(s));
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void miscelanea$trasGolpe(DamageSource fuente, float cantidad, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) Golpes.trasGolpe((LivingEntity) (Object) this, fuente);
    }

    @Inject(method = "travel", at = @At("TAIL"))
    private void miscelanea$trasViajar(Vec3 hacia, CallbackInfo ci) {
        Movimiento.trasViajar((LivingEntity) (Object) this);
    }

    /** Una poción con el interruptor apagado no se puede poner. */
    @Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
    private void miscelanea$interruptor(MobEffectInstance efecto, CallbackInfoReturnable<Boolean> cir) {
        Pocion p = Pociones.de(efecto.getEffect());
        if (p != null && !((LivingEntity) (Object) this).level().isClientSide && !p.activa()) cir.setReturnValue(false);
    }

    /** PvP: un efecto molesto que otro jugador le echa a un jugador, solo con el PvP del servidor encendido. */
    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"),
            cancellable = true)
    private void miscelanea$pvp(MobEffectInstance efecto, Entity fuente, CallbackInfoReturnable<Boolean> cir) {
        if (Pociones.vetadaPorPvp((LivingEntity) (Object) this, efecto, fuente)) cir.setReturnValue(false);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void miscelanea$guardarTamano(CompoundTag datos, CallbackInfo ci) {
        int pasos = EstadoPociones.pasos(EstadoPociones.de((LivingEntity) (Object) this));
        if (pasos != 0) datos.putInt("miscelanea_tamano", pasos);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void miscelanea$leerTamano(CompoundTag datos, CallbackInfo ci) {
        int pasos = Math.max(-Tamanos.MAX_PASOS, Math.min(Tamanos.MAX_PASOS, datos.getInt("miscelanea_tamano")));
        if (pasos != 0) ((LivingEntity) (Object) this).getEntityData().set(EstadoPociones.ESTADO, EstadoPociones.juntar(0, pasos));
    }
}
