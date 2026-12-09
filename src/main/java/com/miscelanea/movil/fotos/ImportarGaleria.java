package com.miscelanea.movil.fotos;

import com.miscelanea.Miscelanea;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Trae una sola vez las fotos de la galería del móvil de antes a la galería nueva, por el mismo camino que una foto
 * subida ({@link Fotos#importar}: se valida, se vuelve a comprimir, se le hace su miniatura y recibe un id nuevo al azar),
 * con los topes de siempre: lo que no cabe se salta y se apunta en el registro. Los vídeos viejos ({@code .mvd}) no se
 * traen (otro formato, con su sonido aparte): se quedan en el disco.
 *
 * <p><b>De dónde.</b> El índice viejo está en {@code data/miscelanea_movil.dat} ({@code perfiles[].fotos[]}: {@code id},
 * {@code t} y {@code ms}, que es 0 en las fotos) y cada foto en {@code miscelanea_movil/fotos/<uuid>/<id>.jpg}. Solo se
 * leen: nunca se escribe ni se borra nada viejo.
 *
 * <p><b>Una sola vez.</b> La marca va en el índice nuevo ({@link DatosFotos#importado}): {@code empezada}, las que ya se
 * han mirado ({@code hechas}, {@code <uuid>/<id>}: traídas o que no valían, para no mirarlas dos veces si el servidor se
 * para a medias) y, al acabar, {@code acabada}, {@code fotos}, {@code saltadas} y los topes que había ({@code topes}). Si
 * el archivo viejo no está, se marca como acabada sin más; si está roto, no se toca nada y se avisa.
 *
 * <p><b>Lo que no cabía.</b> Las que se saltan por los topes (las fotos de su dueño, lo que ocupan entre todas o lo que
 * mide cada una) no van a {@code hechas} sino aparte, a {@code porTope}: si un admin sube alguno de esos topes, en el
 * siguiente arranque se vuelven a intentar (solo esas).
 */
public final class ImportarGaleria {

    private ImportarGaleria() {}

    /** Una foto vieja por traer. */
    public record Vieja(UUID dueno, int id, long cuando, Path archivo) {
        String clave() {
            return dueno + "/" + id;
        }
    }

    /** El archivo del índice viejo y la carpeta de sus fotos. */
    public static Path indiceViejo(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).resolve("data").resolve("miscelanea_movil.dat");
    }

    public static Path carpetaVieja(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).resolve("miscelanea_movil").resolve("fotos");
    }

    /** Si hay que importar y no se está haciendo ya, empieza (en tandas: una foto detrás de otra). */
    public static void importar(MinecraftServer s) {
        importar(s, indiceViejo(s), carpetaVieja(s));
    }

    /** Lo mismo, con el índice y la carpeta viejos que se digan (las pruebas usan unos de mentira). */
    public static void importar(MinecraftServer s, Path indice, Path carpeta) {
        DatosFotos d = DatosFotos.de(s);
        CompoundTag marca = d.importado();
        // acabada: solo se vuelve a mirar lo que no cabía, y solo si desde entonces han subido los topes
        if (marca != null && marca.getBoolean("acabada")
                && (marca.getList("porTope", Tag.TAG_STRING).isEmpty() || !topesSubidos(marca.getCompound("topes")))) return;
        if (DatosFotos.leidoRoto(s)) {
            // con el índice nuevo roto no se mete nada en él (se volvería a importar todo al arreglarlo)
            Miscelanea.LOGGER.warn("[Fotos] El índice de las fotos está roto: no se importa la galería de antes");
            return;
        }
        List<Vieja> viejas;
        try {
            viejas = leerIndice(indice, carpeta);
        } catch (IOException e) {
            Miscelanea.LOGGER.warn("[Fotos] La galería del móvil de antes no se ha podido leer ({}): no se importa nada", e.toString());
            return;
        }
        CompoundTag m = marca == null ? new CompoundTag() : marca.copy();
        if (!m.contains("empezada")) m.putLong("empezada", Fotos.ahora.getAsLong());
        m.putBoolean("acabada", false);
        Set<String> hechas = new HashSet<>();
        for (Tag t : m.getList("hechas", Tag.TAG_STRING)) hechas.add(t.getAsString());
        Deque<Vieja> cola = new ArrayDeque<>();
        for (Vieja v : viejas)
            if (!hechas.contains(v.clave())) cola.add(v);
        d.ponerImportado(m);
        if (cola.isEmpty()) {
            acabar(s);
            return;
        }
        Miscelanea.LOGGER.info("[Fotos] Importando {} fotos de la galería del móvil de antes", cola.size());
        siguiente(s, cola, new int[2]);
    }

    /** Lee el índice viejo: las fotos (no los vídeos) de cada perfil, con su archivo. Sin archivo: ninguna. */
    public static List<Vieja> leerIndice(Path indice, Path carpeta) throws IOException {
        List<Vieja> l = new ArrayList<>();
        if (!Files.exists(indice)) return l;
        CompoundTag raiz = NbtIo.readCompressed(indice.toFile());
        CompoundTag datos = raiz.getCompound("data");
        ListTag perfiles = datos.getList("perfiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < perfiles.size(); i++) {
            CompoundTag p = perfiles.getCompound(i);
            if (!p.hasUUID("id")) continue;
            UUID dueno = p.getUUID("id");
            ListTag fotos = p.getList("fotos", Tag.TAG_COMPOUND);
            for (int k = 0; k < fotos.size(); k++) {
                CompoundTag f = fotos.getCompound(k);
                if (f.getInt("ms") > 0) continue;
                int id = f.getInt("id");
                l.add(new Vieja(dueno, id, f.getLong("t"), carpeta.resolve(dueno.toString()).resolve(id + ".jpg")));
            }
        }
        return l;
    }

    /** Trae la siguiente de la cola y, al acabar, la de después (cuenta en {@code n}: traídas y saltadas). */
    private static void siguiente(MinecraftServer s, Deque<Vieja> cola, int[] n) {
        Vieja v = cola.poll();
        if (v == null) {
            Miscelanea.LOGGER.info("[Fotos] Galería de antes importada: {} fotos traídas y {} saltadas", n[0], n[1]);
            acabar(s);
            return;
        }
        int maxBytes = Fotos.maxBytes();
        Fotos.disco.execute(() -> {
            byte[] datos;
            boolean grande = false;
            try {
                if (!Files.isRegularFile(v.archivo())) datos = null;
                else if (Files.size(v.archivo()) > maxBytes) {
                    datos = null;
                    grande = true;
                } else datos = Files.readAllBytes(v.archivo());
            } catch (IOException e) {
                datos = null;
            }
            byte[] leidos = datos;
            boolean porGrande = grande;
            Fotos.alHilo(s, () -> {
                if (s.isStopped()) return;
                if (leidos == null) {
                    if (porGrande) porTope(s, v, n, "mide más de lo que admite movil.fotos.max_kb");
                    else saltada(s, v, n, "no se puede leer");
                    siguiente(s, cola, n);
                    return;
                }
                long cuando = v.cuando() > 0 ? v.cuando() : Fotos.ahora.getAsLong();
                Fotos.importar(s, v.dueno(), leidos, cuando, true, (f, motivo) -> {
                    if (f != null) {
                        n[0]++;
                        hecha(s, v, false);
                    } else if (Fotos.LLENO.equals(motivo)) porTope(s, v, n, "no cabe (topes de las fotos)");
                    else saltada(s, v, n, "no vale");
                    siguiente(s, cola, n);
                });
            });
        });
    }

    private static void saltada(MinecraftServer s, Vieja v, int[] n, String porQue) {
        n[1]++;
        Miscelanea.LOGGER.info("[Fotos] Foto {} de {} de la galería de antes no importada: {}", v.id(), v.dueno(), porQue);
        hecha(s, v, true);
    }

    /** No cabía por los topes: se apunta aparte (no en {@code hechas}) para volver a intentarlo si suben. */
    private static void porTope(MinecraftServer s, Vieja v, int[] n, String porQue) {
        n[1]++;
        Miscelanea.LOGGER.info("[Fotos] Foto {} de {} de la galería de antes no importada: {} (se volverá a intentar si se suben los topes)",
                v.id(), v.dueno(), porQue);
        DatosFotos d = DatosFotos.de(s);
        CompoundTag m = d.importado() == null ? new CompoundTag() : d.importado().copy();
        ListTag l = m.getList("porTope", Tag.TAG_STRING);
        if (!l.contains(StringTag.valueOf(v.clave()))) l.add(StringTag.valueOf(v.clave()));
        m.put("porTope", l);
        d.ponerImportado(m);
    }

    /** Apunta en la marca que esa ya se ha mirado (traída o saltada porque no vale); ya no está pendiente por los topes. */
    private static void hecha(MinecraftServer s, Vieja v, boolean saltada) {
        DatosFotos d = DatosFotos.de(s);
        CompoundTag m = d.importado() == null ? new CompoundTag() : d.importado().copy();
        if (saltada) m.putInt("saltadas", m.getInt("saltadas") + 1);
        ListTag l = m.getList("hechas", Tag.TAG_STRING);
        l.add(StringTag.valueOf(v.clave()));
        m.put("hechas", l);
        ListTag pendientes = m.getList("porTope", Tag.TAG_STRING);
        pendientes.remove(StringTag.valueOf(v.clave()));
        if (pendientes.isEmpty()) m.remove("porTope");
        else m.put("porTope", pendientes);
        d.ponerImportado(m);
    }

    /** Los topes de las fotos ahora mismo (lo que se apunta al acabar). */
    private static CompoundTag topes() {
        CompoundTag t = new CompoundTag();
        t.putInt("fotos", Fotos.porJugador());
        t.putLong("total", Fotos.maxTotal());
        t.putInt("bytes", Fotos.maxBytes());
        return t;
    }

    /** Si alguno de los topes es ahora mayor que los apuntados (sin apuntar: sí). */
    static boolean topesSubidos(CompoundTag antes) {
        if (antes == null || antes.isEmpty()) return true;
        return Fotos.porJugador() > antes.getInt("fotos") || Fotos.maxTotal() > antes.getLong("total") || Fotos.maxBytes() > antes.getInt("bytes");
    }

    private static void acabar(MinecraftServer s) {
        DatosFotos d = DatosFotos.de(s);
        CompoundTag m = d.importado() == null ? new CompoundTag() : d.importado().copy();
        m.putBoolean("acabada", true);
        m.put("topes", topes());
        m.putLong("cuando", Fotos.ahora.getAsLong());
        m.putInt("fotos", m.getList("hechas", Tag.TAG_STRING).size() - m.getInt("saltadas"));
        d.ponerImportado(m);
    }
}
