package com.miscelanea.movil.fotos;

import com.miscelanea.movil.voz.SonidoMvz;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

/**
 * El formato de un vídeo corto: un archivo con su índice de tiempos delante y, detrás, sus fotogramas en JPEG uno tras
 * otro. Es el mismo en la subida (lo arma el cliente), en el disco del servidor ({@code <id>.vid}) y en la bajada.
 * Java puro: se usa en el servidor y en el cliente, fuera del hilo del juego.
 *
 * <pre>
 * "NV3V"            4 bytes
 * versión           1 byte  (1: sin sonido; 2: con sonido)
 * ancho, alto       2 + 2 bytes (sin signo)
 * duración (ms)     4 bytes
 * fotogramas (n)    2 bytes (sin signo)
 * [versión 2] lo que ocupa el sonido   4 bytes
 * n × { tiempo (ms) 4 bytes, largo 4 bytes }
 * n JPEG seguidos
 * [versión 2] el sonido ({@link SonidoMvz}: el micro, en Opus, desde el principio del vídeo)
 * </pre>
 * Todo en orden de red (el byte más alto primero). Cada fotograma se ve desde su tiempo hasta el del siguiente (el
 * último, hasta la duración): si el juego iba lento al grabar y no hubo fotograma nuevo a tiempo, el anterior se queda
 * más rato en pantalla en vez de guardarse repetido. Así el vídeo dura lo que duró de verdad.
 */
public final class VideoArchivo {

    private VideoArchivo() {}

    private static final byte[] MAGIA = {'N', 'V', '3', 'V'};
    public static final int VERSION = 1, VERSION_SONIDO = 2;
    /** Lo que mide la cabecera sin el índice (sin sonido y con él), y cada entrada del índice. */
    public static final int CABECERA = 15, CABECERA_SONIDO = 19, POR_FOTOGRAMA = 8;

    /** Los motivos de rechazo (además de los de {@link Imagenes#leerJpeg}). */
    public static final String NO_VALE = "no_vale", MEDIDAS = "medidas", TIEMPOS = "tiempos", FOTOGRAMAS = "fotogramas", GRANDE = "grande",
            SONIDO = "sonido";

    /**
     * Lo que se admite: el lado más largo, lo que ocupa cada fotograma, la duración más larga (ms), los fotogramas por
     * segundo (como mucho; de ahí sale lo mínimo que hay entre dos) y el tiempo más largo que puede durar un fotograma.
     */
    public record Limites(int maxLado, int maxFotograma, int maxDuracion, int maxFps, int maxHueco, int minDuracion, int maxSonido) {

        public Limites(int maxLado, int maxFotograma, int maxDuracion, int maxFps, int maxHueco, int minDuracion) {
            this(maxLado, maxFotograma, maxDuracion, maxFps, maxHueco, minDuracion, 0);
        }

        /** Cuántas tramas de sonido caben en un vídeo de esa duración (con una de margen). */
        public int maxTramas(int duracion) {
            return duracion / SonidoMvz.MS_TRAMA + 1;
        }

        /** Lo poco que hay entre dos fotogramas. */
        public int minEntre() {
            return 1000 / maxFps;
        }

        /** Cuántos fotogramas puede tener un vídeo de esa duración. */
        public int maxFotogramas(int duracion) {
            return (int) ((long) duracion * maxFps / 1000L) + 1;
        }
    }

    /** Lo que dice la cabecera, ya comprobado. */
    public static final class Indice {
        public final int ancho, alto, duracion;
        public final int[] tiempos, desde, largos;
        /** Dónde empieza el sonido y lo que ocupa (0 si el vídeo es mudo). */
        public final int sonidoDesde, sonidoLargo;

        Indice(int ancho, int alto, int duracion, int[] tiempos, int[] desde, int[] largos) {
            this(ancho, alto, duracion, tiempos, desde, largos, 0, 0);
        }

        Indice(int ancho, int alto, int duracion, int[] tiempos, int[] desde, int[] largos, int sonidoDesde, int sonidoLargo) {
            this.sonidoDesde = sonidoDesde;
            this.sonidoLargo = sonidoLargo;
            this.ancho = ancho;
            this.alto = alto;
            this.duracion = duracion;
            this.tiempos = tiempos;
            this.desde = desde;
            this.largos = largos;
        }

