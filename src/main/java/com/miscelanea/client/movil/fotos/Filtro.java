package com.miscelanea.client.movil.fotos;

/**
 * Los filtros de la cámara. Se aplican a la foto ya hecha (sobre sus píxeles, fuera del hilo del juego) y a la previa
 * pequeña que enseña el visor ({@link PreviaFiltro}). Los siete primeros son los de Nova 3; los cuatro últimos (visión nocturna, 8 bits,
 * Game Boy y térmica) son los que tenía la cámara de Miscelánea y Nova 3 no.
 */
public enum Filtro {
    NORMAL(0xFFEAEFF3), BYN(0xFF9A9A9A), SEPIA(0xFFB08A5E), VIVO(0xFFEF4B8B), CALIDO(0xFFF5A24C), FRIO(0xFF4EA4F6), ANTIGUO(0xFFC9B48A),
    NOCTURNA(0xFF4CD964), OCHO_BITS(0xFFE05050), GAMEBOY(0xFF8BAC0F), TERMICA(0xFFF5D23C);

    /** Los cuatro verdes de la Game Boy, del más oscuro al más claro. */
    private static final int[] GAMEBOY_COLORES = {0x0F380F, 0x306230, 0x8BAC0F, 0x9BBC0F};

    /** Los cuatro verdes de la Game Boy ({@code 0xRRGGBB}), para la prueba en el juego. */
    public static int[] paletaGameboy() {
        return GAMEBOY_COLORES.clone();
    }

    /** Un color que lo representa (la bolita de la elección). */
    public final int muestra;

    Filtro(int muestra) {
        this.muestra = muestra;
    }

    public String clave() {
        return "movil.miscelanea.camara.filtro." + name().toLowerCase();
    }

    public Filtro mover(int cuanto) {
        Filtro[] todos = values();
        return todos[Math.floorMod(ordinal() + cuanto, todos.length)];
    }

