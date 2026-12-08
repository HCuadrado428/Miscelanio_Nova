package com.miscelanea.mixin.mapas;

import com.miscelanea.client.admin.MapasCliente;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Predicate;

/**
 * Cuando un minimapa busca entidades en una zona del mundo del cliente, no le llegan los que están en vanish. Ver
 * {@link MapasCliente}. (El mundo del servidor de una partida de un jugador pasa por aquí también: se deja como está.)
 */
@Mixin(Level.class)
public abstract class MapaMundoMixin {

    @Inject(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void miscelanea$sinVanishParaElMapa(Entity salvo, AABB zona, Predicate<? super Entity> filtro, CallbackInfoReturnable<List<Entity>> cir) {
        if (!((Level) (Object) this).isClientSide) return;
        List<Entity> antes = cir.getReturnValue(), ahora = MapasCliente.sinOcultos(antes);
        if (ahora != antes) cir.setReturnValue(ahora);
    }

    @Inject(method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private <T extends Entity> void miscelanea$sinVanishPorTipoParaElMapa(EntityTypeTest<Entity, T> tipo, AABB zona, Predicate<? super T> filtro,
                                                                          CallbackInfoReturnable<List<T>> cir) {
        if (!((Level) (Object) this).isClientSide) return;
        List<T> antes = cir.getReturnValue(), ahora = MapasCliente.sinOcultos(antes);
        if (ahora != antes) cir.setReturnValue(ahora);
    }
}