        public int n() {
            return tiempos.length;
        }

        /** El sonido del vídeo ({@link SonidoMvz}), o null si es mudo. */
        public byte[] sonido(byte[] datos) {
            return sonidoLargo <= 0 ? null : Arrays.copyOfRange(datos, sonidoDesde, sonidoDesde + sonidoLargo);
        }

        /** Los bytes (JPEG) del fotograma {@code i}. */
        public byte[] fotograma(byte[] datos, int i) {
            return Arrays.copyOfRange(datos, desde[i], desde[i] + largos[i]);
        }

        /** El fotograma que se ve en ese momento (ms desde el principio). */
        public int en(double ms) {
            int a = 0, b = tiempos.length - 1;
            if (ms <= 0) return 0;
            while (a < b) {
                int m = (a + b + 1) >>> 1;
                if (tiempos[m] <= ms) a = m;
                else b = m - 1;
            }
            return a;
        }

        /** Hasta cuándo se ve el fotograma {@code i}. */
        public int fin(int i) {
            return i + 1 < tiempos.length ? tiempos[i + 1] : duracion;
        }
    }

    /** Lo que mide la cabecera con el índice de {@code n} fotogramas (sin sonido). */
    public static int cabecera(int n) {
        return CABECERA + POR_FOTOGRAMA * n;
    }

    /** Lo que mide la cabecera con el índice de {@code n} fotogramas, con sonido o sin él. */
    public static int cabecera(int n, boolean conSonido) {
        return (conSonido ? CABECERA_SONIDO : CABECERA) + POR_FOTOGRAMA * n;
    }

    /**
     * Comprueba la cabecera y el índice (sin descomprimir nada): forma, medidas, duración, cuántos fotogramas, que los
     * tiempos empiecen en 0 y avancen siempre (ni más deprisa de lo que se admite ni con huecos enormes), que cada
     * fotograma ocupe lo que puede ocupar y que todo sume exactamente lo que mide el archivo.
     *
     * @throws Imagenes.NoVale con el motivo, si algo no cuadra
     */
    public static Indice leer(byte[] datos, Limites l) throws Imagenes.NoVale {
        if (datos == null || datos.length < CABECERA) throw new Imagenes.NoVale(NO_VALE);
        ByteBuffer b = ByteBuffer.wrap(datos);
        for (byte m : MAGIA)
            if (b.get() != m) throw new Imagenes.NoVale(NO_VALE);
        int version = b.get();
        if (version != VERSION && version != VERSION_SONIDO) throw new Imagenes.NoVale(NO_VALE);
        boolean conSonido = version == VERSION_SONIDO;
        if (conSonido && datos.length < CABECERA_SONIDO) throw new Imagenes.NoVale(NO_VALE);
        int ancho = b.getShort() & 0xFFFF, alto = b.getShort() & 0xFFFF;
        int duracion = b.getInt(), n = b.getShort() & 0xFFFF;
        int sonido = conSonido ? b.getInt() : 0;
        // el sonido: solo si se admite, y nunca más de lo que se admite
        if (conSonido && (sonido <= SonidoMvz.CABECERA || sonido > l.maxSonido())) throw new Imagenes.NoVale(SONIDO);
        if (ancho < Imagenes.MIN_LADO || alto < Imagenes.MIN_LADO || ancho > l.maxLado() || alto > l.maxLado())
            throw new Imagenes.NoVale(MEDIDAS);
        if (duracion < l.minDuracion() || duracion > l.maxDuracion()) throw new Imagenes.NoVale(TIEMPOS);
        if (n < 1 || n > l.maxFotogramas(duracion)) throw new Imagenes.NoVale(FOTOGRAMAS);
        if ((long) cabecera(n, conSonido) > datos.length) throw new Imagenes.NoVale(NO_VALE);
        int[] tiempos = new int[n], desde = new int[n], largos = new int[n];
        long pos = cabecera(n, conSonido);
        for (int i = 0; i < n; i++) {
            int t = b.getInt(), largo = b.getInt();
            if (i == 0 ? t != 0 : t - tiempos[i - 1] < l.minEntre() || t - tiempos[i - 1] > l.maxHueco())
                throw new Imagenes.NoVale(TIEMPOS);
            if (largo < 4) throw new Imagenes.NoVale(NO_VALE);
            if (largo > l.maxFotograma()) throw new Imagenes.NoVale(GRANDE);
            tiempos[i] = t;
            largos[i] = largo;
            desde[i] = (int) Math.min(Integer.MAX_VALUE, pos);
            pos += largo;
        }
        int ultimo = tiempos[n - 1];
        if (ultimo >= duracion || duracion - ultimo > l.maxHueco()) throw new Imagenes.NoVale(TIEMPOS);
        // ni le falta nada ni lleva nada pegado detrás
        if (pos + sonido != datos.length) throw new Imagenes.NoVale(NO_VALE);
        if (!conSonido) return new Indice(ancho, alto, duracion, tiempos, desde, largos);
        // el sonido tiene que tener su forma y no durar más que el vídeo
        byte[] s = Arrays.copyOfRange(datos, (int) pos, (int) pos + sonido);
        if (!SonidoMvz.valido(s, l.maxTramas(duracion))) throw new Imagenes.NoVale(SONIDO);
        return new Indice(ancho, alto, duracion, tiempos, desde, largos, (int) pos, sonido);
    }

