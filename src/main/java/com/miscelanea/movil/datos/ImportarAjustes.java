package com.miscelanea.movil.datos;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.DatosGuardados;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.apps.Reloj;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Trae una sola vez, del móvil de antes ({@code data/miscelanea_movil.dat}), los ajustes de cada jugador: fondo, tono,
 * modo silencio y tonos por contacto (a Ajustes) y la alarma (al Reloj). El archivo viejo solo se lee: no se toca ni se
 * borra. Lo que un jugador ya hubiera cambiado en el móvil nuevo no se pisa. Al acabar queda la marca {@code importado}
 * en los datos del móvil nuevo ({@code cuando}, {@code perfiles}) y no se vuelve a hacer; si el archivo viejo no se
 * puede leer, también queda la marca (con {@code roto}) y se avisa en el registro.
 */
public final class ImportarAjustes {

    private ImportarAjustes() {}

    /** El archivo del móvil de antes de ese mundo. */
    public static Path archivoViejo(MinecraftServer servidor) {
        return DatosGuardados.archivo(servidor, "miscelanea_movil");
    }

    static void importar(MinecraftServer servidor, DatosMovil d) {
        importar(archivoViejo(servidor), d);
    }

    /**
     * Hace la importación desde ese archivo, si no está hecha ya.
     *
     * @return cuántos perfiles se han traído (-1 si ya estaba hecha)
     */
    public static int importar(Path archivo, DatosMovil d) {
        if (d.importado != null) return -1;
        CompoundTag marca = new CompoundTag();
        marca.putLong("cuando", System.currentTimeMillis());
        int n = 0;
        if (Files.isRegularFile(archivo)) {
            try {
                CompoundTag raiz = NbtIo.readCompressed(archivo.toFile());
                ListTag perfiles = raiz.getCompound("data").getList("perfiles", Tag.TAG_COMPOUND);
                for (int i = 0; i < perfiles.size(); i++)
                    if (traer(d, perfiles.getCompound(i))) n++;
            } catch (Exception e) {
                marca.putBoolean("roto", true);
                Miscelanea.LOGGER.error("[Móvil] No se han podido leer los ajustes del móvil de antes ({}): se empieza sin ellos", archivo, e);
            }
        }
        marca.putInt("perfiles", n);
        d.importado = marca;
        d.cambiado();
        if (n > 0) Miscelanea.LOGGER.info("[Móvil] Traídos los ajustes de {} jugadores del móvil de antes", n);
        return n;
    }

    /** Los ajustes de un perfil viejo, si el jugador aún no tiene nada en el móvil nuevo. @return si se ha traído algo */
    private static boolean traer(DatosMovil d, CompoundTag p) {
        if (!p.hasUUID("id")) return false;
        UUID id = p.getUUID("id");
        boolean algo = false;
        if (!d.tiene(id, Ajustes.APP.id())) {
            CompoundTag a = d.app(id, Ajustes.APP.id());
            int fondo = p.getInt("fondo"), tono = p.getInt("tono");
            if (fondo > 0 && fondo < Ajustes.FONDOS) a.putInt(Ajustes.FONDO, fondo);
            if (tono > 0 && tono < Ajustes.TONOS) a.putInt(Ajustes.TONO, tono);
            if (p.getBoolean("sil")) a.putBoolean(Ajustes.SILENCIO, true);
            CompoundTag suyos = new CompoundTag();
            ListTag ts = p.getList("tonos", Tag.TAG_COMPOUND);
            for (int j = 0; j < ts.size() && suyos.size() < Ajustes.MAX_TONOS_CONTACTO; j++) {
                CompoundTag t = ts.getCompound(j);
                int cual = t.getByte("t");
                if (t.hasUUID("u") && cual >= 0 && cual < Ajustes.TONOS) suyos.putInt(t.getUUID("u").toString(), cual);
            }
            if (!suyos.isEmpty()) a.put(Ajustes.TONOS_CONTACTO, suyos);
            algo = !a.isEmpty();
        }
        if (!d.tiene(id, Reloj.APP.id()) && p.contains("alarma")) {
            int alarma = p.getInt("alarma");
            if (alarma >= 0 && alarma < 1440) {
                d.app(id, Reloj.APP.id()).putInt(Reloj.ALARMA, alarma);
                algo = true;
            }
        }
        return algo;
    }
}
