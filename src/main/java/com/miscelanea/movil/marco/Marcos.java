package com.miscelanea.movil.marco;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.Canal;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.fotos.DatosFotos;
import com.miscelanea.movil.fotos.Fotos;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Los marcos de fotos con las fotos nuevas (lo de Miscelánea que Nova 3 no tiene).
 *
 * <p><b>Poner una foto.</b> Con el móvil en la mano, cada clic en el marco pasa a la siguiente foto de tu galería (no los
 * vídeos). El marco guarda su id ({@link MarcoFotoBlockEntity}). Si su dueño la borra de la galería, el marco se queda
 * vacío: no se hacen copias escondidas.
 *
 * <p><b>Verla.</b> Cualquiera, lleve o no móvil: el cliente pide la foto del marco que tiene delante por el canal
 * {@code marco} (acción {@code foto}, con la posición del marco) y el servidor solo la manda si en esa posición, en su
 * mundo y a menos de {@link #DISTANCIA} bloques, hay un marco que la enseña. Sale como una miniatura de la galería
 * ({@link Fotos#mandarSinMirar}).
 *
 * <p><b>Los marcos de antes.</b> Los que se colgaron con el móvil de antes enseñaban una copia
 * ({@code miscelanea_movil/adjuntos/<n>.jpg}): al cargarse cada uno, esa copia pasa una vez a la galería nueva por el
 * mismo camino que una foto subida (de un dueño que no es nadie, {@link #DUENO_VIEJOS}, así que no sale en ninguna
 * galería) y el marco la sigue enseñando. Lo traído se apunta en {@code miscelanea_movil_nova.dat} (general → marcos →
 * viejos: número viejo → id nuevo) para no traerlo dos veces. El archivo viejo no se toca. Si la copia vieja no está
 * (o no es una foto), se apunta como fallida ({@link #FALLIDA}) y ese marco se queda vacío sin volver a buscarla en cada
 * carga ni llenar el registro. Las fotos traídas así se borran solas cuando ya no las enseña ningún marco (se apunta qué
 * marcos las enseñan: general → marcos → usos: id → posiciones).
 */
public final class Marcos {

    private Marcos() {}

    /** El canal de los marcos: lo puede usar cualquiera (los marcos se ven sin móvil). */
    public static final Canal CANAL = Canal.crear("marco");
    /** Hasta dónde se puede pedir la foto de un marco. */
    public static final double DISTANCIA = 96.0D;
    /** El «dueño» de las fotos que venían de los marcos de antes. */
    public static final UUID DUENO_VIEJOS = UUID.nameUUIDFromBytes("miscelanea:marcos_viejos".getBytes(StandardCharsets.UTF_8));

    /** Lo que se apunta en {@code viejos} para una copia vieja que no se ha podido traer (no está o no vale). */
    public static final String FALLIDA = "-";

    /** Las copias viejas que se están trayendo ahora (para no traer dos veces la misma). */
    private static final Set<Integer> TRAYENDO = new HashSet<>();

    static {
        CANAL.puede = (j, grupo) -> grupo.equals("marco");
        CANAL.alRecibir("marco", "foto", (j, b) -> pedir(j, b.readBlockPos()));
    }

    /** Basta con llamarlo para que el canal quede listo (lo hace el registro del móvil). */
    public static void registrar() {}

    /** Lo que ha quedado puesto: qué número de la galería es y cuántas hay. */
    public record Puesta(int numero, int total) {}

    /** Las fotos (no los vídeos) de la galería de ese jugador, de la más vieja a la más nueva. */
    public static List<DatosFotos.Foto> galeria(ServerPlayer j) {
        List<DatosFotos.Foto> todas = DatosFotos.de(j.server).pagina(j.getUUID(), Long.MAX_VALUE, Integer.MAX_VALUE);
        List<DatosFotos.Foto> fotos = new ArrayList<>();
        for (int i = todas.size() - 1; i >= 0; i--)
            if (!todas.get(i).video()) fotos.add(todas.get(i));
        return fotos;
    }

    /** Pasa el marco a la foto siguiente (o anterior) de la galería de ese jugador. @return lo puesto, o null si no tiene fotos */
    public static Puesta siguiente(ServerPlayer j, MarcoFotoBlockEntity be, int paso) {
        List<DatosFotos.Foto> fotos = galeria(j);
        if (fotos.isEmpty()) return null;
        int i = Math.floorMod(be.indice() + paso, fotos.size());
        be.poner(fotos.get(i).id, i);
        return new Puesta(i + 1, fotos.size());
    }

    /** Alguien quiere ver la foto del marco que hay en esa posición. */
    public static void pedir(ServerPlayer j, BlockPos pos) {
        if (j.blockPosition().distSqr(pos) > DISTANCIA * DISTANCIA || !j.serverLevel().isLoaded(pos)) return;
        if (!(j.serverLevel().getBlockEntity(pos) instanceof MarcoFotoBlockEntity be) || be.id().isEmpty()) return;
        // una foto que ya no está en la galería (su dueño la ha borrado) no se enseña, aunque su archivo siga ahí
        if (DatosFotos.de(j.server).foto(be.id()) == null) return;
        Fotos.mandarSinMirar(j, be.id(), false);
    }

    private static CompoundTag viejos(MinecraftServer s) {
        CompoundTag marcos = DatosMovil.de(s).general("marcos");
        if (!marcos.contains("viejos", CompoundTag.TAG_COMPOUND)) marcos.put("viejos", new CompoundTag());
        return marcos.getCompound("viejos");
    }

    static Path copiaVieja(MinecraftServer s, int n) {
        return s.getWorldPath(LevelResource.ROOT).resolve("miscelanea_movil").resolve("adjuntos").resolve(n + ".jpg");
    }

    /** Un marco de antes se ha cargado: su copia pasa a la galería nueva (una vez) y el marco la enseña. Hilo del servidor. */
    public static void traerVieja(MarcoFotoBlockEntity be) {
        if (be.isRemoved() || !(be.getLevel() instanceof net.minecraft.server.level.ServerLevel sl) || !be.id().isEmpty() || be.vieja() < 0) return;
        MinecraftServer s = sl.getServer();
        int n = be.vieja();
        String ya = viejos(s).getString(Integer.toString(n));
        // ya se intentó y no estaba (o no valía): ni se vuelve a leer ni se vuelve a apuntar
        if (FALLIDA.equals(ya)) return;
        if (!ya.isEmpty() && DatosFotos.de(s).foto(ya) != null) {
            be.poner(ya, -1);
            return;
        }
        if (!TRAYENDO.add(n)) return;
        Path archivo = copiaVieja(s, n);
        Fotos.disco.execute(() -> {
            byte[] datos;
            try {
                datos = Files.isRegularFile(archivo) && Files.size(archivo) <= 2 * 1024 * 1024 ? Files.readAllBytes(archivo) : null;
            } catch (IOException e) {
                datos = null;
            }
            byte[] leidos = datos;
            s.execute(() -> {
                if (leidos == null) {
                    TRAYENDO.remove(n);
                    fallida(s, n, "no está");
                    return;
                }
                Fotos.importar(s, DUENO_VIEJOS, leidos, Fotos.ahora.getAsLong(), false, (f, motivo) -> {
                    TRAYENDO.remove(n);
                    if (f == null) {
                        // si no cabía, se volverá a intentar en otra carga; si no vale, ya no
                        if (Fotos.LLENO.equals(motivo)) Miscelanea.LOGGER.info("[Marcos] La foto vieja {} de un marco no cabe ahora en la galería", n);
                        else fallida(s, n, "no es una foto que valga");
                        return;
                    }
                    viejos(s).putString(Integer.toString(n), f.id);
                    DatosMovil.de(s).cambiado();
                    if (!be.isRemoved() && be.id().isEmpty()) be.poner(f.id, -1);
                    Miscelanea.LOGGER.info("[Marcos] La foto vieja {} de un marco ya está en la galería nueva ({})", n, f.id);
                });
            });
        });
    }

    /** Apunta que la copia vieja {@code n} no se ha podido traer (una sola vez en el registro). */
    private static void fallida(MinecraftServer s, int n, String porQue) {
        viejos(s).putString(Integer.toString(n), FALLIDA);
        DatosMovil.de(s).cambiado();
        Miscelanea.LOGGER.info("[Marcos] La foto vieja {} de un marco {}: el marco se queda vacío (no se vuelve a buscar)", n, porQue);
    }

    // ------------------------------------------------------------------ qué marcos enseñan las fotos traídas

    private static CompoundTag usos(MinecraftServer s) {
        CompoundTag marcos = DatosMovil.de(s).general("marcos");
        if (!marcos.contains("usos", CompoundTag.TAG_COMPOUND)) marcos.put("usos", new CompoundTag());
        return marcos.getCompound("usos");
    }

    private static String sitio(net.minecraft.server.level.ServerLevel l, BlockPos p) {
        return l.dimension().location() + "|" + p.getX() + "|" + p.getY() + "|" + p.getZ();
    }

    /** Si esa foto es de las traídas de los marcos de antes. */
    private static boolean traida(MinecraftServer s, String id) {
        if (id == null || id.isEmpty()) return false;
        DatosFotos.Foto f = DatosFotos.de(s).foto(id);
        return f != null && f.dueno.equals(DUENO_VIEJOS);
    }

    /**
     * El marco de ese sitio pasa de enseñar {@code antes} a enseñar {@code ahora} (cualquiera de los dos puede ser "").
     * Se apunta qué marcos enseñan cada foto traída de los marcos de antes, y la que ya no enseña ninguno se borra.
     * Lo llama el marco (en el servidor) al cambiar de foto y al quitarse.
     */
    public static void cambiaFoto(net.minecraft.server.level.ServerLevel l, BlockPos p, String antes, String ahora) {
        MinecraftServer s = l.getServer();
        if (antes != null && antes.equals(ahora)) return;
        String aqui = sitio(l, p);
        boolean cambio = false;
        if (traida(s, ahora)) {
            net.minecraft.nbt.ListTag lista = usos(s).getList(ahora, net.minecraft.nbt.Tag.TAG_STRING);
            net.minecraft.nbt.StringTag t = net.minecraft.nbt.StringTag.valueOf(aqui);
            if (!lista.contains(t)) lista.add(t);
            usos(s).put(ahora, lista);
            cambio = true;
        }
        if (antes != null && !antes.isEmpty() && usos(s).contains(antes)) {
            net.minecraft.nbt.ListTag lista = usos(s).getList(antes, net.minecraft.nbt.Tag.TAG_STRING);
            lista.remove(net.minecraft.nbt.StringTag.valueOf(aqui));
            cambio = true;
            if (lista.isEmpty()) {
                usos(s).remove(antes);
                if (traida(s, antes)) {
                    Fotos.borrarPorModeracion(s, antes);
                    Miscelanea.LOGGER.info("[Marcos] La foto {} (de un marco de antes) ya no la enseña ningún marco: borrada", antes);
                }
            } else usos(s).put(antes, lista);
        }
        if (cambio) DatosMovil.de(s).cambiado();
    }

    /** Cuántos marcos enseñan esa foto traída (para las pruebas). */
    public static int usos(MinecraftServer s, String id) {
        return usos(s).getList(id, net.minecraft.nbt.Tag.TAG_STRING).size();
    }

    /** Se olvida de lo que se estaba trayendo (al parar el servidor y en las pruebas). */
    public static void reiniciar() {
        TRAYENDO.clear();
    }
}
