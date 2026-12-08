package com.miscelanea.client.banco;

import com.miscelanea.banco.Movimiento;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.chats.Gente;
import com.miscelanea.client.movil.ui.Lista;
import com.miscelanea.client.movil.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * La app Banco: el saldo en grande, el botón de Bizum y debajo los movimientos, que se van pidiendo por páginas al
 * bajar. Aquí no se toca efectivo: eso es cosa del cajero.
 */
public class VistaBanco extends Vista {

    /** El glifo de enviar un objeto (la caja). */
    private static final int G_REGALO = 40;

    private static final int TARJETA_Y = ARRIBA + 5, TARJETA_H = 50, BIZUM_Y = TARJETA_Y + TARJETA_H + 5, BIZUM_H = 18,
            ROTULO_Y = BIZUM_Y + BIZUM_H + 8, LISTA_Y = ROTULO_Y + 9, FILA = 26;

    private final Lista lista = new Lista();
    private List<Movimiento> orden = List.of();

    @Override
    public Component titulo() {
        return Component.translatable("movil.miscelanea.app.banco");
    }

    @Override
    public void alAbrir() {
        MovilCliente.accion(BancoCliente.app(), "estado", b -> {});
        MovilCliente.accion(BancoCliente.app(), "visto", b -> {});
        BancoCliente.pedirHistorial();
    }

    @Override
    public void tic() {
        // el saldo ha cambiado (un Bizum, el cajero): el historial que se tenía ya no vale
        if (BancoCliente.historialViejo && !BancoCliente.pidiendo()) {
            BancoCliente.pedirHistorial();
            if (BancoCliente.sinVer > 0) MovilCliente.accion(BancoCliente.app(), "visto", b -> {});
        }
        // al llegar abajo se pide la página siguiente (arriba del todo no: la lista aún puede estar sin colocar)
        if (BancoCliente.hayMas && lista.alFinal() && !lista.alPrincipio()) BancoCliente.pedirMas();
    }

    private static boolean esObjeto(Movimiento m) {
        return m.tipo().equals(Movimiento.OBJETO_ENVIADO) || m.tipo().equals(Movimiento.OBJETO_RECIBIDO);
    }

    private static void fila(GuiGraphics g, Movimiento m, int y) {
        boolean objeto = esObjeto(m);
        boolean entra = objeto ? m.tipo().equals(Movimiento.OBJETO_RECIBIDO) : m.cantidad() >= 0;
        boolean persona = m.tipo().equals(Movimiento.ENVIADO) || m.tipo().equals(Movimiento.RECIBIDO) || objeto;
        int cy = y + FILA / 2;
        if (objeto) {
            // un objeto: quién, qué y la flecha de si sale o entra (no mueve dinero)
            Gente.avatar(g, m.otro(), m.nombre(), false, 15, cy, 9, false);
            Ui.glifo(g, entra ? BancoUi.G_ENTRA : BancoUi.G_SALE, W - 16, y + 5, entra ? Ui.ACENTO : Ui.TEXTO2);
            Ui.texto(g, Ui.cortar(BancoUi.titulo(m), W - 30 - 22), 30, y + 5, Ui.TEXTO);
            String hora = BancoUi.cuando(m.cuando());
            Ui.mini(g, hora, W - 7 - Ui.anchoMini(hora), y + 17, Ui.TEXTO2);
            Ui.texto(g, Ui.cortar(m.concepto(), W - 30 - 7 - Ui.anchoMini(hora) - 4), 30, y + 15, Ui.TEXTO2);
            Ui.rect(g, 30, y + FILA - 1, W - 30, 1, Ui.LINEA);
            return;
        }
        if (persona) Gente.avatar(g, m.otro(), m.nombre(), false, 15, cy, 9, false);
        else Ui.boton(g, 15, cy, 9, Ui.TARJETA, m.tipo().equals(Movimiento.AJUSTE) ? BancoUi.G_CAMBIO : entra ? BancoUi.G_ENTRA : BancoUi.G_SALE,
                entra ? Ui.ACENTO : Ui.TEXTO2);
        String importe = (entra ? "+" : "-") + BancoUi.importe(Math.abs(m.cantidad()));
        int anchoImporte = BancoUi.anchoImporte(importe, 1);
        BancoUi.importeADerecha(g, importe, W - 7, y + 5, 1, entra ? Ui.ACENTO : Ui.TEXTO);
        Ui.texto(g, Ui.cortar(BancoUi.titulo(m), W - 30 - 7 - anchoImporte - 4), 30, y + 5, Ui.TEXTO);
        String hora = BancoUi.cuando(m.cuando());
        Ui.mini(g, hora, W - 7 - Ui.anchoMini(hora), y + 17, Ui.TEXTO2);
        String debajo = !m.concepto().isEmpty() ? m.concepto()
                : I18n.get(persona ? (entra ? "banco.miscelanea.mov.recibido" : "banco.miscelanea.mov.enviado") : "banco.miscelanea.mov.cajero");
        // el título es corto («Ajuste», «Traspaso») para que quepa junto al importe; lo demás va debajo
        if (m.tipo().equals(Movimiento.AJUSTE) && m.concepto().isEmpty()) debajo = I18n.get("banco.miscelanea.mov.ajuste_debajo");
        if (m.tipo().equals(Movimiento.TRASPASO)) debajo = I18n.get("banco.miscelanea.mov.traspaso_debajo");
        if (m.tipo().equals(Movimiento.FICHAS)) debajo = I18n.get("banco.miscelanea.mov.cajero");
        Ui.texto(g, Ui.cortar(debajo, W - 30 - 7 - Ui.anchoMini(hora) - 4), 30, y + 15, Ui.TEXTO2);
        Ui.rect(g, 30, y + FILA - 1, W - 30, 1, Ui.LINEA);
    }

