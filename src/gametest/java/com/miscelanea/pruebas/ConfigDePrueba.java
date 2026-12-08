package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import net.minecraftforge.common.ForgeConfigSpec;

import java.lang.reflect.Field;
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

    /**
     * Pone esa clave a ese valor (escrito como en el archivo: {@code "true"}, {@code "60"}, un texto).
     *
     * @return si se ha puesto: false si la clave no existe o el valor no vale para ella (fuera de su rango, un texto
     * con saltos de línea o demasiado largo...)
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean fijar(String clave, String texto) {
        ForgeConfigSpec.ConfigValue v = claves().get(clave);
        if (v == null) return false;
        Object valor;
        if (v instanceof ForgeConfigSpec.BooleanValue) {
            if (!texto.equals("true") && !texto.equals("false")) return false;
            valor = Boolean.parseBoolean(texto);
        } else if (v instanceof ForgeConfigSpec.IntValue) {
            try {
                valor = Integer.parseInt(texto.strip());
            } catch (NumberFormatException e) {
                return false;
            }
        } else valor = texto;
        Object raw = ConfigServidor.SPEC.getRaw((java.util.List<String>) v.getPath());
        if (!(raw instanceof ForgeConfigSpec.ValueSpec spec) || !spec.test(valor)) return false;
        poner(v, valor);
        return true;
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
