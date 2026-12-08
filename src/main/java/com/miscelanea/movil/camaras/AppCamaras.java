package com.miscelanea.movil.camaras;

import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;

/**
 * La app Cámaras del móvil (lo de Miscelánea que Nova 3 no tiene): la imagen en directo de las cámaras de vigilancia
 * ({@code com.miscelanea.camaras}), con el mismo reparto de señal que las teles y los monitores. El sistema de cámaras no
 * se toca: el móvil solo pone su app (con su interruptor {@code movil.camaras.activa}) y la vista en el cliente
 * ({@code client.movil.camaras.VistaCamaras}).
 */
public final class AppCamaras {

    private AppCamaras() {}

    public static final AppMovil APP = Apps.registrar(new AppMovil("camaras", 30));
}
