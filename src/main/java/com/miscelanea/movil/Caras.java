package com.miscelanea.movil;

import com.miscelanea.Miscelanea;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Las caras de Customizable Player Models en el móvil (de Miscelánea, rehecho con la base de Nova 3). El juego de cada
 * jugador con un modelo de CPM dibuja la cabeza de SU modelo de frente en una imagen PNG de 64×64 y la sube
 * ({@code caras/subir}); el servidor la guarda en {@code miscelanea_movil/caras/<uuid>.png} y se la da a quien la pida
 * ({@code caras/pedir}), una a una y solo cuando hace falta dibujarla: nunca se mandan todas al entrar, y solo de gente
 * de su agenda o de sus chats ({@link #puedeVer}). Quien no tiene modelo no sube nada, y el móvil dibuja la cabeza de su
 * piel.
 *
 * <p>Lo que sube un cliente se mira: que sea un PNG de verdad (la cabecera y el tamaño, 64×64), que no pase de
 * {@link #MAX} bytes y como mucho un intento cada {@link #ESPERA_TICS} tics por jugador (valga o no).
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class Caras {

    private Caras() {}

    public static final String GRUPO = "caras";
    /** Tamaño máximo del PNG (64×64 con transparencia suele quedarse en 3-8 KB) y el lado de la imagen. */
    public static final int MAX = 24_000, LADO = 64;
    /** Cada cuántos tics, como mucho, se acepta una cara nueva de un jugador. */
    public static final int ESPERA_TICS = 200;
    /** Cuántas caras se piden como mucho de una vez. */
    public static final int MAX_PEDIDAS = 16;

    /** Las que se han leído del disco o han llegado en este arranque (null: no hay cara para ese jugador). */
    private static final Map<UUID, byte[]> CARAS = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, byte[]> e) {
            return size() > 512;
        }
    };
    private static final Map<UUID, Long> ULTIMA = new HashMap<>();
    private static MinecraftServer servidorDe;

    public static void registrar() {
        MovilRed.alRecibir(GRUPO, "subir", (j, b) -> subir(j, b.readByteArray(MAX + 16)));
        MovilRed.alRecibir(GRUPO, "pedir", (j, b) -> {
            int n = b.readVarInt();
            if (n < 0 || n > MAX_PEDIDAS) return;
            for (int i = 0; i < n; i++) {
                UUID quien = b.readUUID();
                // de quien no puede ver, la respuesta de siempre de «no tiene cara»: así no se sabe nada más
                if (puedeVer(j, quien)) enviar(j, quien);
                else enviarVacia(j, quien);
            }
        });
    }

    @SubscribeEvent
    public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
        ULTIMA.remove(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        CARAS.clear();
        ULTIMA.clear();
        servidorDe = null;
    }

    private static Path carpeta(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).resolve("miscelanea_movil").resolve("caras");
    }

    /** Si esos bytes son un PNG de {@link #LADO}×{@link #LADO} que no pasa del tope. */
    public static boolean valida(byte[] b) {
        if (b == null || b.length < 33 || b.length > MAX) return false;
        if ((b[0] & 0xFF) != 0x89 || b[1] != 'P' || b[2] != 'N' || b[3] != 'G' || b[12] != 'I' || b[13] != 'H' || b[14] != 'D' || b[15] != 'R')
            return false;
        return entero(b, 16) == LADO && entero(b, 20) == LADO;
    }

    private static int entero(byte[] b, int i) {
        return ((b[i] & 0xFF) << 24) | ((b[i + 1] & 0xFF) << 16) | ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
    }

    /** La cara de ese jugador (del disco la primera vez), o null si no tiene. */
    public static byte[] de(MinecraftServer s, UUID quien) {
        if (servidorDe != s) {
            CARAS.clear();
            servidorDe = s;
        }
        if (CARAS.containsKey(quien)) return CARAS.get(quien);
        byte[] b = null;
        Path f = carpeta(s).resolve(quien + ".png");
        try {
            if (Files.isRegularFile(f) && Files.size(f) <= MAX) {
                b = Files.readAllBytes(f);
                if (!valida(b)) b = null;
            }
        } catch (IOException e) {
            b = null;
        }
        CARAS.put(quien, b);
        return b;
    }

    /**
     * Un jugador sube la cara de su modelo. @return si se ha guardado (no: no es válida, ha subido otra hace nada o es
     * igual a la que había)
     */
    public static boolean subir(ServerPlayer j, byte[] b) {
        // cada intento cuenta, valga o no: un cliente trucado no puede tener al servidor mirando imágenes sin parar
        long ahora = j.server.getTickCount();
        Long ultima = ULTIMA.get(j.getUUID());
        if (ultima != null && ahora - ultima < ESPERA_TICS) return false;
        ULTIMA.put(j.getUUID(), ahora);
        if (!valida(b)) return false;
        if (Arrays.equals(de(j.server, j.getUUID()), b)) return false;
        CARAS.put(j.getUUID(), b);
        try {
            Path dir = carpeta(j.server);
            Files.createDirectories(dir);
            Path tmp = dir.resolve(j.getUUID() + ".png.tmp");
            Files.write(tmp, b);
            com.miscelanea.base.ArchivoSeguro.mover(tmp, dir.resolve(j.getUUID() + ".png"));
        } catch (IOException e) {
            Miscelanea.LOGGER.warn("[Móvil] No se ha podido guardar la cara de {}", j.getGameProfile().getName(), e);
        }
        return true;
    }

    /**
     * Si ese jugador puede ver la cara de esa persona: es él mismo, sale en su agenda (lleva móvil o lo llevaba al salir;
     * de quien está en vanish cuenta lo que llevaba la última vez que se le vio) o están juntos en algún chat.
     */
    public static boolean puedeVer(ServerPlayer j, UUID quien) {
        if (quien == null) return false;
        if (quien.equals(j.getUUID())) return true;
        com.miscelanea.movil.chats.DatosChats d = com.miscelanea.movil.chats.DatosChats.de(j.server);
        if (d.persona(quien) != null && com.miscelanea.movil.chats.Agenda.conMovil(j.server, quien)) return true;
        for (com.miscelanea.movil.chats.Chat c : d.de(j.getUUID())) if (c.es(quien)) return true;
        return false;
    }

    private static void enviarVacia(ServerPlayer j, UUID quien) {
        MovilRed.enviar(j, GRUPO, "cara", x -> {
            x.writeUUID(quien);
            x.writeByteArray(new byte[0]);
        });
    }

    /** Manda a ese jugador la cara de alguien (vacía si no tiene: así su móvil dibuja la cabeza de la piel). */
    public static void enviar(ServerPlayer j, UUID quien) {
        byte[] b = de(j.server, quien);
        MovilRed.enviar(j, GRUPO, "cara", x -> {
            x.writeUUID(quien);
            x.writeByteArray(b == null ? new byte[0] : b);
        });
    }
}
