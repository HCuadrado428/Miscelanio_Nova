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
 * El servidor no descomprime nada: comprueba que la forma cuadre (cabecera, cuántas tramas, lo que ocupa cada una y que
 * no sobre nada detrás). Lo que dura sale de contar las tramas, nunca de lo que diga el cliente.
 */
public final class SonidoMvz {

    private SonidoMvz() {}

    public static final byte[] MAGIA = {'M', 'V', 'Z', '1'};
    /** Lo que dura cada trama (ms), lo más que puede ocupar un paquete y la cabecera. */
    public static final int MS_TRAMA = 20, MAX_PAQUETE = 1500, CABECERA = 8;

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

    /** Si tiene la forma de un sonido de como mucho {@code maxTramas} tramas: cabecera, tramas bien medidas y nada detrás. */
    public static boolean valido(byte[] b, int maxTramas) {
        int n = tramas(b);
        if (n <= 0 || n > maxTramas) return false;
        int i = CABECERA;
        for (int k = 0; k < n; k++) {
            if (i + 2 > b.length) return false;
            int largo = ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
            if (largo > MAX_PAQUETE) return false;
            i += 2 + largo;
            if (i > b.length) return false;
        }
        return i == b.length;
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
