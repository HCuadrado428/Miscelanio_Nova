package com.miscelanea.mixin;

import com.miscelanea.pociones.ObjetoSuelto;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Imán: lo que suelta un jugador al morir es suyo (el juego no lo apunta), para que el imán de otro no se lo lleve.
 * Con {@code @Redirect} porque Miscelánea no lleva MixinExtras; solo hay una llamada y se hace tal cual.
 */
@Mixin(Inventory.class)
public abstract class InventarioPocionesMixin {

    @Redirect(method = "dropAll", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity miscelanea$alMorir(Player jugador, ItemStack objeto, boolean alrededor, boolean conNombre) {
        ItemEntity suelto = jugador.drop(objeto, alrededor, conNombre);
        if (suelto != null) ((ObjetoSuelto) suelto).miscelanea$deMuerto(jugador.getUUID());
        return suelto;
    }
}
