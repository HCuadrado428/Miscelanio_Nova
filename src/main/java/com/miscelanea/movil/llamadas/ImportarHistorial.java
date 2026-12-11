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
import java.util.function.BiFunction;

/**
 * Trae una sola vez el registro de llamadas del móvil de antes ({@code perfiles[].llamadas} de
 * {@code data/miscelanea_movil.dat}) al historial de la app Teléfono. El archivo viejo solo se lee. A quien ya tiene
 * historial en el móvil nuevo no se le toca. Las llamadas de antes no cuentan como perdidas sin ver. Las de un número
 * oculto se traen sin a quién (no se pueden devolver), con el nombre «?».
 *
 * <p>La marca {@code general.llamadas.importado} en los datos del móvil nuevo ({@code cuando}, {@code perfiles}) solo se
 * pone cuando el archivo se ha leído entero y se ha traído lo de todos. Si no se puede leer, o el registro de alguno
 * falla, no hay marca: queda apuntado el intento ({@code general.llamadas.importando}: {@code intentos},
 * {@code proximo}, {@code perfiles}) y se vuelve a probar pasado {@link #ESPERA_MS}, hasta {@link #INTENTOS} veces;
 * entonces se deja, con la marca y {@code roto}. Cada jugador es todo o nada: su historial se arma entero antes de
 * guardarlo, así que si el suyo falla a medias no le queda nada y el reintento lo vuelve a traer (a los que ya lo tienen
 * no se les toca).
 */
public final class ImportarHistorial {

    private ImportarHistorial() {}

    /** Cuántas veces se intenta traer el registro de antes, y cuánto se espera entre un intento y el siguiente. */
    public static final int INTENTOS = 3;
    public static final long ESPERA_MS = 60_000L;
    /** Lo que devuelve {@link #importar} si ya estaba hecha, y si no se ha podido (aún) y se volverá a intentar. */
    public static final int YA_HECHA = -1, PENDIENTE = -2;

    /** El UUID con el que el móvil de antes apuntaba las llamadas de número oculto. */
    private static final UUID OCULTO = new UUID(0, 0);
    /** Los tipos del registro de antes: saliente, entrante, perdida y sin respuesta (hecha que nadie cogió). */
    private static final int[] TIPO_NUEVO = {Llamadas.HECHA, Llamadas.RECIBIDA, Llamadas.PERDIDA, Llamadas.HECHA};

    /**
     * Cómo se pasa el registro de un perfil de antes al historial nuevo (los nombres, por id). Solo se cambia en las
     * pruebas, para ver qué pasa si el de uno falla.
     */
    public static BiFunction<CompoundTag, Map<UUID, String>, ListTag> conversor = ImportarHistorial::convertir;

    /** Si ya está hecha en esos datos. */
    public static boolean hecha(DatosMovil d) {
        return d.general(Llamadas.APP.id()).contains("importado");
    }

    public static void importar(MinecraftServer servidor, DatosMovil d) {
        importar(ImportarAjustes.archivoViejo(servidor), d);
    }

