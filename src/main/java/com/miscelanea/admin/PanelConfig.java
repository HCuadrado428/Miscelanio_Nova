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
    private static final String[] SECCIONES = {"jugadores", "rangos", "vanish", "mundo", "eventos", "moderar", "moviles", "reportes"};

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

        ConfigServidor.definirEntero(b, "moderacion.registro_maximo", 5000, 100, 100000,
                "Moderación: cuántas líneas de poca monta (mirar un inventario, ir, traer, atender un reporte...) guarda el registro de"
                + " moderación. Al pasar de ahí se borran las más viejas.");
        ConfigServidor.definirEntero(b, "moderacion.sensibles_maximo", 5000, 100, 100000, "Moderación: cuántas líneas de lo sensible (castigos,"
                + " cosas quitadas o borradas, saldos ajustados, reportes cerrados) y de todo lo que hacen los op se guardan, aparte de lo de"
                + " poca monta, que nunca las borra.");
        ConfigServidor.definirEntero(b, "moderacion.por_autor_maximo", 1000, 10, 100000, "Moderación: cuántas líneas puede tener un mismo admin"
                + " en cada parte del registro. Al pasar de ahí se borran las suyas más viejas, no las de los demás.");
        ConfigServidor.definirEntero(b, "moderacion.agrupar_segundos", 600, 0, 86400, "Moderación: lo mismo repetido por el mismo admin en menos"
                + " de estos segundos queda en una sola línea del registro («×N»), y volver a mirar lo mismo (los chats, el banco, la galería"
                + " o las llamadas de alguien) no se apunta otra vez. 0: se apunta todo siempre.");
        ConfigServidor.definirEntero(b, "moderacion.lecturas_maximo", 5000, 100, 100000, "Moderación: cuántas lecturas (chats, notas de voz,"
                + " fotos, galerías, bancos y llamadas de otros que ha mirado un admin) se guardan, aparte del resto del registro. Al pasar de ahí"
                + " se borran las más viejas; las demás acciones nunca las borran.");
        ConfigServidor.definirEntero(b, "moderacion.ajuste_maximo", 100000, 1, 1000000000,
                "Moderación: lo máximo que un admin puede sumar o quitar del saldo de alguien de una vez.");
        ConfigServidor.definirEntero(b, "moderacion.llamadas_maximo", 2000, 100, 100000, "Moderación: cuántas llamadas entre jugadores (quién"
                + " llamó a quién, cuándo y cuánto duró) se guardan en el registro de moderación, aparte de lo demás.");

        ConfigServidor.definirEntero(b, "reportes.abiertos_maximo", 3, 1, 50, "Reportes: cuántos reportes sin cerrar puede tener a la vez cada jugador.");
        ConfigServidor.definirEntero(b, "reportes.segundos_entre", 60, 0, 86400, "Reportes: cuántos segundos tienen que pasar entre dos reportes del mismo jugador.");
        ConfigServidor.definirEntero(b, "reportes.por_dia", 10, 1, 1000, "Reportes: cuántos reportes puede hacer cada jugador en 24 horas.");
        ConfigServidor.definirEntero(b, "reportes.cerrados_maximo", 1000, 10, 100000,
                "Reportes: cuántos reportes cerrados se guardan. Al pasar de ahí se borran los que se cerraron antes (los abiertos, nunca).");
        ConfigServidor.definirEntero(b, "reportes.avisos_por_minuto", 6, 1, 1000,
                "Reportes: cuántos avisos de reportes nuevos les llegan a los admins por minuto, entre todos. Los que pasen se juntan en un «N reportes nuevos».");
        ConfigServidor.definirEntero(b, "reportes.abiertos_total", 200, 1, 100000,
                "Reportes: cuántos reportes sin cerrar puede haber en total. Al llegar, no se aceptan más (ni se reabren) hasta que se cierre alguno.");
        ConfigServidor.definirBool(b, "reportes.proteger_denunciante", true, "Reportes: mientras un reporte contra un admin siga sin cerrar,"
                + " ese admin (aunque sea op) no puede castigar a quien le ha reportado ni quitarle o borrarle nada desde el panel; lo tiene"
                + " que hacer otro admin. Si solo hay un op en el servidor, puede convenir quitarlo.");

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
                "Búsqueda y carrera: cuánto dinero del banco del móvil se puede dar como mucho a cada puesto (solo un op puede dar"
                        + " dinero; 0: premios solo en objetos)");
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