    /** Lo grabado, ya armado para subirlo: sus tiempos, sus fotogramas, lo que dura y el archivo. */
    public record Armado(int[] tiempos, List<byte[]> fotogramas, int duracion, byte[] datos) {}

    /**
     * Arma lo que ha grabado la cámara para que el servidor lo admita (Java puro: se puede probar sin pantalla). Los
     * tiempos vienen ordenados y en múltiplos de {@code paso}; el primero pasa a 0. Si entre dos fotogramas (o entre el
     * último y el final) hay un hueco más largo que {@link Limites#maxHueco} (el juego se ha quedado parado), se rellena
     * repitiendo el fotograma anterior con marcas intermedias, también en múltiplos de {@code paso}: el vídeo dura lo
     * que duró de verdad y nunca lleva más fotogramas por segundo de los que se admiten. La duración no pasa de la
     * máxima. Si con todo no cabe en {@code maxBytes}, se quitan fotogramas del final.
     *
     * @return lo armado, o null si no queda nada que valga (sin fotogramas, o más corto que lo mínimo)
     */
    public static Armado armar(int ancho, int alto, int[] tiempos, List<byte[]> fotogramas, int duracion, int paso, int maxBytes, Limites l) {
        return armar(ancho, alto, tiempos, fotogramas, duracion, paso, maxBytes, l, null);
    }

    /**
     * Lo mismo, con el sonido del micro ({@link SonidoMvz}, o null): se recorta a lo que dure el vídeo y cuenta en
     * {@code maxBytes}; si con él no cabe ni un fotograma, el vídeo va mudo.
     */
    public static Armado armar(int ancho, int alto, int[] tiempos, List<byte[]> fotogramas, int duracion, int paso, int maxBytes, Limites l,
                               byte[] sonidoGrabado) {
        Armado conSonido = sonidoGrabado == null || l.maxSonido() <= 0 ? null
                : armarCon(ancho, alto, tiempos, fotogramas, duracion, paso, maxBytes, l, sonidoGrabado);
        return conSonido != null ? conSonido : armarCon(ancho, alto, tiempos, fotogramas, duracion, paso, maxBytes, l, null);
    }

    private static byte[] sonidoPara(byte[] sonido, int dur, Limites l) {
        if (sonido == null) return null;
        byte[] r = SonidoMvz.recortar(sonido, l.maxTramas(dur) - 1);
        return r == null || SonidoMvz.tramas(r) <= 0 || r.length > l.maxSonido() ? null : r;
    }

