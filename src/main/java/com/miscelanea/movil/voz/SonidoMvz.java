package com.miscelanea.movil.voz;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * El formato del sonido grabado con el micro (notas de voz de los chats y sonido de los vídeos), el mismo que usaban las
 * notas de voz del móvil de antes. Java puro: lo usan el servidor (para comprobarlo) y el cliente (para armarlo y
 * leerlo).
 *
 * <pre>
 * "MVZ1"                   4 bytes
 * tramas (n)               4 bytes
 * n × { largo 2 bytes, el paquete Opus de 20 ms (48 kHz, mono) }
 * </pre>
 * El servidor comprueba que la forma cuadre (cabecera, cuántas tramas, lo que ocupa cada una, lo que ocupan las de cada
 * segundo y que no sobre nada detrás). Lo que dura sale de contar las tramas, nunca de lo que diga el cliente. Si el
 * servidor tiene Simple Voice Chat, además lo vuelve a hacer de cero ({@link #limpiar}): descomprime cada trama (lo que
 * no se puede descomprimir, o no dura 20 ms, no vale) y la vuelve a comprimir con su códec, igual que las fotos se
 * vuelven a comprimir; así lo que se guarda es sonido de verdad y nunca lo que mandó el cliente tal cual. Sin Simple
 * Voice Chat en el servidor solo se miran la forma y los topes.
 */
public final class SonidoMvz {

    private SonidoMvz() {}

    public static final byte[] MAGIA = {'M', 'V', 'Z', '1'};
    /**
     * Lo que dura cada trama (ms), lo más que puede ocupar un paquete y la cabecera. Opus de voz a 20 ms son unos 60-120
     * bytes por trama: 400 deja de sobra para la voz y no deja meter otra cosa.
     */
    public static final int MS_TRAMA = 20, MAX_PAQUETE = 400, CABECERA = 8;
    /** Las tramas de cada segundo y lo que pueden ocupar entre todas (64 kbit/s; la voz en Opus va a unos 24-32). */
    public static final int TRAMAS_SEGUNDO = 1000 / MS_TRAMA, MAX_BYTES_SEGUNDO = 8000;
    /** Las muestras de cada trama descomprimida (48 kHz, mono, 20 ms). */
    public static final int MUESTRAS = 960;

    /** Cuántas tramas dice la cabecera (sin comprobar nada más), o -1 si no tiene forma de sonido. */
    public static int tramas(byte[] b) {
        if (b == null || b.length < CABECERA) return -1;
        for (int i = 0; i < 4; i++)
            if (b[i] != MAGIA[i]) return -1;
        return ((b[4] & 0xFF) << 24) | ((b[5] & 0xFF) << 16) | ((b[6] & 0xFF) << 8) | (b[7] & 0xFF);
    }

    /** Lo que dura (ms), si es válido; -1 si no. */
    public static int duracion(byte[] b, int maxTramas) {
        return valido(b, maxTramas) ? tramas(b) * MS_TRAMA : -1;
    }

    /**
     * Si tiene la forma de un sonido de como mucho {@code maxTramas} tramas: cabecera, tramas bien medidas (ninguna de
     * más de {@link #MAX_PAQUETE} bytes ni las de un segundo de más de {@link #MAX_BYTES_SEGUNDO}) y nada detrás.
     */
    public static boolean valido(byte[] b, int maxTramas) {
        int n = tramas(b);
        if (n <= 0 || n > maxTramas) return false;
        int i = CABECERA, segundo = 0;
        for (int k = 0; k < n; k++) {
            if (i + 2 > b.length) return false;
            int largo = ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
            if (largo > MAX_PAQUETE) return false;
            if (k % TRAMAS_SEGUNDO == 0) segundo = 0;
            segundo += largo;
            if (segundo > MAX_BYTES_SEGUNDO) return false;
            i += 2 + largo;
            if (i > b.length) return false;
        }
        return i == b.length;
    }

    /**
     * Lo que se guarda de un sonido que llega de un cliente: si no tiene la forma ({@link #valido}), null. Si hay códec
     * (Simple Voice Chat en este lado), cada trama se descomprime (una que no se pueda, o que no dure 20 ms, hace que no
     * valga: null) y se vuelve a comprimir, y se devuelve lo vuelto a comprimir; sin códec, el mismo sonido. Las tramas
     * vacías son silencio y se quedan vacías. Tarda: fuera del hilo del servidor.
     */
    public static byte[] limpiar(byte[] b, int maxTramas) {
        if (!valido(b, maxTramas)) return null;
        var nuevoDec = MovilVoz.nuevoDecodificador;
        var nuevoCod = MovilVoz.nuevoCodificador;
        if (nuevoDec == null || nuevoCod == null) return b;
        List<byte[]> p = paquetes(b);
        if (p == null) return null;
        MovilVoz.Decodificador d = null;
        MovilVoz.Codificador c = null;
        try {
            d = nuevoDec.get();
            c = nuevoCod.get();
            List<byte[]> fuera = new ArrayList<>(p.size());
            for (byte[] x : p) {
                if (x.length == 0) {
                    fuera.add(x);
                    continue;
                }
                short[] pcm = d.decodificar(x);
                if (pcm == null || pcm.length != MUESTRAS) return null;
                byte[] e = c.codificar(pcm);
                fuera.add(e == null ? new byte[0] : e);
            }
            byte[] limpio = escribir(fuera);
            return valido(limpio, maxTramas) ? limpio : null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (d != null) try {
                d.cerrar();
            } catch (Throwable ignorado) {
            }
            if (c != null) try {
                c.cerrar();
            } catch (Throwable ignorado) {
            }
        }
    }

    /** Los paquetes Opus de un sonido (vacíos los que no traen nada), o null si no tiene forma de sonido. */
    public static List<byte[]> paquetes(byte[] b) {
        int n = tramas(b);
        if (n < 0) return null;
        List<byte[]> l = new ArrayList<>(Math.min(n, 100_000));
        int i = CABECERA;
        for (int k = 0; k < n && i + 2 <= b.length; k++) {
            int largo = ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
            i += 2;
            if (i + largo > b.length) return null;
            l.add(java.util.Arrays.copyOfRange(b, i, i + largo));
            i += largo;
        }
        return l;
    }

    /** Arma un sonido con esos paquetes Opus (uno por trama de 20 ms). */
    public static byte[] escribir(List<byte[]> paquetes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1024 + paquetes.size() * 64);
        out.writeBytes(MAGIA);
        int n = paquetes.size();
        out.write(n >>> 24);
        out.write(n >>> 16);
        out.write(n >>> 8);
        out.write(n);
        for (byte[] p : paquetes) {
            byte[] e = p == null ? new byte[0] : p;
            out.write(e.length >>> 8);
            out.write(e.length);
            out.writeBytes(e);
        }
        return out.toByteArray();
    }

    /** El mismo sonido con como mucho {@code n} tramas (lo de después se quita). Si no es un sonido, null. */
    public static byte[] recortar(byte[] b, int n) {
        int tiene = tramas(b);
        if (tiene < 0) return null;
        if (tiene <= n) return b;
        List<byte[]> p = paquetes(b);
        return p == null ? null : escribir(p.subList(0, Math.max(0, Math.min(n, p.size()))));
    }
}
