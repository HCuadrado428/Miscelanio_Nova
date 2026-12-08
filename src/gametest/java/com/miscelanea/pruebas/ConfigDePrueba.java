package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import net.minecraftforge.common.ForgeConfigSpec;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cambiar una clave suelta de {@code miscelanea-server.toml} en mitad de una prueba (como {@code Config.SERVIDOR.fijar}
 * en Nova 3). Solo para las GameTests: el valor no se escribe en el archivo (solo cambia en memoria), y cada prueba deja
 * como estaba lo que toca.
 */
public final class ConfigDePrueba {

    private ConfigDePrueba() {}

    @SuppressWarnings("unchecked")
    private static Map<String, ForgeConfigSpec.ConfigValue<?>> claves() {
        try {
            Field f = ConfigServidor.class.getDeclaredField("CLAVES");
            f.setAccessible(true);
            return (Map<String, ForgeConfigSpec.ConfigValue<?>>) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no se llega a las claves de la configuración", e);
        }
    }

    /** Lo que valía cada clave antes de que una prueba la cambiara por primera vez (para {@link #restaurar}). */
    private static final Map<String, String> ORIGINALES = new LinkedHashMap<>();

    /** Lo que vale ahora esa clave, escrito como en el archivo, o null si no existe. */
    public static String valor(String clave) {
        ForgeConfigSpec.ConfigValue<?> v = claves().get(clave);
        return v == null ? null : String.valueOf(v.get());
    }

    /**
     * Pone esa clave a ese valor (escrito como en el archivo: {@code "true"}, {@code "60"}, un texto).
     *
     * @return lo que valía antes (para dejarlo como estaba), o null si no se ha puesto: la clave no existe o el valor no
     * vale para ella (fuera de su rango, un texto con saltos de línea o demasiado largo...)
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static String fijar(String clave, String texto) {
        ForgeConfigSpec.ConfigValue v = claves().get(clave);
        if (v == null) return null;
        Object valor;
        if (v instanceof ForgeConfigSpec.BooleanValue) {
            if (!texto.equals("true") && !texto.equals("false")) return null;
            valor = Boolean.parseBoolean(texto);
        } else if (v instanceof ForgeConfigSpec.IntValue) {
            try {
                valor = Integer.parseInt(texto.strip());
            } catch (NumberFormatException e) {
                return null;
            }
        } else valor = texto;
        Object raw = ConfigServidor.SPEC.getRaw((java.util.List<String>) v.getPath());
        if (!(raw instanceof ForgeConfigSpec.ValueSpec spec) || !spec.test(valor)) return null;
        String antes = String.valueOf(v.get());
        ORIGINALES.putIfAbsent(clave, antes);
        poner(v, valor);
        return antes;
    }

    /** Deja todas las claves que han cambiado las pruebas como estaban antes del primer cambio. */
    public static void restaurar() {
        for (Map.Entry<String, String> e : ORIGINALES.entrySet()) {
            ForgeConfigSpec.ConfigValue<?> v = claves().get(e.getKey());
            if (v == null) continue;
            Object valor = v instanceof ForgeConfigSpec.BooleanValue ? (Object) Boolean.parseBoolean(e.getValue())
                    : v instanceof ForgeConfigSpec.IntValue ? (Object) Integer.parseInt(e.getValue()) : e.getValue();
            poner(v, valor);
        }
        ORIGINALES.clear();
    }

    /**
     * Cambia el valor que lee el juego sin tocar el archivo. {@code ConfigValue.set} lo escribe en el disco, y Forge,
     * que vigila el archivo, lo vuelve a leer por su cuenta en otro hilo: con varios cambios seguidos se pisan (un valor
     * puesto vuelve al de antes, o el archivo se lee a medio escribir). Así solo cambia lo que hay en memoria.
     */
    static void poner(ForgeConfigSpec.ConfigValue<?> v, Object valor) {
        try {
            Field f = ForgeConfigSpec.ConfigValue.class.getDeclaredField("cachedValue");
            f.setAccessible(true);
            f.set(v, valor);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no se puede cambiar el valor en memoria de " + v.getPath(), e);
        }
    }
}
