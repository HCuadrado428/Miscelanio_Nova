package com.miscelanea.mixin;

import com.miscelanea.admin.Vanish;
import net.minecraft.server.rcon.thread.QueryThreadGs4;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * La consulta del servidor ({@code enable-query}, el protocolo GameSpy 4 que usan las webs de estado): no cuenta ni
 * nombra a los que están en vanish, como la lista de servidores. Va en su propio hilo: los nombres salen de una copia
 * que se rehace cada segundo ({@link Vanish#paraLaConsulta}).
 *
 * <p>La cuenta se escribe como texto justo después de un texto conocido (el nombre del mundo en la respuesta corta,
 * {@code numplayers} en la larga): se cambia ese texto, y solo si es un número. require = 0: si no se aplica, el juego
 * arranca igual y {@code ComprobarMixins} lo avisa en el registro.
 */
@Mixin(QueryThreadGs4.class)
public abstract class ConsultaMixin {

    @Shadow
    private String worldName;

    @Unique
    private String miscelanea$anterior = "";

    @ModifyVariable(method = "buildRuleResponse", require = 0, at = @At("STORE"), ordinal = 0)
    private String[] miscelanea$nombresSinVanish(String[] nombres) {
        return Vanish.paraLaConsulta(nombres);
    }

    @ModifyArg(method = "buildRuleResponse", require = 0, index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/rcon/NetworkDataOutputStream;writeString(Ljava/lang/String;)V"))
    private String miscelanea$cuentaLarga(String texto) {
        String antes = miscelanea$anterior;
        miscelanea$anterior = texto;
        return "numplayers".equals(antes) ? Vanish.cuentaParaLaConsulta(texto) : texto;
    }

    @ModifyArg(method = "processPacket", require = 0, index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/rcon/NetworkDataOutputStream;writeString(Ljava/lang/String;)V"))
    private String miscelanea$cuentaCorta(String texto) {
        String antes = miscelanea$anterior;
        miscelanea$anterior = texto;
        return antes != null && antes.equals(worldName) ? Vanish.cuentaParaLaConsulta(texto) : texto;
    }
}
