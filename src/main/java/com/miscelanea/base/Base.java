package com.miscelanea.base;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La base común que viene de Nova 3 ({@link ArchivoSeguro}, {@link DatosGuardados}, {@link Canal}, {@link Textos}):
 * sus claves de configuración y lo que tiene que pasar en cada tic y al parar el servidor. Los sistemas que la usan no
 * tienen que engancharse a nada de esto.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Base {

    private Base() {}

    /** Cuántas acciones por segundo se le atienden a un jugador en cada canal; las que pasen de ahí se tiran. */
    public static final String ACCIONES_POR_SEGUNDO = "base.red.acciones_por_segundo";
    /** Cada cuánto, como mucho, se escriben los datos guardados mientras cambian. */
    public static final String SEGUNDOS_ENTRE_ESCRITURAS = "base.datos.segundos_entre_escrituras";

    /** Las claves de la base (las define {@link ConfigServidor} al construir el archivo). */
    public static void definirClaves(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirEntero(b, ACCIONES_POR_SEGUNDO, 40, 5, 1000,
                "Acciones por segundo que se le atienden a cada jugador en cada canal del mod (móvil, panel...); las demás se tiran sin mirarlas.");
        ConfigServidor.definirEntero(b, SEGUNDOS_ENTRE_ESCRITURAS, 5, 1, 300,
                "Cada cuántos segundos, como mucho, se escriben en el disco los datos del mod que han cambiado (además del guardado normal del mundo).");
    }

    @SubscribeEvent
    public static void tic(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.getServer() == null) return;
        if (e.getServer().getTickCount() % 20 == 0) Canal.nuevoSegundo();
        DatosGuardados.volcarTodos(e.getServer());
    }

    @SubscribeEvent
    public static void parando(ServerStoppingEvent e) {
        DatosGuardados.volcarTodosYa(e.getServer());
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        DatosGuardados.cerrar();
        Canal.olvidarTodo();
    }
}
