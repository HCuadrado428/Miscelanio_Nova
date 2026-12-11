package com.miscelanea.base;

import com.miscelanea.Miscelanea;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Para la CI (el trabajo que arranca un servidor sin nadie dentro): un mixin solo se aplica cuando el juego carga la
 * clase a la que va, y hay clases que no se cargan hasta que entra alguien (la conexión de un jugador, por ejemplo), así
 * que un mixin roto podía pasar ese trabajo sin que nadie lo viera. Con {@code -Dmiscelanea.comprobar_mixins=true}, al
 * acabar de arrancar se cargan todas las clases a las que van los mixins del mod: si alguno no se puede aplicar, sale un
 * error en el registro (y la CI falla). Sin esa opción no hace nada.
 *
 * <p>Qué clases son se lo deja dicho {@code mixin.ComprobarMixins} (el plugin de los mixins) en una propiedad del
 * sistema: a las clases del paquete de los mixins no se las puede llamar desde el resto del mod.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MixinsAlArrancar {

    private MixinsAlArrancar() {}

    /** La opción de la JVM que lo enciende. */
    public static final String OPCION = "miscelanea.comprobar_mixins";
    /** Donde el plugin de los mixins deja las clases a las que van, separadas por comas. */
    public static final String DESTINOS = "miscelanea.mixins.destinos";

    @SubscribeEvent
    public static void arrancado(ServerStartedEvent e) {
        if (!Boolean.getBoolean(OPCION)) return;
        String destinos = System.getProperty(DESTINOS, "");
        if (destinos.isEmpty()) {
            Miscelanea.LOGGER.error("Miscelánea: no se sabe a qué clases van los mixins: no se pueden comprobar");
            return;
        }
        int bien = 0, mal = 0;
        for (String clase : destinos.split(",")) {
            try {
                // sin inicializarla: basta con que se cargue, que es cuando se le aplican los mixins
                Class.forName(clase, false, MixinsAlArrancar.class.getClassLoader());
                bien++;
            } catch (Throwable t) {
                mal++;
                Miscelanea.LOGGER.error("Miscelánea: Mixin apply failed: no se puede cargar {} con sus mixins", clase, t);
            }
        }
        Miscelanea.LOGGER.info("Miscelánea: comprobados los mixins de {} clases ({} con errores)", bien + mal, mal);
    }
}
