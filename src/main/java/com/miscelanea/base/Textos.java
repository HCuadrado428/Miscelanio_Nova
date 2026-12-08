package com.miscelanea.base;

import net.minecraft.SharedConstants;

/**
 * Textos que llegan de un cliente (nombres, mensajes, conceptos): lo que aprendió Nova 3 para que no se cuele nada raro.
 * Todo lo que escribe un jugador y se guarda o se enseña a otros pasa por {@link #limpiar}.
 */
public final class Textos {

    private Textos() {}

    /**
     * Deja un texto que viene de un cliente listo para guardarlo: sin espacios (ni nada que no se vea) alrededor.
     *
     * @return el texto, o null si no vale: lleva letras que el chat no admite (saltos de línea, códigos de color «§»...)
     * o caracteres de formato (los de ancho cero, que sirven para que dos nombres distintos parezcan el mismo), es más
     * largo que {@code maximo}, no tiene nada que se vea o está vacío sin poder estarlo
     */
    public static String limpiar(String texto, int maximo, boolean puedeEstarVacio) {
        if (texto == null) return null;
        for (int i = 0; i < texto.length(); i++)
            if (!SharedConstants.isAllowedChatCharacter(texto.charAt(i))) return null;
        String t = texto.strip();
        if (t.isEmpty()) return puedeEstarVacio ? "" : null;
        if (t.codePoints().anyMatch(Textos::esDeFormato)) return null;
        // fuera lo que no se ve al principio y al final; si no queda nada, eran solo huecos
        int desde = 0, hasta = t.length();
        while (desde < hasta && !seVe(t.codePointAt(desde))) desde += Character.charCount(t.codePointAt(desde));
        while (hasta > desde && !seVe(t.codePointBefore(hasta))) hasta -= Character.charCount(t.codePointBefore(hasta));
        t = t.substring(desde, hasta);
        if (t.isEmpty()) return puedeEstarVacio ? "" : null;
        if (t.length() > maximo) return null;
        return t;
    }

    private static boolean esDeFormato(int letra) {
        int tipo = Character.getType(letra);
        return tipo == Character.FORMAT || tipo == Character.CONTROL || tipo == Character.PRIVATE_USE || tipo == Character.UNASSIGNED
                || tipo == Character.SURROGATE || tipo == Character.LINE_SEPARATOR || tipo == Character.PARAGRAPH_SEPARATOR;
    }

    /**
     * Si esa letra pinta algo en pantalla. No lo hacen los espacios (hay muchos más que el de la barra), los caracteres
     * de formato, los acentos sueltos ni unos cuantos «rellenos» que el juego dibuja como un hueco.
     */
    public static boolean seVe(int letra) {
        if (Character.isWhitespace(letra) || Character.isSpaceChar(letra) || esDeFormato(letra)) return false;
        int tipo = Character.getType(letra);
        if (tipo == Character.NON_SPACING_MARK || tipo == Character.ENCLOSING_MARK || tipo == Character.COMBINING_SPACING_MARK) return false;
        return switch (letra) {
            case 0x2800, 0x3164, 0x115F, 0x1160, 0xFFA0, 0x034F, 0x17B4, 0x17B5, 0x180B, 0x180C, 0x180D -> false;
            default -> true;
        };
    }

    /** Si la condición no se cumple, la acción se da por mala: el {@link Canal} la ignora y la apunta en el registro. */
    public static void exigir(boolean condicion, String que) {
        if (!condicion) throw new IllegalArgumentException(que);
    }
}
