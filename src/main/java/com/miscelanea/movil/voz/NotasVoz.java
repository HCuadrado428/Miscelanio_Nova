package com.miscelanea.movil.voz;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.chats.Mensaje;
import com.miscelanea.movil.fotos.Hilos;
import com.miscelanea.movil.red.Bajadas;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.movil.red.Subidas;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Las notas de voz de los chats (lo de Miscelánea que Nova 3 no tiene), encima de los chats nuevos: una nota es un
 * mensaje con un adjunto {@code tipo=voz} ({@code id}, {@code ms} y la forma de onda, {@code onda}: {@link #ONDA} barras).
 *
 * <p><b>Grabar.</b> El cliente graba el micro (con Simple Voice Chat, o directamente con OpenAL), lo comprime en Opus y lo
 * sube con {@link Subidas} (app {@code chats}, tipo {@code voz}): delante, el chat (4 bytes) y la forma de onda; detrás,
 * el sonido ({@link SonidoMvz}). Aquí se comprueba todo: que se admitan notas ({@code movil.chats.notas_voz}), lo que
 * ocupa ({@code movil.chats.notas_voz_kb}), que el sonido tenga su forma y no dure más de
 * {@code movil.chats.notas_voz_segundos} ni menos de {@link #MIN_MS} (lo que dura sale de contar sus tramas, no de lo
 * que diga el cliente), que el sonido sea sonido de verdad ({@link SonidoMvz#limpiar}: con Simple Voice Chat en el
 * servidor se descomprime y se vuelve a comprimir; fuera del hilo del servidor), que quepa en el disco
 * ({@code movil.chats.notas_voz_total_mb}) y en lo que le toca a su autor ({@code movil.chats.notas_voz_por_jugador} y
 * {@code movil.chats.notas_voz_mb_por_jugador}, contando las suyas que siguen en algún chat) y, al final, lo mismo que con
 * un mensaje de texto ({@link Chats#enviarCon}: estar en el chat, poder escribir, el tope por segundo). El archivo va en
 * {@code <mundo>/miscelanea_movil_nova/voz/<id>.mvz}, con un id al azar que pone el servidor.
 *
 * <p><b>Oír.</b> {@code chats/voz} (chat e id): solo a quien está ahora en ese chat y si en él hay un mensaje con esa
 * nota; a los demás, {@code voz_no} (lo mismo que si no existiera). Sale por {@link Bajadas} con la clave {@code z:<id>}.
 *
 * <p><b>Limpieza.</b> En cuanto una nota deja de estar en su chat (se va del historial, el chat se borra porque se ha
 * quedado sin nadie) nadie más puede oírla: su archivo se borra en ese momento ({@link Chats#alQuitarMensajes}) y deja
 * de contar en el disco y en lo de su autor. Al arrancar se repasa la carpeta por si quedó algo (un cierre brusco), solo
 * si los chats se han leído bien.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class NotasVoz {

    private NotasVoz() {}

    /** El tipo de adjunto y de subida, y la clave de la bajada. */
    public static final String TIPO = "voz", CLAVE = "z:";
    /** Barras de la forma de onda, lo que mide el id y lo que menos puede durar una nota. */
    public static final int ONDA = 40, LARGO_ID = 16, MIN_MS = 600;
    /** Lo que va delante del sonido en la subida: el chat y la forma de onda. */
    public static final int CABECERA = 4 + ONDA;
    /** Cada cuánto puede empezar a subir una nota cada jugador. */
    public static final long MS_ENTRE_NOTAS = 1_000L;
    /** Motivos de rechazo propios. */
    public static final String APAGADAS = "apagadas", CORTA = "corta", LLENO = "lleno", TOPE = "tope", NO_VALE = "no_vale";

    public static final String ACTIVAS = "movil.chats.notas_voz", SEGUNDOS = "movil.chats.notas_voz_segundos",
            MAX_KB = "movil.chats.notas_voz_kb", TOTAL_MB = "movil.chats.notas_voz_total_mb",
            POR_JUGADOR = "movil.chats.notas_voz_por_jugador", MB_POR_JUGADOR = "movil.chats.notas_voz_mb_por_jugador";

    /** Donde se leen y escriben los archivos, y donde se comprueba (y se vuelve a comprimir) el sonido. Solo se cambian en las pruebas. */
    public static Executor disco = Hilos.grupo("Miscelanea-NotasVoz-Disco", 1);
    public static Executor fondo = Hilos.grupo("Miscelanea-NotasVoz", 1);

    private static final SecureRandom AZAR = new SecureRandom();
    /** Una nota que está en el disco: quién la mandó y lo que ocupa. */
    private record Guardada(UUID autor, long bytes) {}
    /** Las notas que hay en el disco (se cuentan al arrancar y se apuntan con cada una), o null si aún no se sabe. */
    private static Map<String, Guardada> guardadas;
    /** Lo que ocupan entre todas, y de cada autor cuántas y cuánto (solo cuando {@link #guardadas} ya se sabe). */
    private static long ocupado = -1;
    private static final Map<UUID, long[]> DE_CADA_UNO = new HashMap<>();
    /** Las que se han ido mientras se contaban (para no contarlas). */
    private static final Set<String> IDAS_AL_CONTAR = new HashSet<>();
    /** Lecturas en marcha por jugador (para no leer lo mismo dos veces ni muchas a la vez). */
    private static final Map<UUID, Set<String>> LEYENDO = new HashMap<>();

    public static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirBool(b, ACTIVAS, true, "Chats: notas de voz (hace falta Simple Voice Chat en el cliente para grabarlas y oírlas).");
        ConfigServidor.definirEntero(b, SEGUNDOS, 30, 3, 120, "Chats: lo más que puede durar una nota de voz, en segundos.");
        ConfigServidor.definirEntero(b, MAX_KB, 160, 8, 900, "Chats: lo que puede ocupar una nota de voz, en KB (30 s en Opus son unos 60-110 KB).");
        ConfigServidor.definirEntero(b, TOTAL_MB, 512, 1, 100000,
                "Chats: lo que pueden ocupar entre todas las notas de voz del servidor, en MB. Al llegar, no se pueden mandar más hasta que alguna se vaya del historial (entonces se borra).");
        ConfigServidor.definirEntero(b, POR_JUGADOR, 300, 1, 100000,
                "Chats: cuántas notas de voz de cada jugador puede haber a la vez en los chats. Al llegar, no puede mandar más hasta que alguna suya se vaya del historial.");
        ConfigServidor.definirEntero(b, MB_POR_JUGADOR, 32, 1, 100000,
                "Chats: lo que pueden ocupar entre todas las notas de voz de cada jugador que siguen en los chats, en MB.");
    }

    public static void registrar() {
        String app = Chats.APP.id();
        Subidas.registrar(app, TIPO, NotasVoz::maxSubida, MS_ENTRE_NOTAS, NotasVoz::admite, NotasVoz::recibir);
        MovilRed.alRecibir(app, "voz", (j, b) -> pedir(j, b.readVarInt(), b.readUtf(LARGO_ID)));
        // una nota que se va de su chat ya no la puede oír nadie: fuera del disco en ese momento
        Chats.alQuitarMensajes = Chats.alQuitarMensajes.andThen(NotasVoz::quitadas);
    }

    public static boolean activas() {
        return ConfigServidor.bool(ACTIVAS);
    }

    public static int maxBytes() {
        return ConfigServidor.entero(MAX_KB) * 1024;
    }

    static int maxSubida() {
        return CABECERA + maxBytes();
    }

    public static int maxTramas() {
        return ConfigServidor.entero(SEGUNDOS) * 1000 / SonidoMvz.MS_TRAMA + 5;
    }

    public static Path carpeta(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).resolve("miscelanea_movil_nova").resolve("voz");
    }

    static Path archivo(MinecraftServer s, String id) {
        return carpeta(s).resolve(id + ".mvz");
    }

    public static boolean idValido(String id) {
        return id != null && id.length() == LARGO_ID && id.chars().allMatch(c -> (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'));
    }

    private static long maxTotal() {
        return ConfigServidor.entero(TOTAL_MB) * 1024L * 1024L;
    }

    /** Al empezar la subida, antes de recibir nada: si se admiten notas, si quedan sitio y si puede escribir. */
    static String admite(ServerPlayer j, int total) {
        if (!activas()) return APAGADAS;
        if (total <= CABECERA + SonidoMvz.CABECERA) return NO_VALE;
        if (!Chats.puedeEscribir.test(j)) return NO_VALE;
        return cabe(j.getUUID(), total - CABECERA);
    }

    /** Si cabe una nota más de ese autor, de esos bytes: null si sí, o el motivo. Antes de contarlas al arrancar, sí. */
    static String cabe(UUID autor, long bytes) {
        if (guardadas == null) return null;
        if (ocupado + bytes > maxTotal()) return LLENO;
        long[] suyo = DE_CADA_UNO.get(autor);
        if (suyo != null && (suyo[0] >= ConfigServidor.entero(POR_JUGADOR) || suyo[1] + bytes > ConfigServidor.entero(MB_POR_JUGADOR) * 1024L * 1024L))
            return TOPE;
        return null;
    }

    /** Cuántas notas tiene ese autor en los chats y lo que ocupan ({@code {0, 0}} si ninguna; null si aún no se sabe). Para las pruebas. */
    public static long[] deAutor(UUID autor) {
        if (guardadas == null) return null;
        long[] suyo = DE_CADA_UNO.get(autor);
        return suyo == null ? new long[2] : suyo.clone();
    }

    private static void apuntar(String id, UUID autor, long bytes) {
        if (guardadas == null || guardadas.containsKey(id)) return;
        guardadas.put(id, new Guardada(autor, bytes));
        ocupado += bytes;
        long[] suyo = DE_CADA_UNO.computeIfAbsent(autor, u -> new long[2]);
        suyo[0]++;
        suyo[1] += bytes;
    }

    private static void desapuntar(String id) {
        if (guardadas == null) {
            IDAS_AL_CONTAR.add(id);
            return;
        }
        Guardada g = guardadas.remove(id);
        if (g == null) return;
        ocupado -= g.bytes();
        long[] suyo = DE_CADA_UNO.get(g.autor());
        if (suyo != null) {
            suyo[0]--;
            suyo[1] -= g.bytes();
            if (suyo[0] <= 0) DE_CADA_UNO.remove(g.autor());
        }
    }

    /**
     * Unos mensajes han dejado de estar en su chat (historial recortado, chat borrado): sus notas de voz ya no las puede
     * oír nadie, así que se borran del disco y dejan de contar. Lo llama {@link Chats#alQuitarMensajes}.
     */
    public static void quitadas(MinecraftServer s, java.util.Collection<Mensaje> mensajes) {
        for (Mensaje m : mensajes) {
            if (!TIPO.equals(m.tipoAdjunto())) continue;
            String id = m.adjunto().getString("id");
            if (!idValido(id)) continue;
            desapuntar(id);
            borrar(s, id);
        }
    }

    /**
     * Comprueba una subida entera: devuelve lo que se guarda (el sonido, ya vuelto a comprimir si hay códec; lo que dura
     * y la forma de onda) o lanza el motivo. Java puro (las pruebas lo usan sin jugadores); tarda: fuera del hilo del
     * servidor.
     */
    public static Nota leer(byte[] datos, int maxTramas, int maxBytes) throws NoVale {
        if (datos == null || datos.length <= CABECERA) throw new NoVale(NO_VALE);
        ByteBuffer b = ByteBuffer.wrap(datos);
        int chat = b.getInt();
        byte[] onda = Arrays.copyOfRange(datos, 4, CABECERA);
        byte[] sonido = Arrays.copyOfRange(datos, CABECERA, datos.length);
        if (sonido.length > maxBytes) throw new NoVale(Subidas.GRANDE);
        int ms = SonidoMvz.duracion(sonido, maxTramas);
        if (ms < 0) throw new NoVale(NO_VALE);
        if (ms < MIN_MS) throw new NoVale(CORTA);
        byte[] limpio = SonidoMvz.limpiar(sonido, maxTramas);
        if (limpio == null) throw new NoVale(NO_VALE);
        return new Nota(chat, ms, onda, limpio);
    }

    /** Lo que se guarda de una nota que vale. */
    public record Nota(int chat, int ms, byte[] onda, byte[] sonido) {}

    /** Una subida que no vale, con su motivo. */
    public static final class NoVale extends Exception {
        public NoVale(String motivo) {
            super(motivo, null, false, false);
        }
    }

    /** Ha llegado una nota entera: se comprueba (en otro hilo), se escribe y se manda al chat como un mensaje más. */
    static void recibir(ServerPlayer j, byte[] datos, Consumer<String> fin) {
        if (!activas()) {
            fin.accept(APAGADAS);
            return;
        }
        int maxTramas = maxTramas(), maxBytes = maxBytes();
        MinecraftServer s = j.server;
        fondo.execute(() -> {
            Nota leida;
            String motivo;
            try {
                leida = leer(datos, maxTramas, maxBytes);
                motivo = null;
            } catch (NoVale e) {
                leida = null;
                motivo = e.getMessage();
            } catch (Throwable t) {
                leida = null;
                motivo = NO_VALE;
            }
            Nota nota = leida;
            String porQue = motivo;
            alHilo(s, () -> {
                if (porQue != null) fin.accept(porQue);
                else guardar(j, nota, fin);
            });
        });
    }

    /** Una nota que vale: si aún puede ir a ese chat y cabe, se escribe y se manda. En el hilo del servidor. */
    private static void guardar(ServerPlayer j, Nota nota, Consumer<String> fin) {
        MinecraftServer s = j.server;
        Chat c = DatosChats.de(s).chat(nota.chat());
        if (c == null || !c.es(j.getUUID()) || !activas()) {
            fin.accept(activas() ? NO_VALE : APAGADAS);
            return;
        }
        String noCabe = cabe(j.getUUID(), nota.sonido().length);
        if (noCabe != null) {
            fin.accept(noCabe);
            return;
        }
        String id = nuevoId(s);
        disco.execute(() -> {
            boolean bien;
            try {
                Files.createDirectories(carpeta(s));
                Path tmp = archivo(s, id).resolveSibling(id + ".mvz.tmp");
                Files.write(tmp, nota.sonido());
                com.miscelanea.base.ArchivoSeguro.mover(tmp, archivo(s, id));
                bien = true;
            } catch (IOException | RuntimeException e) {
                Miscelanea.LOGGER.error("[Notas de voz] No se ha podido guardar una nota de {}", j.getGameProfile().getName(), e);
                bien = false;
            }
            boolean escrita = bien;
            alHilo(s, () -> {
                if (!escrita) {
                    fin.accept(NO_VALE);
                    return;
                }
                // lo que ha cambiado mientras se escribía (otra nota suya, el disco)
                String yaNoCabe = cabe(j.getUUID(), nota.sonido().length);
                if (yaNoCabe != null) {
                    borrar(s, id);
                    fin.accept(yaNoCabe);
                    return;
                }
                CompoundTag adjunto = new CompoundTag();
                adjunto.putString("tipo", TIPO);
                adjunto.putString("id", id);
                adjunto.putInt("ms", nota.ms());
                adjunto.putByteArray("onda", nota.onda());
                Mensaje m = j.hasDisconnected() ? null : Chats.enviarCon(j, nota.chat(), "", adjunto);
                if (m == null) {
                    borrar(s, id);
                    fin.accept(NO_VALE);
                    return;
                }
                apuntar(id, j.getUUID(), nota.sonido().length);
                Miscelanea.LOGGER.info("[Notas de voz] {} ha mandado una nota de {} ms al chat {}", j.getGameProfile().getName(), nota.ms(), nota.chat());
                fin.accept(null);
            });
        });
    }

    private static String nuevoId(MinecraftServer s) {
        while (true) {
            byte[] b = new byte[LARGO_ID / 2];
            AZAR.nextBytes(b);
            String id = HexFormat.of().formatHex(b);
            if (!Files.exists(archivo(s, id))) return id;
        }
    }

    private static void borrar(MinecraftServer s, String id) {
        disco.execute(() -> {
            try {
                Files.deleteIfExists(archivo(s, id));
            } catch (IOException ignorado) {
            }
        });
    }

    private static void alHilo(MinecraftServer s, Runnable r) {
        if (s.isSameThread()) r.run();
        else s.execute(r);
    }

    /** Si en ese chat hay ahora un mensaje con esa nota. */
    public static boolean enChat(Chat c, String id) {
        for (Mensaje m : c.mensajes)
            if (TIPO.equals(m.tipoAdjunto()) && id.equals(m.adjunto().getString("id"))) return true;
        return false;
    }

    /** Si ese jugador puede oír esa nota: está ahora en ese chat y en él hay un mensaje con ella. */
    public static boolean puedeOir(ServerPlayer j, int chat, String id) {
        if (!idValido(id)) return false;
        Chat c = DatosChats.de(j.server).chat(chat);
        return c != null && c.es(j.getUUID()) && enChat(c, id);
    }

    private static void noHay(ServerPlayer j, String id) {
        MovilRed.enviar(j, Chats.APP.id(), "voz_no", b -> b.writeUtf(id, LARGO_ID));
    }

    /** Ese jugador quiere oír una nota: si puede, se le manda; si no (o no existe), {@code voz_no}. */
    public static void pedir(ServerPlayer j, int chat, String id) {
        if (!puedeOir(j, chat, id)) {
            noHay(j, idValido(id) ? id : "");
            return;
        }
        mandarSinMirar(j, id);
    }

    /**
     * Manda a ese jugador una nota sin mirar si puede oírla: quien llama ya lo ha comprobado (el móvil, que esté en el
     * chat; el panel de admins, que pueda leer ese chat y que la escucha quede apuntada). Llega igual que en el móvil.
     */
    public static void mandarSinMirar(ServerPlayer j, String id) {
        if (!idValido(id)) return;
        String clave = CLAVE + id;
        UUID quien = j.getUUID();
        Set<String> suyas = LEYENDO.computeIfAbsent(quien, u -> new HashSet<>());
        if (Bajadas.pendiente(quien, Chats.APP.id(), clave) || suyas.contains(id) || suyas.size() >= 4) return;
        suyas.add(id);
        MinecraftServer s = j.server;
        disco.execute(() -> {
            byte[] datos;
            try {
                datos = Files.readAllBytes(archivo(s, id));
            } catch (IOException e) {
                datos = null;
            }
            byte[] leidos = datos;
            alHilo(s, () -> {
                Set<String> l = LEYENDO.get(quien);
                if (l != null) {
                    l.remove(id);
                    if (l.isEmpty()) LEYENDO.remove(quien);
                }
                if (leidos == null || leidos.length == 0 || !Bajadas.mandar(j, Chats.APP.id(), clave, leidos)) noHay(j, id);
            });
        });
    }

    /** Al entrar: si hay notas de voz y sus topes (para que el móvil sepa si enseñar el micro). */
    @SubscribeEvent
    public static void entra(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) enviarLimites(j);
    }

    public static void enviarLimites(ServerPlayer j) {
        boolean si = activas();
        int segundos = ConfigServidor.entero(SEGUNDOS), max = maxBytes();
        MovilRed.enviar(j, Chats.APP.id(), "voz_limites", b -> {
            b.writeBoolean(si);
            b.writeVarInt(segundos);
            b.writeVarInt(max);
        });
    }

    @SubscribeEvent
    public static void arrancado(ServerStartedEvent e) {
        limpiar(e.getServer());
    }

    /** Al salir, sus lecturas a medias se olvidan (lo leído ya no se le manda). */
    @SubscribeEvent
    public static void sale(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
        LEYENDO.remove(e.getEntity().getUUID());
    }

    /** Lecturas a medias de ese jugador (para las pruebas). */
    public static int leyendo(UUID quien) {
        Set<String> l = LEYENDO.get(quien);
        return l == null ? 0 : l.size();
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        guardadas = null;
        ocupado = -1;
        DE_CADA_UNO.clear();
        IDAS_AL_CONTAR.clear();
        LEYENDO.clear();
    }

    /**
     * Al arrancar: borra las notas que ya no están en ningún chat (solo si los chats se han leído bien) y cuenta lo que
     * ocupan las que quedan.
     */
    public static void limpiar(MinecraftServer s) {
        DatosChats dc = DatosChats.de(s);
        boolean chatsBien = !dc.roto();
        Map<String, UUID> enUso = new HashMap<>();
        for (Chat c : dc.chats())
            for (Mensaje m : c.mensajes)
                if (TIPO.equals(m.tipoAdjunto())) enUso.put(m.adjunto().getString("id"), m.autor());
        Path carpeta = carpeta(s);
        guardadas = null;
        IDAS_AL_CONTAR.clear();
        disco.execute(() -> {
            long otros = 0;
            int borradas = 0;
            Map<String, Long> tamanos = new HashMap<>();
            if (Files.isDirectory(carpeta)) {
                try (DirectoryStream<Path> archivos = Files.newDirectoryStream(carpeta)) {
                    for (Path p : archivos) {
                        String nombre = p.getFileName().toString();
                        if (!Files.isRegularFile(p)) continue;
                        String id = nombre.endsWith(".mvz") ? nombre.substring(0, nombre.length() - 4) : "";
                        boolean nota = idValido(id);
                        if (chatsBien && (nombre.endsWith(".tmp") || (nota && !enUso.containsKey(id)))) {
                            Files.deleteIfExists(p);
                            borradas++;
                        } else if (nota && enUso.containsKey(id)) tamanos.put(id, Files.size(p));
                        else otros += Files.size(p);
                    }
                } catch (IOException ex) {
                    Miscelanea.LOGGER.warn("[Notas de voz] No se ha podido repasar la carpeta {}", carpeta, ex);
                }
            }
            long sueltos = otros;
            int n = borradas;
            alHilo(s, () -> {
                guardadas = new HashMap<>();
                ocupado = sueltos;
                DE_CADA_UNO.clear();
                for (Map.Entry<String, Long> t : tamanos.entrySet())
                    if (!IDAS_AL_CONTAR.contains(t.getKey())) apuntar(t.getKey(), enUso.get(t.getKey()), t.getValue());
                IDAS_AL_CONTAR.clear();
            });
            if (n > 0) Miscelanea.LOGGER.info("[Notas de voz] Borradas {} notas que ya no estaban en ningún chat", n);
        });
    }

    /** Suma (o resta) a lo que ocupan entre todas, sin archivos. Solo para las pruebas (llenar el disco sin escribir medio GB). */
    public static void sumarOcupadoParaPruebas(long bytes) {
        if (guardadas != null) ocupado += bytes;
    }

    /** Lo que ocupan las notas ahora mismo (-1 si aún no se ha contado). Para las pruebas. */
    public static long ocupado() {
        return ocupado;
    }
}
