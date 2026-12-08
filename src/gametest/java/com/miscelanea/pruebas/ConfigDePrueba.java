package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cambiar una clave suelta de {@code miscelanea-server.toml} en mitad de una prueba, con el valor escrito como en el
 * archivo ({@code "true"}, {@code "60"}, un texto). Es una capa fina sobre {@link ConfigServidor#fijar}: el valor solo
 * cambia en memoria (nunca se escribe en el archivo) y {@link #restaurar} deja que vuelva a mandar el archivo.
 */
public final class ConfigDePrueba {

    private ConfigDePrueba() {}

    /** Lo que valía cada clave antes de que una prueba la cambiara por primera vez (para {@link #restaurar}). */
    private static final Map<String, String> ORIGINALES = new LinkedHashMap<>();

    /** Lo que vale ahora esa clave, escrito como en el archivo, o null si no existe. */
    public static String valor(String clave) {
        if (!ConfigServidor.claves().contains(clave)) return null;
        Object v = tipo(clave);
        if (v instanceof Boolean) return String.valueOf(ConfigServidor.bool(clave));
        if (v instanceof Integer) return String.valueOf(ConfigServidor.entero(clave));
        return ConfigServidor.texto(clave);
    }

    /**
     * Pone esa clave a ese valor (escrito como en el archivo).
     *
     * @return lo que valía antes (para dejarlo como estaba), o null si no se ha puesto: la clave no existe o el valor no
     * vale para ella (fuera de su rango, un texto con saltos de línea o demasiado largo...)
     */
    public static String fijar(String clave, String texto) {
        String antes = valor(clave);
        if (antes == null) return null;
        Object tipo = tipo(clave);
        Object valor;
        if (tipo instanceof Boolean) {
            if (!texto.equals("true") && !texto.equals("false")) return null;
            valor = Boolean.parseBoolean(texto);
        } else if (tipo instanceof Integer) {
            try {
                valor = Integer.parseInt(texto.strip());
            } catch (NumberFormatException e) {
                return null;
            }
        } else valor = texto;
        if (!ConfigServidor.fijar(clave, valor)) return null;
        ORIGINALES.putIfAbsent(clave, antes);
        return antes;
    }

    /** Deja todas las claves que han cambiado las pruebas como manda el archivo. */
    public static void restaurar() {
        for (String clave : ORIGINALES.keySet()) ConfigServidor.fijar(clave, null);
        ORIGINALES.clear();
    }

    /** Un valor de muestra del tipo de esa clave (el de fábrica). */
    private static Object tipo(String clave) {
        return ConfigServidor.deFabrica(clave);
    }
}
