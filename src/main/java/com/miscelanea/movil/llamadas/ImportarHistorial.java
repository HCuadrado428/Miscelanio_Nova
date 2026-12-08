package com.miscelanea.movil.llamadas;

import com.miscelanea.Miscelanea;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.datos.ImportarAjustes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Trae una sola vez el registro de llamadas del móvil de antes ({@code perfiles[].llamadas} de
 * {@code data/miscelanea_movil.dat}) al historial de la app Teléfono. El archivo viejo solo se lee. A quien ya tiene
 * historial en el móvil nuevo no se le toca. Las llamadas de antes no cuentan como perdidas sin ver. Las de un número
 * oculto se traen sin a quién (no se pueden devolver), con el nombre «?». Al acabar queda la marca
 * {@code general.llamadas.importado} en los datos del móvil nuevo ({@code cuando}, {@code perfiles} y, si el archivo
 * viejo no se pudo leer, {@code roto}).
 */
public final class ImportarHistorial {

    private ImportarHistorial() {}

    /** El UUID con el que el móvil de antes apuntaba las llamadas de número oculto. */
    private static final UUID OCULTO = new UUID(0, 0);
    /** Los tipos del registro de antes: saliente, entrante, perdida y sin respuesta (hecha que nadie cogió). */
    private static final int[] TIPO_NUEVO = {Llamadas.HECHA, Llamadas.RECIBIDA, Llamadas.PERDIDA, Llamadas.HECHA};

    /** Si ya está hecha en esos datos. */
    public static boolean hecha(DatosMovil d) {
        return d.general(Llamadas.APP.id()).contains("importado");
    }

    public static void importar(MinecraftServer servidor, DatosMovil d) {
        importar(ImportarAjustes.archivoViejo(servidor), d);
    }

    /**
     * Hace la importación desde ese archivo, si no está hecha ya.
     *
     * @return a cuántos jugadores se les ha traído el historial (-1 si ya estaba hecha)
     */
    public static int importar(Path archivo, DatosMovil d) {
        if (hecha(d)) return -1;
        CompoundTag marca = new CompoundTag();
        marca.putLong("cuando", System.currentTimeMillis());
        int n = 0;
        if (Files.isRegularFile(archivo)) {
            try {
                ListTag perfiles = NbtIo.readCompressed(archivo.toFile()).getCompound("data").getList("perfiles", Tag.TAG_COMPOUND);
                Map<UUID, String> nombres = new HashMap<>();
                for (int i = 0; i < perfiles.size(); i++) {
                    CompoundTag p = perfiles.getCompound(i);
                    if (p.hasUUID("id")) nombres.put(p.getUUID("id"), p.getString("n"));
                }
                for (int i = 0; i < perfiles.size(); i++)
                    if (traer(d, perfiles.getCompound(i), nombres)) n++;
            } catch (Exception e) {
                marca.putBoolean("roto", true);
                Miscelanea.LOGGER.error("[Móvil] No se ha podido leer el registro de llamadas del móvil de antes ({}): se empieza sin él", archivo, e);
            }
        }
        marca.putInt("perfiles", n);
        d.general(Llamadas.APP.id()).put("importado", marca);
        d.cambiado();
        if (n > 0) Miscelanea.LOGGER.info("[Móvil] Traído el registro de llamadas de {} jugadores del móvil de antes", n);
        return n;
    }

    /** El registro de un perfil viejo, si el jugador aún no tiene historial nuevo. @return si se ha traído algo */
    private static boolean traer(DatosMovil d, CompoundTag p, Map<UUID, String> nombres) {
        if (!p.hasUUID("id")) return false;
        UUID id = p.getUUID("id");
        ListTag viejas = p.getList("llamadas", Tag.TAG_COMPOUND);
        if (viejas.isEmpty() || (d.tiene(id, Llamadas.APP.id()) && !d.app(id, Llamadas.APP.id()).getList("h", Tag.TAG_COMPOUND).isEmpty()))
            return false;
        ListTag h = new ListTag();
        for (int i = 0; i < viejas.size() && h.size() < Llamadas.HISTORIAL_MAX; i++) {
            CompoundTag x = viejas.getCompound(i);
            int k = x.getByte("k");
            if (!x.hasUUID("o") || k < 0 || k >= TIPO_NUEVO.length) continue;
            UUID otro = x.getUUID("o");
            CompoundTag e = new CompoundTag();
            boolean oculto = otro.equals(OCULTO);
            if (!oculto) e.putUUID("o", otro);
            String nombre = oculto ? "?" : nombres.getOrDefault(otro, "?");
            e.putInt("g", -1);
            e.putString("n", nombre.isEmpty() ? "?" : nombre);
            e.putByte("t", (byte) TIPO_NUEVO[k]);
            e.putBoolean("v", x.getBoolean("v"));
            e.putLong("c", Math.max(0, x.getLong("t")));
            e.putLong("d", Math.max(0, Math.min(86_400, x.getInt("d"))) * 1000L);
            h.add(e);
        }
        if (h.isEmpty()) return false;
        d.app(id, Llamadas.APP.id()).put("h", h);
        return true;
    }
}
