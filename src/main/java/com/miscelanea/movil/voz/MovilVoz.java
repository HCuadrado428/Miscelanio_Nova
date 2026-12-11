package com.miscelanea.movil.voz;

/**
 * Puente con Simple Voice Chat sin tocar su API (para que el mod cargue sin él), para las notas de voz, el sonido de los
 * vídeos y la mesa de DJ: el códec Opus y el micro del jugador local. Lo rellena el plugin {@link MovilVozPlugin}, que el
 * voicechat descubre solo si está instalado. Lo de las llamadas (a quién se reenvía la voz) está en
 * {@link com.miscelanea.movil.llamadas.Voz}.
 */
public final class MovilVoz {
    private MovilVoz() {}

    // ------------------------------------------------------------------ notas de voz (cliente)
    /** Codificador Opus (48 kHz, mono, tramas de 960 muestras). */
    public interface Codificador {
        byte[] codificar(short[] pcm);

        void cerrar();
    }

    public interface Decodificador {
        short[] decodificar(byte[] opus);

        void cerrar();
    }

    /** Los pone el plugin del voicechat al iniciarse (en el cliente y en el servidor). */
    public static volatile java.util.function.Supplier<Codificador> nuevoCodificador;
    public static volatile java.util.function.Supplier<Decodificador> nuevoDecodificador;
    /** Como {@link #nuevoCodificador} pero ajustado para música en vez de para voz (lo usa la mesa de DJ); puede faltar. */
    public static volatile java.util.function.Supplier<Codificador> nuevoCodificadorMusica;
    /**
     * Mientras se graba una nota de voz, el plugin le pasa aquí cada trama del micro del jugador local (desde el hilo del
     * micro del voicechat: el receptor tiene que ser seguro entre hilos).
     */
    public static volatile java.util.function.Consumer<short[]> microCliente;

    // ------------------------------------------------------------------ el micro de este cliente (lo pone el plugin)
    /**
     * Cómo deja Simple Voice Chat grabar el micro ahora: {@link #MICRO_NADA} (desactivado, silenciado con activación por
     * voz o pulsar para hablar sin conexión de voz: no se graba nada), {@link #MICRO_SVC} (conectado: solo lo que él
     * transmite, que ya respeta pulsar para hablar y el silencio) o {@link #MICRO_PROPIO} (sin conexión de voz, con
     * activación por voz y sin silenciar: se puede abrir su micro). Lo pone el plugin al conectarse; null si no se sabe.
     */
    public static final int MICRO_NADA = 0, MICRO_SVC = 1, MICRO_PROPIO = 2;
    public static volatile java.util.function.IntSupplier estadoMicro;
    /** El micro que tiene elegido en Simple Voice Chat ("" = el de siempre del sistema). */
    public static volatile java.util.function.Supplier<String> dispositivoMicro;

    public static boolean codecDisponible() {
        return nuevoCodificador != null && nuevoDecodificador != null;
    }
}
