package com.miscelanea.movil.fotos;

import com.miscelanea.movil.MovilRegistro;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * El palo selfie: hay que llevarlo encima (en el inventario o en la otra mano, como el móvil) para hacerse un selfie con
 * palo con la cámara del móvil. Sin él, el selfie es solo con la mano. Lo mira el cliente (para dejar o no pasar al
 * palo) y también el servidor, que no reparte la pose del palo de quien no lo lleva ({@link Selfies}).
 */
public final class PaloSelfie {

    private PaloSelfie() {}

    /** El objeto nuevo (lo registra {@link MovilRegistro}, en la pestaña Varios junto al móvil). */
    public static Item nuevo() {
        return new Objeto(new Item.Properties().stacksTo(1));
    }

    /** Si el jugador lleva un palo selfie encima: en el inventario o en la mano secundaria. */
    public static boolean lleva(Player j) {
        for (ItemStack s : j.getInventory().items)
            if (s.is(MovilRegistro.PALO_SELFIE.get())) return true;
        return j.getOffhandItem().is(MovilRegistro.PALO_SELFIE.get());
    }

    /** El objeto, con su ayuda. */
    private static final class Objeto extends Item {

        Objeto(Properties p) {
            super(p);
        }

        @Override
        public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> lista, TooltipFlag f) {
            lista.add(Component.translatable("item.miscelanea.palo_selfie.ayuda1").withStyle(ChatFormatting.GRAY));
            lista.add(Component.translatable("item.miscelanea.palo_selfie.ayuda2").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
