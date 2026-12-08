package com.miscelanea.movil.viejo;

import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;

/**
 * Puente hasta {@code nova-movil-3}: la app del móvil de antes que aún no se ha rehecho (las llamadas) sale en la
 * pantalla de inicio nueva como una app más,
 * con su interruptor {@code movil.<id>.activa}. Al tocarlas se abre su pantalla de siempre, que sigue hablando con el
 * servidor por el canal viejo ({@link MovilRed}, {@link MovilServidor}). Los ids son los que usará cada app al
 * rehacerse, para que el interruptor no cambie de nombre: la rama que rehaga una app quita aquí su línea.
 */
public final class AppsViejas {

    private AppsViejas() {}

    public static final AppMovil LLAMADAS = Apps.registrar(new AppMovil("llamadas", 2));

    /** Basta con llamarlo para que las apps queden registradas. */
    public static void cargar() {}

    /** Si esa app está activa en el servidor (su único interruptor es {@code movil.<id>.activa}). */
    public static boolean activa(AppMovil app) {
        return Apps.activa(app.id());
    }
}
