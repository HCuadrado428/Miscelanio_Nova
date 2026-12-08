package com.miscelanea.client.banco;

import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.chats.ChatsCliente;
import com.miscelanea.client.movil.chats.Gente;
import com.miscelanea.client.movil.ui.Lista;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.chats.Contacto;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Bizum (o enviar un objeto), primer paso: a quién. Sale la agenda (quien lleva móvil), esté conectado o no; para un
 * objeto, solo los conectados (el objeto le llega a las manos).
 */
public class VistaBizum extends Vista {

    /** Si se elige a quién enviarle un objeto (y no un Bizum). */
    private final boolean objeto;

    public VistaBizum() {
        this(false);
    }

    public VistaBizum(boolean objeto) {
        this.objeto = objeto;
    }

    private final Lista lista = new Lista();
    private List<Contacto> gente = List.of();
    private int tics;

    @Override
    public Component titulo() {
        return Component.translatable(objeto ? "banco.miscelanea.objeto.a_quien" : "banco.miscelanea.bizum.a_quien");
    }

    private static void pedirAgenda() {
        MovilCliente.accion(BancoCliente.app(), "agenda", b -> {});
    }

    @Override
    public void alAbrir() {
        pedirAgenda();
    }

    @Override
    public void tic() {
        if (++tics % 40 == 0) pedirAgenda();
    }

    static String estado(Contacto c) {
        return I18n.get(c.conectado() ? "movil.miscelanea.agenda.conectado" : "movil.miscelanea.agenda.desconectado");
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
        gente = objeto ? ChatsCliente.agenda.stream().filter(Contacto::conectado).toList() : ChatsCliente.agenda;
        int alto = H - ABAJO - ARRIBA;
        if (gente.isEmpty()) {
            if (!ChatsCliente.agendaRecibida) return;
            Ui.glifo(g, Ui.G_PERSONA, W / 2 - 4, ARRIBA + 60, Ui.TEXTO2);
            Gente.parrafo(g, Component.translatable("movil.miscelanea.agenda.vacia"), W / 2, ARRIBA + 76, W - 24, Ui.TEXTO2);
            return;
        }
        lista.colocar(0, ARRIBA, W, alto, gente.size() * Gente.FILA + 2);
        boolean dentro = lista.dentro(mx, my);
        lista.dibujar(g, movil, () -> {
            int y = lista.origenY();
            for (Contacto c : gente) {
                if (y + Gente.FILA >= ARRIBA && y <= ARRIBA + alto)
                    Gente.fila(g, c.id(), c.nombre(), false, estado(c), c.conectado() ? Ui.ACENTO : Ui.TEXTO2, y, W - 34, dentro && my >= y && my < y + Gente.FILA);
                y += Gente.FILA;
            }
        });
    }

    @Override
    public boolean clic(double mx, double my, int boton) {
        if (!lista.dentro(mx, my)) return false;
        int i = (int) Math.floor((my - lista.origenY()) / Gente.FILA);
        if (i < 0 || i >= gente.size()) return false;
        Ui.clic();
        movil.reemplazar(objeto ? new VistaObjeto(gente.get(i)) : new VistaBizumImporte(gente.get(i)));
        return true;
    }

    @Override
    public boolean rueda(double mx, double my, double cuanto) {
        return lista.rueda(mx, my, cuanto);
    }

    @Override
    public boolean arrastre(double mx, double my, int boton, double dx, double dy) {
        return lista.arrastre(mx, my, dy);
    }
}
