package com.miscelanea.client.movil.voz;

import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.red.BajadasCliente;
import com.miscelanea.client.movil.red.SubidasCliente;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.voz.NotasVoz;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Las notas de voz de los chats en el cliente (lo de Miscelánea que Nova 3 no tiene): grabar y mandar una
 * ({@link #empezar}, {@link #terminar}) y oír las que hay en un chat ({@link #alternar}). Lo comprueba todo el servidor
 * ({@link NotasVoz}); aquí solo se graba con el micro ({@link MicroCliente}) y se suena ({@link AudioCliente}).
 */
public final class NotasVozCliente {

    private NotasVozCliente() {}

    /** Lo que dice el servidor: si hay notas, lo que pueden durar (s) y ocupar (bytes). */
    public static boolean activas;
    public static int maxSegundos = 30, maxBytes = 160 * 1024;

    /** El chat en el que se está grabando (-1: ninguno). */
    private static int chatGrabando = -1;
    /** Cuántas notas se han mandado y cuántas ha guardado el servidor en esta sesión (para la prueba en el juego). */
    public static int mandadas, guardadas;
    /** El último motivo de rechazo (o null), para el aviso de la vista. */
    public static String ultimoFallo;
    /** Hasta cuándo (ms) se enseña el aviso del último fallo. */
    private static long falloHasta;

    /** Lo ya bajado y descomprimido (pocas: las últimas). */
    private static final LinkedHashMap<String, short[]> SONIDOS = new LinkedHashMap<>(16, 0.75F, true);
    /** Las pedidas que aún no han llegado (y de qué chat), y las que no hay. */
    private static final Map<String, Integer> PEDIDAS = new HashMap<>();
    private static final Set<String> NO_HAY = new HashSet<>();
    /** La que se quiere oír en cuanto llegue. */
    private static String quiero;

    public static void registrar() {
        MovilCliente.cadaTic(mc -> tic());
        MovilCliente.alRecibir(Chats.APP.id(), "voz_limites", b -> {
            activas = b.readBoolean();
            maxSegundos = b.readVarInt();
            maxBytes = b.readVarInt();
        });
        MovilCliente.alRecibir(Chats.APP.id(), "voz_no", b -> {
            String id = b.readUtf(NotasVoz.LARGO_ID);
            PEDIDAS.remove(id);
            NO_HAY.add(id);
            if (id.equals(quiero)) quiero = null;
        });
        BajadasCliente.alRecibir(Chats.APP.id(), (clave, datos) -> {
            if (!clave.startsWith(NotasVoz.CLAVE)) return;
            String id = clave.substring(NotasVoz.CLAVE.length());
            PEDIDAS.remove(id);
            short[] pcm = AudioCliente.descomprimir(datos);
            if (pcm == null) {
                NO_HAY.add(id);
                return;
            }
            SONIDOS.put(id, pcm);
            while (SONIDOS.size() > 16) SONIDOS.remove(SONIDOS.keySet().iterator().next());
            if (id.equals(quiero)) {
                quiero = null;
                AudioCliente.sonar(id, pcm, 0);
            }
        });
        MovilCliente.alSalir(NotasVozCliente::limpiar);
        MovilCliente.alQuitarMovil(() -> terminar(false));
    }

    /** Si este jugador puede grabar notas: el servidor las admite y tiene Simple Voice Chat. */
    public static boolean sePuede() {
        return activas && MicroCliente.disponible();
    }

    public static boolean grabando(int chat) {
        return chatGrabando == chat && MicroCliente.grabando();
    }

    /** Empieza a grabar una nota para ese chat. @return si ha empezado */
    public static boolean empezar(int chat) {
        if (!sePuede() || chatGrabando != -1) return false;
        if (!MicroCliente.empezar(maxSegundos * 1000)) {
            // Simple Voice Chat está desactivado o silenciado (o con pulsar para hablar sin chat de voz): se dice
            if ("micro".equals(MicroCliente.motivo())) fallo("micro");
            return false;
        }
        AudioCliente.parar();
        chatGrabando = chat;
        ultimoFallo = null;
        falloHasta = 0;
        return true;
    }

    private static void tic() {
        MicroCliente.tic();
        if (chatGrabando == -1) return;
        // se acaba el tiempo: se manda lo que hay
        if (MicroCliente.ms() >= maxSegundos * 1000L) terminar(true);
        // sin el móvil abierto no se sigue grabando
        else if (!(Minecraft.getInstance().screen instanceof com.miscelanea.client.movil.MovilScreen)) terminar(false);
    }

    /** Acaba la nota: {@code mandar} la sube al chat; si no, se tira. */
    public static void terminar(boolean mandar) {
        if (chatGrabando == -1) return;
        int chat = chatGrabando;
        chatGrabando = -1;
        List<short[]> tramas = MicroCliente.parar();
        if (!mandar || tramas == null) return;
        if (tramas.size() * 20 < NotasVoz.MIN_MS) {
            fallo(NotasVoz.CORTA);
            return;
        }
        mandadas++;
        Minecraft mc = Minecraft.getInstance();
        Util.backgroundExecutor().execute(() -> {
            byte[] sonido = MicroCliente.comprimir(tramas);
            byte[] onda = MicroCliente.onda(tramas);
            mc.execute(() -> {
                if (sonido == null) {
                    fallo("sin_voz");
                    return;
                }
                if (sonido.length > maxBytes) {
                    fallo("grande");
                    return;
                }
                ByteBuffer b = ByteBuffer.allocate(NotasVoz.CABECERA + sonido.length);
                b.putInt(chat);
                b.put(onda, 0, NotasVoz.ONDA);
                b.put(sonido);
                SubidasCliente.subir(Chats.APP.id(), NotasVoz.TIPO, b.array(), motivo -> {
                    if (motivo == null) guardadas++;
                    else fallo(motivo);
                });
            });
        });
    }

    private static void fallo(String motivo) {
        ultimoFallo = motivo;
        falloHasta = Util.getMillis() + 4000;
    }

    /** La clave del aviso del último fallo, si aún se enseña (o null). */
    public static String aviso() {
        if (ultimoFallo == null || Util.getMillis() > falloHasta) return null;
        return switch (ultimoFallo) {
            case "corta", "grande", "apagadas", "lleno", "tope", "sin_voz", "micro" -> "movil.miscelanea.chats.voz.error." + ultimoFallo;
            default -> "movil.miscelanea.chats.voz.error";
        };
    }

    /** Tocar una nota: suena o, si ya sonaba, para. */
    public static void alternar(int chat, String id) {
        alternarComo(id, () -> MovilCliente.accion(Chats.APP.id(), "voz", b -> {
            b.writeVarInt(chat);
            b.writeUtf(id, NotasVoz.LARGO_ID);
        }));
    }

    /**
     * Tocar una nota que se pide por otro camino (el panel de admins): suena o, si ya sonaba, para; si aún no está
     * bajada, se pide con {@code pedir} y suena al llegar.
     */
    public static void alternarComo(String id, Runnable pedir) {
        if (AudioCliente.suena(id)) {
            AudioCliente.parar();
            return;
        }
        if (!AudioCliente.disponible()) {
            fallo("sin_voz");
            return;
        }
        short[] pcm = SONIDOS.get(id);
        if (pcm != null) {
            AudioCliente.sonar(id, pcm, 0);
            return;
        }
        if (NO_HAY.contains(id)) return;
        quiero = id;
        if (PEDIDAS.putIfAbsent(id, -1) == null) pedir.run();
    }

    /** Lo que se pidió por otro camino y no ha llegado: ya no se espera (se puede volver a pedir). */
    public static void olvidarPedida(String id) {
        PEDIDAS.remove(id);
        if (id.equals(quiero)) quiero = null;
    }

    public static boolean suena(String id) {
        return AudioCliente.suena(id);
    }

    public static float progreso(String id) {
        return AudioCliente.progreso(id);
    }

    public static boolean cargando(String id) {
        return id.equals(quiero) && PEDIDAS.containsKey(id);
    }

    public static boolean noHay(String id) {
        return NO_HAY.contains(id);
    }

    private static void limpiar() {
        terminar(false);
        AudioCliente.parar();
        SONIDOS.clear();
        PEDIDAS.clear();
        NO_HAY.clear();
        quiero = null;
        activas = false;
    }
}
