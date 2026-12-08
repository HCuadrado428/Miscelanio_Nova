package com.miscelanea.mixin;

import com.miscelanea.client.admin.CreativoCliente;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

/** Una pestaña del creativo en la que este jugador no puede coger nada (por su rango) no se le enseña. Solo en el cliente. */
@Mixin(CreativeModeTab.class)
public abstract class CreativoPestanaMixin {

    @Shadow
    private Collection<ItemStack> displayItems;

    @Inject(method = "shouldDisplay", at = @At("RETURN"), cancellable = true)
    private void miscelanea$sinPestanasVacias(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && CreativoCliente.escondida((CreativeModeTab) (Object) this, displayItems)) cir.setReturnValue(false);
    }
}
