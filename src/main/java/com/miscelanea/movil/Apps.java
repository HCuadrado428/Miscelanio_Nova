package com.miscelanea.movil;

import com.miscelanea.ConfigServidor;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Las apps del móvil que existen (traído de Nova 3).
 *
 * <p><b>Cómo se añade una app:</b>
 * <ol>
 *   <li>En la clase de la app: {@code public static final AppMovil APP = Apps.registrar(new AppMovil("mi_app", 50))}, y
 *       que {@link Movil#cargarApps()} toque esa clase: así tiene su interruptor {@code movil.mi_app.activa} en la
 *       configuración (las claves se definen al construir el archivo, antes de que el juego arranque).</li>
 *   <li>Lo que el jugador puede pedir al servidor: {@code MovilRed.alRecibir("mi_app", "accion", ...)}. Sus datos
 *       guardados: {@code DatosMovil.de(servidor).app(jugador, "mi_app")}.</li>
 *   <li>En el cliente: {@code AppsCliente.registrar(new AppCliente(app, icono, MiVista::new))}.</li>
 * </ol>
 * No hay que tocar la pantalla del móvil ni las demás apps.
 */
public final class Apps {

    private Apps() {}

    private static final Map<String, AppMovil> APPS = new LinkedHashMap<>();
    /** Las apps que tienen su interruptor en la configuración (las que se registraron antes de construirla). */
    private static final Set<String> CON_CLAVE = new HashSet<>();

    public static synchronized AppMovil registrar(AppMovil app) {
        if (!app.id().matches("[a-z0-9_]{1,24}"))
            throw new IllegalArgumentException("Id de app no válido: " + app.id());
        if (APPS.putIfAbsent(app.id(), app) != null)
            throw new IllegalStateException("Ya hay una app con el id " + app.id());
        return app;
    }

    /** La clave de la configuración que enciende o apaga esa app. */
    public static String claveActiva(String id) {
        return "movil." + id + ".activa";
    }

    /** Los interruptores de las apps que ya están registradas (lo llama {@link Movil#definirClaves}). */
    static synchronized void definirClaves(ForgeConfigSpec.Builder b) {
        for (AppMovil app : APPS.values()) {
            if (!CON_CLAVE.add(app.id())) continue;
            ConfigServidor.definirBool(b, claveActiva(app.id()), true, "Móvil: activa la app «" + app.id() + "».");
        }
    }

    /** Todas, en el orden de la pantalla de inicio. */
    public static synchronized List<AppMovil> todas() {
        List<AppMovil> l = new ArrayList<>(APPS.values());
        l.sort(Comparator.comparingInt(AppMovil::orden));
        return l;
    }

    /** La app con ese id, o null. */
    public static synchronized AppMovil porId(String id) {
        return APPS.get(id);
    }

    /**
     * Si la app existe y el servidor la tiene activa. Una app registrada después de construir la configuración (las de
     * las pruebas) no tiene interruptor y está siempre activa.
     */
    public static boolean activa(String id) {
        synchronized (Apps.class) {
            if (!APPS.containsKey(id)) return false;
            if (!CON_CLAVE.contains(id)) return true;
        }
        return ConfigServidor.bool(claveActiva(id));
    }
}
