package com.miscelanea.movil.apps;

import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * La app Ajustes: el fondo de pantalla, el tono de llamada (el general y uno para cada contacto, si se quiere) y el modo
 * silencio. Se guarda en el servidor, así que te sigue de un PC a otro.
 */
public final class Ajustes {

    private Ajustes() {}

    public static final AppMovil APP = Apps.registrar(new AppMovil("ajustes", 90));

    /** Cuántos fondos de pantalla y cuántos tonos de llamada hay. */
    public static final int FONDOS = 4, TONOS = 6;
    /** Para cuántos contactos, como mucho, se guarda un tono propio. */
    public static final int MAX_TONOS_CONTACTO = 200;
    /** Sin tono propio: suena el general. */
    public static final int TONO_GENERAL = -1;
    public static final String FONDO = "fondo", TONO = "tono", SILENCIO = "silencio", TONOS_CONTACTO = "tonos";

    /**
     * Lo que se hace después de cambiar los ajustes de alguien. Lo usan las llamadas (el móvil de antes, hasta que
     * lleguen las nuevas) para enterarse del tono y del silencio. Quien lo cambie encadena con lo que hubiera.
     */
    public static Consumer<ServerPlayer> alCambiar = j -> {};

    public static void registrar() {
        MovilRed.alRecibir(APP.id(), "fondo", (j, datos) -> ponerFondo(j, datos.readVarInt()));
        MovilRed.alRecibir(APP.id(), "tono", (j, datos) -> ponerTono(j, datos.readVarInt()));
        MovilRed.alRecibir(APP.id(), "silencio", (j, datos) -> ponerSilencio(j, datos.readBoolean()));
        MovilRed.alRecibir(APP.id(), "tono_contacto", (j, datos) -> ponerTonoContacto(j, datos.readUUID(), datos.readVarInt()));
    }

    private static CompoundTag suyos(ServerPlayer j) {
        return DatosMovil.de(j.server).app(j.getUUID(), APP.id());
    }

    private static void guardado(ServerPlayer j) {
        DatosMovil.de(j.server).cambiado();
        Movil.enviarDatos(j, APP.id());
        alCambiar.accept(j);
    }

    public static int fondo(ServerPlayer j) {
        return suyos(j).getInt(FONDO);
    }

    public static int tono(ServerPlayer j) {
        return suyos(j).getInt(TONO);
    }

    public static boolean silencio(ServerPlayer j) {
        return suyos(j).getBoolean(SILENCIO);
    }

    /** El tono que ese jugador ha puesto a ese contacto, o {@link #TONO_GENERAL}. */
    public static int tonoDe(ServerPlayer j, UUID contacto) {
        CompoundTag t = suyos(j).getCompound(TONOS_CONTACTO);
        return t.contains(contacto.toString()) ? t.getInt(contacto.toString()) : TONO_GENERAL;
    }

    /** Cambia el fondo. Un fondo que no existe se ignora. */
    public static boolean ponerFondo(ServerPlayer j, int cual) {
        if (cual < 0 || cual >= FONDOS) return false;
        suyos(j).putInt(FONDO, cual);
        guardado(j);
        return true;
    }

    /** Cambia el tono general. Un tono que no existe se ignora. */
    public static boolean ponerTono(ServerPlayer j, int cual) {
        if (cual < 0 || cual >= TONOS) return false;
        suyos(j).putInt(TONO, cual);
        guardado(j);
        return true;
    }

    public static boolean ponerSilencio(ServerPlayer j, boolean si) {
        suyos(j).putBoolean(SILENCIO, si);
        guardado(j);
        return true;
    }

    /**
     * Pone (o quita, con {@link #TONO_GENERAL}) el tono de un contacto. Solo se guardan {@link #MAX_TONOS_CONTACTO}:
     * pasado ese número no se añaden más (sí se pueden cambiar o quitar los que hay).
     */
    public static boolean ponerTonoContacto(ServerPlayer j, UUID contacto, int cual) {
        if (contacto == null || contacto.equals(j.getUUID()) || cual < TONO_GENERAL || cual >= TONOS) return false;
        CompoundTag yo = suyos(j);
        CompoundTag t = yo.getCompound(TONOS_CONTACTO);
        String clave = contacto.toString();
        if (cual == TONO_GENERAL) t.remove(clave);
        else {
            if (!t.contains(clave) && t.size() >= MAX_TONOS_CONTACTO) return false;
            t.putInt(clave, cual);
        }
        if (t.isEmpty()) yo.remove(TONOS_CONTACTO);
        else yo.put(TONOS_CONTACTO, t);
        guardado(j);
        return true;
    }
}
