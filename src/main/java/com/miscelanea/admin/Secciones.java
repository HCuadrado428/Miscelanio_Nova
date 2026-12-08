package com.miscelanea.admin;

import com.miscelanea.ConfigServidor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Las secciones del panel de admins que existen.
 *
 * <p><b>Cómo se añade una sección:</b>
 * <ol>
 *   <li>Común: {@code Secciones.registrar(new Seccion("mi_seccion", 50, false))}. Con eso ya tiene su interruptor en
 *       la configuración ({@code panel.mi_seccion.activa}, que se apunta en {@link PanelConfig}) y, si no es solo de op, se puede marcar en un rango.</li>
 *   <li>Lo que se puede pedir al servidor: {@code PanelRed.alRecibir("mi_seccion", "accion", ...)}. Solo llega si el
 *       jugador es op o su rango da esa sección; aun así, <b>valida siempre</b> lo que venga dentro.</li>
 *   <li>En el cliente: {@code SeccionesCliente.registrar(new SeccionCliente(seccion, MiVista::new))} y su nombre en
 *       los idiomas ({@code panel.miscelanea.seccion.mi_seccion}).</li>
 * </ol>
 * No hay que tocar la pantalla del panel ni las demás secciones.
 */
public final class Secciones {

    private Secciones() {}

    private static final Map<String, Seccion> SECCIONES = new LinkedHashMap<>();

    public static Seccion registrar(Seccion s) {
        if (!s.id().matches("[a-z0-9_]{1,24}"))
            throw new IllegalArgumentException("Id de sección no válido: " + s.id());
        if (SECCIONES.putIfAbsent(s.id(), s) != null)
            throw new IllegalStateException("Ya hay una sección con el id " + s.id());
        return s;
    }

    private static String claveActiva(String id) {
        return "panel." + id + ".activa";
    }

    /** Todas, en el orden del menú. */
    public static List<Seccion> todas() {
        List<Seccion> l = new ArrayList<>(SECCIONES.values());
        l.sort(Comparator.comparingInt(Seccion::orden));
        return l;
    }

    /** La sección con ese id, o null. */
    public static Seccion porId(String id) {
        return SECCIONES.get(id);
    }

    /** Secciones apagadas sin pasar por la configuración. Solo se cambia en las pruebas (sus secciones no tienen interruptor). */
    public static java.util.function.Predicate<String> apagadaAMano = id -> false;

    /** Las secciones que tienen su interruptor en la configuración (las demás están siempre activas). */
    private static final Map<String, Boolean> CON_INTERRUPTOR = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Si la sección existe y el servidor la tiene activa. El interruptor ({@code panel.<id>.activa}) lo define
     * {@link PanelConfig} en {@code miscelanea-server.toml}; una sección sin interruptor está siempre activa.
     */
    public static boolean activa(String id) {
        if (!SECCIONES.containsKey(id) || apagadaAMano.test(id)) return false;
        String clave = claveActiva(id);
        return !CON_INTERRUPTOR.computeIfAbsent(clave, c -> ConfigServidor.claves().contains(c)) || ConfigServidor.bool(clave);
    }
}
