package com.miscelanea.admin;

import com.miscelanea.ConfigServidor;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Las claves del panel de admins en {@code serverconfig/miscelanea-server.toml} (claves sueltas, como en Nova 3). Las
 * define {@link ConfigServidor} al construir el archivo, así que aquí no se puede tocar ninguna clase del panel: solo
 * los nombres y los valores de partida.
 */
public final class PanelConfig {

    private PanelConfig() {}

    /** Las secciones que trae esta parte del panel (cada una con su interruptor {@code panel.<id>.activa}). */
    private static final String[] SECCIONES = {"jugadores", "rangos", "vanish", "mundo", "eventos"};

    /** Las chuches de la piñata si no se dice otra cosa: comida dulce del juego, y una manzana dorada muy de vez en cuando. */
    public static final String CHUCHES_BASE = "minecraft:cookie*10, minecraft:sweet_berries*6, minecraft:pumpkin_pie*4, "
            + "minecraft:glow_berries*4, minecraft:honey_bottle*2, minecraft:cake*1, minecraft:golden_apple*1";
    /** Los objetos que se pueden dar de premio en la búsqueda y la carrera si no se dice otra cosa. */
    public static final String PREMIOS_BASE = "minecraft:diamond, minecraft:emerald, minecraft:gold_ingot, minecraft:iron_ingot, "
            + "minecraft:golden_apple, minecraft:cookie, minecraft:cake, minecraft:experience_bottle, minecraft:name_tag, minecraft:firework_rocket";

    /**
     * Las claves, agrupadas por tabla: en el archivo cada tabla ({@code [eventos.pinata]}...) tiene que salir de una
     * vez, así que todas las claves de una misma tabla se definen seguidas.
     */
    public static void definir(ForgeConfigSpec.Builder b) {
        for (String s : SECCIONES)
            ConfigServidor.definirBool(b, "panel." + s + ".activa", true, "Panel de admins: activa la sección «" + s + "».");
        ConfigServidor.definirBool(b, "creativo.por_rango.activo", true,
                "Creativo por rango: aplica el límite de lo que cada rango puede coger en creativo.");

        activo(b, "pinata");
        ConfigServidor.definirEntero(b, "eventos.pinata.segundos", 60, 10, 600, "Piñata: cuántos segundos dura");
        ConfigServidor.definirEntero(b, "eventos.pinata.chuches_por_segundo", 4, 1, 20, "Piñata: cuántas chuches suelta como mucho cada segundo");
        ConfigServidor.definirEntero(b, "eventos.pinata.chuches_total", 80, 1, 2000, "Piñata: cuántas chuches suelta como mucho en total; al llegar, se acaba");
        ConfigServidor.definirTexto(b, "eventos.pinata.chuches", CHUCHES_BASE, "Piñata: las chuches que suelta, separadas por comas. Cada una es el id"
                + " del objeto y, si se quiere, *cuánto pesa en el sorteo (minecraft:cookie*10 sale diez veces más que minecraft:cake*1)");
        ConfigServidor.definirEntero(b, "eventos.pinata.espera", 120, 0, 3600,
                "Piñata: cuántos segundos hay que esperar, desde que acaba una, para lanzar otra (0: sin espera)");

        activo(b, "aviso");

        activo(b, "cuenta");
        ConfigServidor.definirEntero(b, "eventos.cuenta.maximo", 300, 10, 3600, "Cuenta atrás: cuántos segundos puede durar como mucho");

        ConfigServidor.definirEntero(b, "eventos.competir.max_minutos", 30, 1, 180, "Búsqueda y carrera: cuántos minutos pueden durar como mucho");
        ConfigServidor.definirTexto(b, "eventos.competir.premios", PREMIOS_BASE,
                "Búsqueda y carrera: los objetos que se pueden dar de premio, separados por comas");
        ConfigServidor.definirEntero(b, "eventos.competir.max_objetos", 16, 1, 64,
                "Búsqueda y carrera: cuántos objetos se pueden dar como mucho a cada puesto");
        ConfigServidor.definirEntero(b, "eventos.competir.max_dinero", 1000, 0, 1_000_000,
                "Búsqueda y carrera: cuánto dinero del banco se puede dar como mucho a cada puesto (solo un op puede dar dinero; hasta que"
                        + " llegue el banco nuevo del móvil no se puede dar dinero)");
        ConfigServidor.definirEntero(b, "eventos.competir.min_participantes_premio", 3, 1, 100,
                "Búsqueda y carrera: con menos participantes que estos se juega, pero sin premios (para que no se los den entre dos)");
        ConfigServidor.definirEntero(b, "eventos.competir.max_dinero_dia", 3000, 0, 10_000_000,
                "Búsqueda y carrera: cuánto dinero de premio puede repartir como mucho cada op al día, sumando todos sus eventos");

        activo(b, "busqueda");
        espera(b, "busqueda");
        ConfigServidor.definirEntero(b, "eventos.busqueda.caliente_cada", 60, 10, 600,
                "Búsqueda del tesoro: cada cuántos segundos sale «caliente / frío» (si se lanza con esa opción)");

        activo(b, "carrera");
        espera(b, "carrera");
        ConfigServidor.definirEntero(b, "eventos.carrera.radio", 3, 1, 10,
                "Carrera: a cuántos bloques de un punto (o de la meta) hay que pasar para que cuente");
    }

    private static void activo(ForgeConfigSpec.Builder b, String evento) {
        ConfigServidor.definirBool(b, "eventos." + evento + ".activo", true, "Eventos del panel de admins: activa el evento «" + evento + "».");
    }

    private static void espera(ForgeConfigSpec.Builder b, String evento) {
        ConfigServidor.definirEntero(b, "eventos." + evento + ".espera", 120, 0, 3600,
                "Eventos: cuántos segundos hay que esperar, desde que acaba una " + evento + ", para lanzar otra (0: sin espera)");
    }
}