    private static Armado armarCon(int ancho, int alto, int[] tiempos, List<byte[]> fotogramas, int duracion, int paso, int maxBytes, Limites l,
                                   byte[] sonidoGrabado) {
        int n = Math.min(tiempos.length, fotogramas.size());
        if (n == 0 || paso <= 0) return null;
        int dur = Math.min(duracion, l.maxDuracion());
        java.util.ArrayList<Integer> ts = new java.util.ArrayList<>();
        java.util.ArrayList<byte[]> fs = new java.util.ArrayList<>();
        // lo que empieza después del final (no debería pasar) no entra
        for (int i = 0; i < n; i++) {
            int t = i == 0 ? 0 : tiempos[i];
            if (i > 0 && (t <= ts.get(ts.size() - 1) || t >= dur)) continue;
            ts.add(t);
            fs.add(fotogramas.get(i));
        }
        int ultimo = ts.get(ts.size() - 1);
        if (dur <= ultimo) dur = ultimo + 1;
        if (dur < l.minDuracion() || dur > l.maxDuracion()) return null;
        // los huecos demasiado largos, con el fotograma anterior repetido
        int relleno = Math.max(paso, (l.maxHueco() / 2) / paso * paso);
        java.util.ArrayList<Integer> tt = new java.util.ArrayList<>();
        java.util.ArrayList<byte[]> ff = new java.util.ArrayList<>();
        for (int i = 0; i < ts.size(); i++) {
            int t = ts.get(i), hasta = i + 1 < ts.size() ? ts.get(i + 1) : dur;
            tt.add(t);
            ff.add(fs.get(i));
            while (hasta - t > l.maxHueco()) {
                t += relleno;
                tt.add(t);
                ff.add(fs.get(i));
            }
        }
        // ni más fotogramas de los que caben en su duración, ni más bytes de los que se admiten: fuera los del final
        boolean conSonido = sonidoGrabado != null;
        byte[] sonido = sonidoPara(sonidoGrabado, dur, l);
        if (conSonido && sonido == null) return null;
        long bytes = cabecera(tt.size(), conSonido) + (sonido == null ? 0 : sonido.length);
        for (byte[] f : ff) bytes += f.length;
        while (tt.size() > 1 && (tt.size() > l.maxFotogramas(dur) || bytes > maxBytes)) {
            int k = tt.size() - 1;
            bytes -= ff.get(k).length + POR_FOTOGRAMA;
            // el anterior se ve hasta donde empezaba el que se quita (y el sonido se acorta con él)
            dur = tt.get(k);
            tt.remove(k);
            ff.remove(k);
            if (conSonido) {
                bytes -= sonido.length;
                sonido = sonidoPara(sonidoGrabado, dur, l);
                if (sonido == null) return null;
                bytes += sonido.length;
            }
        }
        if (bytes > maxBytes || dur < l.minDuracion()) return null;
        int[] t = new int[tt.size()];
        for (int i = 0; i < t.length; i++) t[i] = tt.get(i);
        return new Armado(t, ff, dur, escribir(ancho, alto, dur, t, ff, sonido));
    }

    /** Arma un vídeo mudo con esos fotogramas (JPEG) y sus tiempos. No comprueba nada: eso es {@link #leer}. */
    public static byte[] escribir(int ancho, int alto, int duracion, int[] tiempos, List<byte[]> fotogramas) {
        return escribir(ancho, alto, duracion, tiempos, fotogramas, null);
    }

    /** Lo mismo, con su sonido ({@link SonidoMvz}) si no es null. */
    public static byte[] escribir(int ancho, int alto, int duracion, int[] tiempos, List<byte[]> fotogramas, byte[] sonido) {
        int n = fotogramas.size();
        boolean conSonido = sonido != null && sonido.length > 0;
        long total = cabecera(n, conSonido) + (conSonido ? sonido.length : 0);
        for (byte[] f : fotogramas) total += f.length;
        ByteBuffer b = ByteBuffer.allocate((int) total);
        b.put(MAGIA);
        b.put((byte) (conSonido ? VERSION_SONIDO : VERSION));
        b.putShort((short) ancho);
        b.putShort((short) alto);
        b.putInt(duracion);
        b.putShort((short) n);
        if (conSonido) b.putInt(sonido.length);
        for (int i = 0; i < n; i++) {
            b.putInt(tiempos[i]);
            b.putInt(fotogramas.get(i).length);
        }
        for (byte[] f : fotogramas) b.put(f);
        if (conSonido) b.put(sonido);
        return b.array();
    }
}
