package com.miscelanea.movil.datos;

import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que el móvil guarda en el servidor: por cada jugador, un trozo por app. Va en {@code data/miscelanea_movil_nova.dat},
 * aparte del móvil de antes ({@code miscelanea_movil.dat}, que se queda en el disco tal cual: ya no lo lee ni lo escribe
 * nadie, salvo para traer una vez lo de cada uno).
 *
 * <p>Cada app es dueña de su trozo ({@link #app}) y decide qué mete; después de cambiarlo llama a {@link #cambiado()}.
 * La base ({@link DatosGuardados}) pone la versión, conserva lo que no se entiende y lo escribe por tandas. La primera vez
 * que se abre en un mundo con el móvil de antes, se traen los ajustes de cada uno ({@link ImportarAjustes}) y su registro
 * de llamadas ({@link com.miscelanea.movil.llamadas.ImportarHistorial}).
 */
public class DatosMovil extends DatosGuardados {

    public static final int VERSION = 1;
    public static final String ARCHIVO = "miscelanea_movil_nova";

    private final Map<UUID, CompoundTag> jugadores = new HashMap<>();
    /** Lo que guardan los sistemas del móvil que no es de ningún jugador, por sistema. */
    private CompoundTag general = new CompoundTag();
    /** La marca de que ya se han traído los ajustes del móvil de antes (null: aún no). */
    CompoundTag importado;

    public static DatosMovil de(MinecraftServer servidor) {
        DatosMovil d = DatosGuardados.abrir(servidor, ARCHIVO, DatosMovil::new);
        if (d.importado == null && !d.roto()) ImportarAjustes.importar(servidor, d);
        if (!d.roto() && !com.miscelanea.movil.llamadas.ImportarHistorial.hecha(d)) com.miscelanea.movil.llamadas.ImportarHistorial.importar(servidor, d);
        return d;
    }

    /** Lee un trozo como si viniera del archivo (lo hace {@link #de}; las pruebas, a mano). */
    public static DatosMovil desde(CompoundTag tag) {
        DatosMovil d = new DatosMovil();
        d.cargarDe(tag);
        return d;
    }

    /** El trozo de esa app para ese jugador. Si no había, se crea vacío. */
    public CompoundTag app(UUID jugador, String app) {
        CompoundTag suyo = jugadores.computeIfAbsent(jugador, u -> new CompoundTag());
        if (!suyo.contains(app, CompoundTag.TAG_COMPOUND)) suyo.put(app, new CompoundTag());
        return suyo.getCompound(app);
    }

    /** El trozo de un sistema del móvil que no es de ningún jugador (la linterna, por ejemplo). Si no había, vacío. */
    public CompoundTag general(String sistema) {
        if (!general.contains(sistema, CompoundTag.TAG_COMPOUND)) general.put(sistema, new CompoundTag());
        return general.getCompound(sistema);
    }

    /** Si ese jugador tiene algo guardado en esa app (sin crearle nada). */
    public boolean tiene(UUID jugador, String app) {
        CompoundTag suyo = jugadores.get(jugador);
        return suyo != null && suyo.contains(app, CompoundTag.TAG_COMPOUND) && !suyo.getCompound(app).isEmpty();
    }

    /** La marca de la importación de los ajustes viejos, o null si no se ha hecho. */
    public CompoundTag importado() {
        return importado;
    }

    @Override
    protected int version() {
        return VERSION;
    }

    @Override
    protected void leer(CompoundTag tag) {
        CompoundTag js = tag.getCompound("jugadores");
        for (String clave : js.getAllKeys()) {
            try {
                jugadores.put(UUID.fromString(clave), js.getCompound(clave).copy());
            } catch (IllegalArgumentException e) {
                // no es un jugador: se queda en lo que venía en el archivo y vuelve a él tal cual
            }
        }
        general = tag.getCompound("general").copy();
        importado = tag.contains("importado", CompoundTag.TAG_COMPOUND) ? tag.getCompound("importado").copy() : null;
    }

    @Override
    protected void escribir(CompoundTag tag) {
        CompoundTag js = tag.getCompound("jugadores");
        jugadores.forEach((id, suyo) -> js.put(id.toString(), suyo.copy()));
        tag.put("jugadores", js);
        if (!general.isEmpty()) tag.put("general", general.copy());
        if (importado != null) tag.put("importado", importado.copy());
    }
}
