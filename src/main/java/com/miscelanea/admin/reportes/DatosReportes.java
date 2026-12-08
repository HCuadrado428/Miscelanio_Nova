package com.miscelanea.admin.reportes;

import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Los reportes guardados, en {@code data/miscelanea_reportes.dat} dentro del mundo. Los abiertos no se borran nunca; de los
 * cerrados se guardan como mucho los que diga la configuración (los más viejos se van).
 *
 * <p>Como los demás archivos del mod: lleva número de versión, lo que no entiende (en el archivo o en un reporte) se
 * conserva tal cual al volver a guardar, se comprueba al abrirlo y va al disco por tandas, fuera del hilo del servidor
 * ({@link DatosGuardados}).
 *
 * <p>Esta clase solo guarda: quién puede ver o hacer qué está en {@link Reportes}.
 */
public class DatosReportes extends DatosGuardados {

    public static final int VERSION = 1;
    public static final String ARCHIVO = "miscelanea_reportes";

    /** Todos, por su número (de menor a mayor: del más viejo al más nuevo). */
    private final TreeMap<Long, Reporte> reportes = new TreeMap<>();
    private final List<Tag> ilegibles = new ArrayList<>();
    private long siguiente = 1;

    public static DatosReportes de(MinecraftServer servidor) {
        return DatosGuardados.abrir(servidor, ARCHIVO, DatosReportes::new);
    }

    /** Lee un trozo como si viniera del archivo, sin abrir nada (para las pruebas). */
    public static DatosReportes cargar(CompoundTag tag) {
        DatosReportes d = new DatosReportes();
        d.cargarDe(tag);
        return d;
    }

    @Override
    protected int version() {
        return VERSION;
    }

    // ------------------------------------------------------------------ reportes

    /**
     * Apunta un reporte nuevo y, si con él hay más cerrados de la cuenta, se van los cerrados más viejos.
     *
     * @return el reporte, ya con su número
     */
    public Reporte nuevo(long cuando, UUID autor, String autorNombre, int tipo, UUID contra, String contraNombre, boolean contraAdmin,
                         String texto, String foto, String dimension, int x, int y, int z, int topeCerrados) {
        Reporte r = new Reporte(siguiente++, cuando, autor, autorNombre, tipo, contra, contraNombre, contraAdmin, texto, foto, dimension, x, y, z);
        reportes.put(r.n, r);
        recortar(topeCerrados);
        setDirty();
        return r;
    }

    /**
     * Quita los que se cerraron antes (por la hora de cierre, no por el número: uno viejo que se acaba de cerrar se
     * queda) hasta que no haya más de {@code tope} cerrados. Los abiertos no se tocan.
     *
     * @return cuántos se han ido
     */
    public int recortar(int tope) {
        List<Reporte> cerrados = new ArrayList<>();
        for (Reporte r : reportes.values())
            if (r.cerrado()) cerrados.add(r);
        int quitar = cerrados.size() - Math.max(0, tope);
        if (quitar <= 0) return 0;
        cerrados.sort(java.util.Comparator.comparingLong((Reporte r) -> r.cerrado).thenComparingLong(r -> r.n));
        for (int i = 0; i < quitar; i++) reportes.remove(cerrados.get(i).n);
        setDirty();
        return quitar;
    }

    /** El reporte con ese número, o null. */
    public Reporte reporte(long n) {
        return reportes.get(n);
    }

    public Collection<Reporte> todos() {
        return reportes.values();
    }

    /** Hasta {@code cuantos} reportes anteriores al número {@code antesDe} que cumplan eso, del más nuevo al más viejo. */
    public List<Reporte> pagina(Predicate<Reporte> cuales, long antesDe, int cuantos) {
        List<Reporte> l = new ArrayList<>();
        for (Reporte r : reportes.headMap(antesDe, false).descendingMap().values()) {
            if (l.size() >= cuantos) break;
            if (cuales.test(r)) l.add(r);
        }
        return l;
    }

    /** Si hay alguno que cumpla eso anterior al número {@code n}. */
    public boolean hayAntes(Predicate<Reporte> cuales, long n) {
        for (Reporte r : reportes.headMap(n, false).values())
            if (cuales.test(r)) return true;
        return false;
    }

    /** Cuántos cumplen eso. */
    public int cuantos(Predicate<Reporte> cuales) {
        int k = 0;
        for (Reporte r : reportes.values())
            if (cuales.test(r)) k++;
        return k;
    }

    /** Borra los reportes de ese autor (solo para las pruebas). @return cuántos */
    public int borrarDe(UUID autor) {
        int antes = reportes.size();
        reportes.values().removeIf(r -> r.autor.equals(autor));
        if (antes != reportes.size()) setDirty();
        return antes - reportes.size();
    }

    @Override
    protected void leer(CompoundTag tag) {
        DatosReportes d = this;
        long mayor = 0;
        for (Tag t : tag.getList("reportes", Tag.TAG_COMPOUND)) {
            Reporte r = Reporte.cargar((CompoundTag) t);
            if (r == null || d.reportes.containsKey(r.n)) {
                d.ilegibles.add(t.copy());
                continue;
            }
            d.reportes.put(r.n, r);
            mayor = Math.max(mayor, r.n);
        }
        d.siguiente = Math.max(Math.max(1, tag.getLong("siguiente")), mayor + 1);
    }

    @Override
    protected void escribir(CompoundTag tag) {
        tag.putLong("siguiente", siguiente);
        ListTag l = new ListTag();
        for (Tag raro : ilegibles) l.add(raro.copy());
        for (Reporte r : reportes.values()) l.add(r.guardar());
        tag.put("reportes", l);
    }
}
