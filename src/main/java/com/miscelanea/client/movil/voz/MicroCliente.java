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
 * <p>La fuente principal es Simple Voice Chat (su {@code ClientSoundEvent}, a través de {@link MovilVoz#microCliente}).
 * Como el voicechat solo da audio mientras transmite (pulsar para hablar o activación por voz), si en
 * {@link #MS_SIN_SVC} ms no llega nada se abre el micro directamente con OpenAL (la captura de LWJGL, la misma que usa el
 * voicechat); los huecos del voicechat cuentan como silencio. Al parar se comprime en Opus con el códec del voicechat
 * ({@link SonidoMvz}). Sin voicechat no hay códec: no se graba nada.
 *
 * <p>Solo hay una grabación a la vez; quien la empieza es quien la para ({@link #parar}) o la tira ({@link #tirar}).
 */
public final class MicroCliente {

    private MicroCliente() {}

    public static final int TRAMA = 960, HZ = 48000, MS_SIN_SVC = 250;
    /** Barras de la forma de onda de una nota. */
    public static final int ONDA = 40;

    private static boolean grabando, alcIntentado;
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

    /** Empieza a grabar (como mucho {@code maxMs}; lo que pase de ahí no se guarda). @return si ha empezado */
    public static boolean empezar(int maxMs) {
        if (grabando || !disponible()) return false;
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

    /** Cada tic mientras se graba: recoge lo que haya llegado (y abre OpenAL si el voicechat no da nada). */
    public static void tic() {
        if (!grabando) return;
        recoger();
        if (alc == 0 && !alcIntentado && ultimoSvc == 0 && Util.getMillis() - inicio > MS_SIN_SVC) abrirAlc();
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
            long d = ALC11.alcCaptureOpenDevice((ByteBuffer) null, HZ, AL10.AL_FORMAT_MONO16, HZ);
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
