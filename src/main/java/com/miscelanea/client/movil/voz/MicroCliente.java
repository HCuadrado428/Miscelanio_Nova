package com.miscelanea.client.movil.voz;

import com.miscelanea.movil.voz.MovilVoz;
import com.miscelanea.movil.voz.SonidoMvz;
import net.minecraft.Util;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;

import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * El micro del móvil: graba lo que se dice para una nota de voz o para el sonido de un vídeo (lo que tenía Miscelánea,
 * rehecho para el móvil nuevo).
 *
 * <p><b>Tu micro es tuyo.</b> Se graba solo lo que Simple Voice Chat deja ({@link #modo}):
 * <ul>
 *   <li>con Simple Voice Chat <b>desactivado</b>, o <b>silenciado</b> con activación por voz: nada (un vídeo sale sin
 *       sonido y una nota no se puede grabar);</li>
 *   <li><b>conectado</b> al chat de voz: solo lo que él transmite (su {@code ClientSoundEvent}, a través de
 *       {@link MovilVoz#microCliente}); con pulsar para hablar, solo mientras pulsas la tecla. Lo demás va como silencio.
 *       Nunca se abre el micro por otro lado;</li>
 *   <li>sin conexión de voz (el servidor no la tiene): solo con activación por voz y sin silenciar se abre el micro con
 *       OpenAL, el mismo dispositivo que tiene elegido Simple Voice Chat; con pulsar para hablar, nada.</li>
 * </ul>
 * Si Simple Voice Chat aún no ha dicho nada, se mira su configuración ({@code config/voicechat/voicechat-client.properties})
 * con las mismas reglas. Al parar se comprime en Opus con el códec del voicechat ({@link SonidoMvz}). Sin voicechat no
 * hay códec: no se graba nada.
 *
 * <p>Solo hay una grabación a la vez; quien la empieza es quien la para ({@link #parar}) o la tira ({@link #tirar}).
 */
public final class MicroCliente {

    private MicroCliente() {}

    public static final int TRAMA = 960, HZ = 48000;
    /** Barras de la forma de onda de una nota. */
    public static final int ONDA = 40;

    private static boolean grabando, alcIntentado, soloSvc;
    /** Por qué no ha empezado la última grabación ({@code "micro"}: Simple Voice Chat no deja), o null. */
    private static String motivo;
    private static long inicio, ultimoSvc;
    private static int maxTramas;
    private static final ConcurrentLinkedQueue<short[]> COLA = new ConcurrentLinkedQueue<>();
    private static final List<short[]> TRAMAS = new ArrayList<>();
    private static long alc;
    private static short[] resto = new short[0];
    /** Nivel del micro (0 a 1), para la animación mientras se graba. */
    private static float nivel;

    /** Si hay con qué grabar y comprimir (Simple Voice Chat instalado en este cliente). */
    public static boolean disponible() {
        return MovilVoz.codecDisponible();
    }

    public static boolean grabando() {
        return grabando;
    }

    public static float nivel() {
        return nivel;
    }

    /** Lo que lleva grabado (ms), contando los silencios. */
    public static long ms() {
        return grabando ? Util.getMillis() - inicio : 0;
    }

    /** Por qué no ha empezado la última grabación: {@code "micro"} si Simple Voice Chat no deja grabar, o null. */
    public static String motivo() {
        return motivo;
    }

    /** Cómo deja Simple Voice Chat grabar ahora ({@link MovilVoz#MICRO_NADA}, {@code MICRO_SVC} o {@code MICRO_PROPIO}). */
    public static int modo() {
        var e = MovilVoz.estadoMicro;
        if (e != null) {
            try {
                return e.getAsInt();
            } catch (Throwable t) {
                return MovilVoz.MICRO_NADA;
            }
        }
        // aún no ha dicho nada (no se ha conectado al chat de voz): lo que tenga en su configuración
        java.util.Properties p = configSvc();
        if (p == null || Boolean.parseBoolean(p.getProperty("disabled", "false"))) return MovilVoz.MICRO_NADA;
        boolean porVoz = "VOICE".equalsIgnoreCase(p.getProperty("microphone_activation_type", "PTT").trim());
        if (!porVoz || Boolean.parseBoolean(p.getProperty("muted", "true").trim())) return MovilVoz.MICRO_NADA;
        return MovilVoz.MICRO_PROPIO;
    }

    /** La configuración de cliente de Simple Voice Chat, o null si no se puede leer. */
    private static java.util.Properties configSvc() {
        java.nio.file.Path f = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("voicechat").resolve("voicechat-client.properties");
        if (!java.nio.file.Files.isRegularFile(f)) return null;
        java.util.Properties p = new java.util.Properties();
        try (java.io.Reader r = java.nio.file.Files.newBufferedReader(f, java.nio.charset.StandardCharsets.UTF_8)) {
            p.load(r);
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    /** El micro elegido en Simple Voice Chat ("" = el del sistema). */
    private static String dispositivo() {
        var d = MovilVoz.dispositivoMicro;
        if (d != null) {
            try {
                return d.get() == null ? "" : d.get();
            } catch (Throwable t) {
                return "";
            }
        }
        java.util.Properties p = configSvc();
        return p == null ? "" : p.getProperty("microphone", "").trim();
    }

    /** Empieza a grabar (como mucho {@code maxMs}; lo que pase de ahí no se guarda). @return si ha empezado */
    public static boolean empezar(int maxMs) {
        motivo = null;
        if (grabando || !disponible()) return false;
        int modo = modo();
        if (modo == MovilVoz.MICRO_NADA) {
            motivo = "micro";
            return false;
        }
        soloSvc = modo == MovilVoz.MICRO_SVC;
        grabando = true;
        alcIntentado = false;
        inicio = Util.getMillis();
        ultimoSvc = 0;
        maxTramas = Math.max(1, maxMs / SonidoMvz.MS_TRAMA);
        COLA.clear();
        TRAMAS.clear();
        resto = new short[0];
        nivel = 0;
        MovilVoz.microCliente = a -> {
            if (COLA.size() < 400) COLA.add(a);
        };
        return true;
    }

    /**
     * Cada tic mientras se graba: recoge lo que haya llegado. Sin conexión de voz (y si Simple Voice Chat lo deja) abre
     * su micro con OpenAL; si mientras tanto lo silencias o lo desactivas, se cierra y lo demás va como silencio.
     */
    public static void tic() {
        if (!grabando) return;
        int modo = modo();
        if (alc != 0 && modo != MovilVoz.MICRO_PROPIO) {
            cerrarAlc();
            soloSvc = true;
        }
        // lo que llegue de Simple Voice Chat con todo apagado no se guarda
        if (modo == MovilVoz.MICRO_NADA) COLA.clear();
        recoger();
        if (!soloSvc && modo == MovilVoz.MICRO_PROPIO && alc == 0 && !alcIntentado) abrirAlc();
    }

    /** Para y devuelve lo grabado: las tramas de 20 ms (PCM), o null si no se grababa. */
    public static List<short[]> parar() {
        if (!grabando) return null;
        recoger();
        grabando = false;
        MovilVoz.microCliente = null;
        cerrarAlc();
        List<short[]> t = new ArrayList<>(TRAMAS.subList(0, Math.min(TRAMAS.size(), maxTramas)));
        TRAMAS.clear();
        COLA.clear();
        return t;
    }

    /** Para y tira lo grabado. */
    public static void tirar() {
        parar();
    }

    /** Pasa lo que haya llegado del micro a las tramas (y rellena con silencio los huecos del voicechat). */
    private static void recoger() {
        short[] a;
        boolean svc = false;
        while ((a = COLA.poll()) != null) {
            svc = true;
            if (alc == 0) meter(a);
        }
        if (svc) ultimoSvc = Util.getMillis();
        if (alc != 0) {
            try {
                int n = ALC10.alcGetInteger(alc, ALC11.ALC_CAPTURE_SAMPLES);
                if (n > 0) {
                    ShortBuffer sb = BufferUtils.createShortBuffer(n);
                    ALC11.alcCaptureSamples(alc, sb, n);
                    short[] s = new short[n];
                    sb.get(s);
                    meter(s);
                }
            } catch (Throwable t) {
                cerrarAlc();
            }
        } else {
            // el voicechat no manda nada mientras no transmites: el tiempo que falta va como silencio
            long esperadas = (Util.getMillis() - inicio) / SonidoMvz.MS_TRAMA;
            while (TRAMAS.size() < esperadas - 15 && TRAMAS.size() < maxTramas) TRAMAS.add(new short[TRAMA]);
        }
    }

    private static void meter(short[] s) {
        short[] todo = new short[resto.length + s.length];
        System.arraycopy(resto, 0, todo, 0, resto.length);
        System.arraycopy(s, 0, todo, resto.length, s.length);
        int i = 0;
        float pico = 0;
        for (; i + TRAMA <= todo.length; i += TRAMA) {
            short[] f = Arrays.copyOfRange(todo, i, i + TRAMA);
            if (TRAMAS.size() < maxTramas) TRAMAS.add(f);
            for (short v : f) pico = Math.max(pico, Math.abs(v) / 32768F);
        }
        resto = Arrays.copyOfRange(todo, i, todo.length);
        nivel = Math.max(pico, nivel * 0.8F);
    }

    private static void abrirAlc() {
        alcIntentado = true;
        try {
            // el micro que tiene elegido en Simple Voice Chat; si no se puede abrir, el del sistema
            String nombre = dispositivo();
            long d = nombre.isEmpty() ? 0 : ALC11.alcCaptureOpenDevice((CharSequence) nombre, HZ, AL10.AL_FORMAT_MONO16, HZ);
            if (d == 0) d = ALC11.alcCaptureOpenDevice((ByteBuffer) null, HZ, AL10.AL_FORMAT_MONO16, HZ);
            if (d == 0) return;
            ALC11.alcCaptureStart(d);
            alc = d;
            COLA.clear();
        } catch (Throwable t) {
            alc = 0;
        }
    }

    private static void cerrarAlc() {
        if (alc == 0) return;
        try {
            ALC11.alcCaptureStop(alc);
            ALC11.alcCaptureCloseDevice(alc);
        } catch (Throwable ignored) {
        }
        alc = 0;
    }

    /** Comprime esas tramas en Opus ({@link SonidoMvz}). Puede ir en otro hilo. @return el sonido, o null sin códec */
    public static byte[] comprimir(List<short[]> tramas) {
        var f = MovilVoz.nuevoCodificador;
        if (f == null || tramas == null || tramas.isEmpty()) return null;
        MovilVoz.Codificador c = null;
        try {
            c = f.get();
            List<byte[]> paquetes = new ArrayList<>(tramas.size());
            for (short[] t : tramas) {
                byte[] e = c.codificar(t);
                paquetes.add(e == null ? new byte[0] : e);
            }
            return SonidoMvz.escribir(paquetes);
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.cerrar();
        }
    }

    /** La forma de onda: {@link #ONDA} barras (0 a 255), según el pico de la nota. */
    public static byte[] onda(List<short[]> tramas) {
        int n = ONDA;
        double[] v = new double[n];
        for (int i = 0; i < n; i++) {
            int a = i * tramas.size() / n, b = Math.max(a + 1, (i + 1) * tramas.size() / n);
            double s = 0;
            int k = 0;
            for (int j = a; j < b && j < tramas.size(); j++)
                for (short x : tramas.get(j)) {
                    s += (double) x * x;
                    k++;
                }
            v[i] = k == 0 ? 0 : Math.sqrt(s / k);
        }
        double max = 1;
        for (double x : v) max = Math.max(max, x);
        byte[] o = new byte[n];
        for (int i = 0; i < n; i++) o[i] = (byte) Math.min(255, (int) (Math.sqrt(v[i] / max) * 255));
        return o;
    }
}
