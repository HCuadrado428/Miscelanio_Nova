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

    public static boolean codecDisponible() {
        return nuevoCodificador != null && nuevoDecodificador != null;
    }
}
