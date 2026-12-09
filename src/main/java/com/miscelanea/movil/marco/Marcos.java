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
 * viejos: número viejo → id nuevo) para no traerlo dos veces. El archivo viejo no se toca.
 */
public final class Marcos {

    private Marcos() {}

    /** El canal de los marcos: lo puede usar cualquiera (los marcos se ven sin móvil). */
    public static final Canal CANAL = Canal.crear("marco");
    /** Hasta dónde se puede pedir la foto de un marco. */
    public static final double DISTANCIA = 96.0D;
    /** El «dueño» de las fotos que venían de los marcos de antes. */
    public static final UUID DUENO_VIEJOS = UUID.nameUUIDFromBytes("miscelanea:marcos_viejos".getBytes(StandardCharsets.UTF_8));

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
                    Miscelanea.LOGGER.info("[Marcos] La foto vieja {} de un marco no está: el marco se queda vacío", n);
                    return;
                }
                Fotos.importar(s, DUENO_VIEJOS, leidos, Fotos.ahora.getAsLong(), false, f -> {
                    TRAYENDO.remove(n);
                    if (f == null) {
                        Miscelanea.LOGGER.info("[Marcos] La foto vieja {} de un marco no se ha podido traer", n);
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

    /** Se olvida de lo que se estaba trayendo (al parar el servidor y en las pruebas). */
    public static void reiniciar() {
        TRAYENDO.clear();
    }
}