    private static int c(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    /** Un número al azar (0 a 1) que depende solo de la semilla y del píxel: el grano no cambia de un sitio a otro. */
    private static double azar(long s, int x, int y) {
        long n = s * 6364136223846793005L + x * 73856093L + y * 19349663L;
        n ^= n >>> 29;
        n *= 0xBF58476D1CE4E5B9L;
        n ^= n >>> 32;
        return (n & 0xFFFF) / 65535.0;
    }

    /** La media de cada cuadro de {@code t}×{@code t} píxeles (para los píxeles gordos). */
    private static void pixelar(int[] px, int w, int h, int t) {
        if (t <= 1) return;
        for (int by = 0; by < h; by += t)
            for (int bx = 0; bx < w; bx += t) {
                long sr = 0, sg = 0, sb = 0;
                int n = 0;
                for (int y = by; y < Math.min(h, by + t); y++)
                    for (int x = bx; x < Math.min(w, bx + t); x++) {
                        int p = px[y * w + x];
                        sr += (p >> 16) & 0xFF;
                        sg += (p >> 8) & 0xFF;
                        sb += p & 0xFF;
                        n++;
                    }
                int c = (int) ((sr / n) << 16 | (sg / n) << 8 | (sb / n));
                for (int y = by; y < Math.min(h, by + t); y++)
                    for (int x = bx; x < Math.min(w, bx + t); x++) px[y * w + x] = c;
            }
    }

    /** Aplica el filtro a esos píxeles (0xRRGGBB, fila a fila), sobre ellos mismos. */
    public void aplicar(int[] px, int w, int h) {
        if (this == NORMAL) return;
        // los píxeles gordos van antes que los colores (los cuadros, del tamaño que se veía en el móvil de antes)
        if (this == OCHO_BITS) pixelar(px, w, h, Math.max(2, w / 45));
        if (this == GAMEBOY) pixelar(px, w, h, Math.max(1, w / 80));
        long semilla = 0x5EED1234L;
        double cx = (w - 1) / 2.0, cy = (h - 1) / 2.0, radio = Math.sqrt(cx * cx + cy * cy);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x, p = px[i];
                double r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                double l = 0.299 * r + 0.587 * g + 0.114 * b;
                double nr, ng, nb;
                switch (this) {
                    case BYN -> {
                        double v = (l - 128) * 1.12 + 128;
                        nr = ng = nb = v;
                    }
                    case SEPIA -> {
                        nr = 0.393 * r + 0.769 * g + 0.189 * b;
                        ng = 0.349 * r + 0.686 * g + 0.168 * b;
                        nb = 0.272 * r + 0.534 * g + 0.131 * b;
                    }
                    case VIVO -> {
                        double s = 1.4;
                        nr = ((l + (r - l) * s) - 128) * 1.08 + 128;
                        ng = ((l + (g - l) * s) - 128) * 1.08 + 128;
                        nb = ((l + (b - l) * s) - 128) * 1.08 + 128;
                    }
                    case CALIDO -> {
                        nr = r * 1.08 + 10;
                        ng = g * 1.02 + 4;
                        nb = b * 0.86;
                    }
                    case FRIO -> {
                        nr = r * 0.88;
                        ng = g * 1.0 + 3;
                        nb = b * 1.08 + 14;
                    }
                    case NOCTURNA -> {
                        // verde, aclarada, con grano, líneas y las esquinas oscuras
                        double k = Math.pow(Math.min(1, l / 255.0 * 1.6 + 0.04), 0.55);
                        k += (azar(semilla, x, y) - 0.5) * 0.16;
                        if (y % 2 == 0) k *= 0.78;
                        double dx = x - cx, dy = y - cy, d = Math.sqrt(dx * dx + dy * dy) / radio;
                        k *= Math.max(0.15, 1 - d * d * 0.9);
                        nr = k * 0.25 * 255;
                        ng = k * 1.05 * 255;
                        nb = k * 0.3 * 255;
                    }
                    case OCHO_BITS -> {
                        nr = Math.round(r / 255.0 * 3) / 3.0 * 255;
                        ng = Math.round(g / 255.0 * 3) / 3.0 * 255;
                        nb = Math.round(b / 255.0 * 2) / 2.0 * 255;
                    }
                    case GAMEBOY -> {
                        // cuatro verdes, con un poco de trama para que no se vean bandas
                        double tr = (x + y) % 2 == 0 ? 0.06 : -0.06;
                        double v = (l / 255.0 - 0.5) * 1.2 + 0.5 + tr;
                        int c = GAMEBOY_COLORES[Math.max(0, Math.min(3, (int) (v * 4)))];
                        nr = (c >> 16) & 0xFF;
                        ng = (c >> 8) & 0xFF;
                        nb = c & 0xFF;
                    }
                    case TERMICA -> {
                        // de negro a azul, morado, rojo, amarillo y blanco según lo claro que es
                        double t = (l / 255.0 - 0.5) * 1.3 + 0.5;
                        nr = Math.min(1, Math.max(0, t * 2.2 - 0.35)) * 255;
                        ng = Math.min(1, Math.max(0, t * 2.4 - 1.3)) * 255;
                        nb = (t < 0.45 ? 0.25 + t * 1.3 : Math.max(0, 0.83 - (t - 0.45) * 2.6) + Math.max(0, (t - 0.9) * 8)) * 255;
                    }
                    default -> {
                        // antiguo: medio desteñido, amarillento, con los negros lavados y las esquinas oscuras
                        double sr = 0.393 * r + 0.769 * g + 0.189 * b, sg = 0.349 * r + 0.686 * g + 0.168 * b, sb = 0.272 * r + 0.534 * g + 0.131 * b;
                        nr = (r * 0.35 + sr * 0.65) * 0.82 + 30;
                        ng = (g * 0.35 + sg * 0.65) * 0.82 + 24;
                        nb = (b * 0.35 + sb * 0.65) * 0.78 + 14;
                        double dx = x - cx, dy = y - cy, d = Math.sqrt(dx * dx + dy * dy) / radio;
                        double sombra = 1 - 0.45 * Math.max(0, d - 0.45) / 0.55;
                        nr *= sombra;
                        ng *= sombra;
                        nb *= sombra;
                    }
                }
                px[i] = (c(nr) << 16) | (c(ng) << 8) | c(nb);
            }
    }
}