    /**
     * Hace la importación desde ese archivo, si no está hecha ya y no toca esperar para volver a intentarlo.
     *
     * @return a cuántos jugadores se les ha traído el historial; {@link #YA_HECHA} si ya estaba hecha; {@link #PENDIENTE}
     *         si no se ha podido leer todo y se volverá a intentar
     */
    public static int importar(Path archivo, DatosMovil d) {
        if (hecha(d)) return YA_HECHA;
        CompoundTag general = d.general(Llamadas.APP.id());
        long ahora = Llamadas.reloj.getAsLong();
        CompoundTag pendiente = general.getCompound("importando");
        int intentos = pendiente.getInt("intentos");
        long falta = pendiente.getLong("proximo") - ahora;
        // (si el reloj ha ido hacia atrás y faltaría más que la espera entera, se intenta ya)
        if (intentos > 0 && falta > 0 && falta <= ESPERA_MS) return PENDIENTE;

        int n = 0, fallan = 0;
        boolean leido = true;
        if (Files.isRegularFile(archivo)) {
            ListTag perfiles = null;
            try {
                perfiles = NbtIo.readCompressed(archivo.toFile()).getCompound("data").getList("perfiles", Tag.TAG_COMPOUND);
            } catch (Exception e) {
                leido = false;
                Miscelanea.LOGGER.error("[Móvil] No se ha podido leer el registro de llamadas del móvil de antes ({}), intento {} de {}",
                        archivo, intentos + 1, INTENTOS, e);
            }
            if (perfiles != null) {
                Map<UUID, String> nombres = new HashMap<>();
                for (int i = 0; i < perfiles.size(); i++) {
                    CompoundTag p = perfiles.getCompound(i);
                    if (p.hasUUID("id")) nombres.put(p.getUUID("id"), p.getString("n"));
                }
                for (int i = 0; i < perfiles.size(); i++) {
                    CompoundTag p = perfiles.getCompound(i);
                    try {
                        if (traer(d, p, nombres)) n++;
                    } catch (RuntimeException e) {
                        // el suyo no se ha guardado (se arma entero antes): los demás siguen y el suyo se reintenta
                        fallan++;
                        Miscelanea.LOGGER.error("[Móvil] No se ha podido traer el registro de llamadas de {} del móvil de antes, intento {} de {}",
                                p.hasUUID("id") ? p.getUUID("id") : "?", intentos + 1, INTENTOS, e);
                    }
                }
            }
        }
        int traidos = pendiente.getInt("perfiles") + n;
        if (n > 0) Miscelanea.LOGGER.info("[Móvil] Traído el registro de llamadas de {} jugadores del móvil de antes", n);
        boolean entero = leido && fallan == 0;
        if (!entero && intentos + 1 < INTENTOS) {
            CompoundTag apunte = new CompoundTag();
            apunte.putInt("intentos", intentos + 1);
            apunte.putLong("proximo", ahora + ESPERA_MS);
            apunte.putInt("perfiles", traidos);
            general.put("importando", apunte);
            d.cambiado();
            return PENDIENTE;
        }
        CompoundTag marca = new CompoundTag();
        marca.putLong("cuando", System.currentTimeMillis());
        marca.putInt("perfiles", traidos);
        if (!entero) {
            marca.putBoolean("roto", true);
            Miscelanea.LOGGER.error("[Móvil] El registro de llamadas del móvil de antes ({}) no se ha podido traer entero en {} intentos: se deja así",
                    archivo, INTENTOS);
        }
        general.remove("importando");
        general.put("importado", marca);
        d.cambiado();
        return n;
    }

    /** El registro de un perfil viejo, si el jugador aún no tiene historial nuevo. @return si se ha traído algo */
    private static boolean traer(DatosMovil d, CompoundTag p, Map<UUID, String> nombres) {
        if (!p.hasUUID("id")) return false;
        UUID id = p.getUUID("id");
        String app = Llamadas.APP.id();
        if (p.getList("llamadas", Tag.TAG_COMPOUND).isEmpty() || (d.tiene(id, app) && !d.app(id, app).getList("h", Tag.TAG_COMPOUND).isEmpty()))
            return false;
        // todo o nada: primero se arma entero (si falla, a él no se le ha tocado nada) y solo entonces se guarda
        ListTag h = conversor.apply(p, nombres);
        if (h == null || h.isEmpty()) return false;
        d.app(id, app).put("h", h);
        return true;
    }

    /** Las llamadas de un perfil de antes, como van en el historial nuevo (las que valen, como mucho {@link Llamadas#HISTORIAL_MAX}). */
    private static ListTag convertir(CompoundTag p, Map<UUID, String> nombres) {
        ListTag viejas = p.getList("llamadas", Tag.TAG_COMPOUND);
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
        return h;
    }
}