    /** Si se pueden enviar objetos (lo dice el servidor con el estado). */
    private static boolean conObjetos() {
        return BancoCliente.objetos;
    }

    private static int anchoBizum() {
        return conObjetos() ? W - 12 - BIZUM_H - 4 : W - 12;
    }

    private boolean encimaBizum(double mx, double my) {
        return Ui.dentro(mx, my, 6, BIZUM_Y, anchoBizum(), BIZUM_H);
    }

    private boolean encimaObjeto(double mx, double my) {
        return conObjetos() && Ui.dentro(mx, my, W - 6 - BIZUM_H, BIZUM_Y, BIZUM_H, BIZUM_H);
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
        // el saldo, lo más grande que quepa
        Ui.redondo(g, 6, TARJETA_Y, W - 12, TARJETA_H, 6, Ui.TARJETA);
        Ui.miniCentrado(g, I18n.get("banco.miscelanea.saldo"), W / 2, TARJETA_Y + 7, Ui.TEXTO2);
        String saldo = BancoUi.importe(BancoCliente.saldo);
        int escala = BancoUi.escalaQueCabe(saldo, W - 24, 2);
        BancoUi.importeCentrado(g, saldo, W / 2, TARJETA_Y + (escala == 2 ? 17 : 21), escala, Ui.TEXTO);
        Ui.miniCentrado(g, Ui.cortarMini(I18n.get("banco.miscelanea.queda_hoy", BancoUi.importe(BancoCliente.quedaHoy)), W - 20), W / 2, TARJETA_Y + 39, Ui.TEXTO2);

        boolean encima = encimaBizum(mx, my);
        int anchoB = anchoBizum();
        Ui.redondo(g, 6, BIZUM_Y, anchoB, BIZUM_H, 6, encima ? BancoUi.aclarar(Ui.ACENTO) : Ui.ACENTO);
        String bizum = I18n.get("banco.miscelanea.bizum.hacer");
        int ancho = Ui.ancho(bizum) + 13;
        Ui.glifo(g, Ui.G_ENVIAR, 6 + anchoB / 2 - ancho / 2, BIZUM_Y + 5, BancoUi.OSCURO);
        Ui.texto(g, bizum, 6 + anchoB / 2 - ancho / 2 + 13, BIZUM_Y + 5, BancoUi.OSCURO);
        if (conObjetos()) {
            // enviar un objeto del inventario
            boolean encimaO = encimaObjeto(mx, my);
            Ui.redondo(g, W - 6 - BIZUM_H, BIZUM_Y, BIZUM_H, BIZUM_H, 6, encimaO ? BancoUi.TECLA_ENCIMA : BancoUi.TECLA);
            Ui.glifo(g, G_REGALO, W - 6 - BIZUM_H / 2 - 4, BIZUM_Y + 5, Ui.TEXTO);
        }

        Ui.mini(g, I18n.get("banco.miscelanea.movimientos"), 8, ROTULO_Y, Ui.TEXTO2);
        orden = new ArrayList<>(BancoCliente.MOVIMIENTOS.values());
        int alto = H - ABAJO - LISTA_Y;
        if (orden.isEmpty()) {
            if (BancoCliente.historialRecibido)
                Gente.parrafo(g, Component.translatable("banco.miscelanea.sin_movimientos"), W / 2, LISTA_Y + 22, W - 24, Ui.TEXTO2);
            return;
        }
        lista.colocar(0, LISTA_Y, W, alto, orden.size() * FILA + (BancoCliente.hayMas ? 12 : 0));
        lista.dibujar(g, movil, () -> {
            int y = lista.origenY();
            for (Movimiento m : orden) {
                if (y + FILA >= LISTA_Y && y <= LISTA_Y + alto) fila(g, m, y);
                y += FILA;
            }
            if (BancoCliente.hayMas) Ui.miniCentrado(g, "...", W / 2, y + 3, Ui.TEXTO2);
        });
    }

    @Override
    public boolean clic(double mx, double my, int boton) {
        if (encimaBizum(mx, my)) {
            Ui.clic();
            movil.abrir(new VistaBizum());
            return true;
        }
        if (encimaObjeto(mx, my)) {
            Ui.clic();
            movil.abrir(new VistaBizum(true));
            return true;
        }
        return false;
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
