package com.miscelanea;

import com.miscelanea.admin.Creativo;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.Vanish;
import com.miscelanea.admin.eventos.carrera.Premio;
import com.miscelanea.banco.Banco;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.pociones.Pociones;

/**
 * Donde se juntan los sistemas que vienen de Nova 3 (el móvil, el panel de admins y las pociones). Cada uno deja sus
 * ganchos con un valor por defecto que no depende de los demás; aquí se enchufan entre ellos, una vez, al preparar el
 * mod (como las líneas del final de {@code Nova3.onInitialize}). Lo de cliente está en
 * {@code client.EnchufesCliente}.
 */
public final class Enchufes {

    private Enchufes() {}

    private static boolean hecho;

    public static synchronized void enchufar() {
        if (hecho) return;
        hecho = true;

        // ---- panel ↔ banco: los premios en dinero de la búsqueda y la carrera van al banco nuevo. Quién puede darlos
        // (solo un op), el tope por puesto y el diario los mira el panel; el banco apunta el movimiento con su autor
        Premio.banco = (j, cuanto, concepto, autor) -> Banco.mover(j.server, j.getUUID(), cuanto, concepto, autor);

        // ---- panel ↔ móvil: las reglas del vanish. Quien está en vanish sigue en la agenda, pero se le ve desconectado
        // (salvo quien puede verle) y su móvil se queda como estaba al entrar en vanish; nadie le abre un chat nuevo (él
        // sí puede abrirlos) y los chats que ya existían siguen funcionando
        Chats.permisoAbrir = Chats.permisoAbrir.and(Vanish::dejaAbrirChat);
        Agenda.verConectado = Agenda.verConectado.and((para, quien) -> !Vanish.esta(quien) || Vanish.puedeVer(para));
        Agenda.comoDesconectado = Agenda.comoDesconectado.or(quien -> Vanish.esta(quien));

        // ---- panel ↔ pociones: quién está en vanish y quién es admin, y las pociones de admin fuera del creativo de
        // los rangos (espejismo, sed de sangre, fantasma, camaleón y visión térmica, en todas sus formas)
        Pociones.enVanish = Pociones.enVanish.or(j -> Vanish.esta(j));
        Pociones.esAdmin = j -> Panel.esOp.test(j) || !Panel.secciones(j).isEmpty();
        Creativo.vetar(Pociones::vetadaEnCreativo);

        // ---- panel ↔ móvil (nova-panel-2): la moderación (congelar, silenciar, quitar el móvil, leer chats...) y los
        // reportes con la app Ayuda. Cada uno engancha lo suyo en el móvil, el panel y la red; los reportes van después
        // de la moderación (su puerta de las fotos va delante de la de la sección Móvil)
        com.miscelanea.admin.moderar.Moderacion.registrar();
        com.miscelanea.admin.reportes.Reportes.registrar();
    }
}
