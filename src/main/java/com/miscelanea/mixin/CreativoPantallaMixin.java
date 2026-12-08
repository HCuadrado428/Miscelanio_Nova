package com.miscelanea.mixin;

import com.miscelanea.client.admin.CreativoCliente;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La pantalla del creativo de quien tiene un rango con límite solo enseña lo que puede coger: cada vez que el juego
 * llena la lista de objetos (al cambiar de pestaña, al buscar, al recalcular las pestañas) se le quitan los demás.
 * Es una ayuda para no confundir; lo que de verdad lo impide está en el servidor.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativoPantallaMixin {

    @Shadow
    private float scrollOffs;

    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    private void selectTab(CreativeModeTab pestana) {
        throw new AssertionError();
    }

    /** Si la pestaña en la que se quedó la última vez ya no se le enseña, la pantalla se abre en la primera que sí. */
    @Inject(method = "init", at = @At("TAIL"))
    private void miscelanea$noAbrirEnUnaEscondida(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!CreativoCliente.limitado() || mc.screen != (Object) this || selectedTab.getType() != CreativeModeTab.Type.CATEGORY || selectedTab.shouldDisplay()) return;
        for (CreativeModeTab t : CreativeModeTabs.tabs())
            if (t.getType() == CreativeModeTab.Type.CATEGORY) {
                selectTab(t);
                return;
            }
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void miscelanea$alCambiarDePestana(CallbackInfo ci) {
        miscelanea$soloLoPermitido();
    }

    @Inject(method = "refreshSearchResults", at = @At("TAIL"))
    private void miscelanea$alBuscar(CallbackInfo ci) {
        miscelanea$soloLoPermitido();
    }

    @Inject(method = "refreshCurrentTabContents", at = @At("TAIL"))
    private void miscelanea$alRecalcular(CallbackInfo ci) {
        miscelanea$soloLoPermitido();
    }

    @Unique
    private void miscelanea$soloLoPermitido() {
        if (!CreativoCliente.limitado()) return;
        @SuppressWarnings("unchecked")
        CreativeModeInventoryScreen.ItemPickerMenu menu = ((AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu>) (Object) this).getMenu();
        if (menu.items.removeIf(pila -> !CreativoCliente.permitido(pila))) menu.scrollTo(scrollOffs);
    }
}
