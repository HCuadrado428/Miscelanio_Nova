package com.miscelanea.mixin;

import com.miscelanea.client.pociones.PantallaCliente;
import com.miscelanea.client.pociones.VistaPociones;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Solo en el cliente (va en la lista "client" de miscelanea.mixins.json). Las burbujas de poción las crea cada cliente
 * en {@code tickEffects} a partir del color sincronizado. No salen:
 * <ul>
 *   <li>de un fantasma o un camaleón (ver {@link VistaPociones}), porque delatarían dónde está;</li>
 *   <li>delante de la cara de uno mismo en primera persona si es gigante o enano (salen por toda su caja, que con otro
 *       tamaño queda alrededor de la cámara) o si lleva una poción que ya se nota en su pantalla; y de uno mismo enano
 *       también en tercera persona (la cámara va pegada).</li>
 * </ul>
 * require = 0.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Redirect(method = "tickEffects",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"),
            require = 0)
    private void miscelanea$burbujitas(Level level, ParticleOptions tipo, double x, double y, double z, double vx, double vy, double vz) {
        // (en el servidor integrado addParticle no hace nada, pero no se toca el estado del cliente desde su hilo)
        if (level.isClientSide) {
            LivingEntity yo = (LivingEntity) (Object) this;
            Minecraft mc = Minecraft.getInstance();
            if (yo != mc.player && VistaPociones.seEsconde(yo)) return;
            float escala = com.miscelanea.pociones.Tamanos.escala(yo);
            if (yo == mc.player && mc.options.getCameraType().isFirstPerson() && (escala != 1.0F || PantallaCliente.enPantalla(yo))) return;
            // el enano en tercera persona tiene la cámara pegada: sus burbujitas se verían enormes
            if (yo == mc.player && escala < 1.0F) return;
        }
        level.addParticle(tipo, x, y, z, vx, vy, vz);
    }
}
