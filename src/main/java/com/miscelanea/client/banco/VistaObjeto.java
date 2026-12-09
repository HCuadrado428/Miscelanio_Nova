package com.miscelanea.client.banco;

import com.miscelanea.banco.Resultado;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.chats.Gente;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Contacto;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Enviar un objeto (como en el banco de antes de Miscelánea), segundo paso: qué y cuántos. Sale el inventario (las 36
 * casillas); se toca una, se ajusta la cantidad y se envía tocando dos veces. Lo que pasa lo dice el servidor: si a
 * quien recibe no le cabe, no se envía nada.
 */
public class VistaObjeto extends Vista {

    private enum Paso { ELIGIENDO, CONFIRMANDO, ENVIANDO, HECHO }

    private static final int PERSONA_Y = ARRIBA + 1, REJILLA_Y = ARRIBA + 26, CELDA = 19, COLUMNAS = 6, FILAS = 6,
            CANTIDAD_Y = REJILLA_Y + FILAS * CELDA + 3, ENVIAR_Y = H - ABAJO - 20, ENVIAR_H = 18;

    private final Contacto aQuien;
    private int casilla = -1, cantidad = 1;
    private Paso paso = Paso.ELIGIENDO;
    private Resultado error;
    private ItemStack enviado = ItemStack.EMPTY;
    private int resultadosVistos, espera;

    public VistaObjeto(Contacto aQuien) {
        this.aQuien = aQuien;
    }

    @Override
    public Component titulo() {
        return Component.translatable("banco.miscelanea.objeto");
    }

    private static Player yo() {
        return Minecraft.getInstance().player;
    }

    private static ItemStack en(int i) {
        Player p = yo();
        return p == null || i < 0 || i >= p.getInventory().items.size() ? ItemStack.EMPTY : p.getInventory().items.get(i);
    }

    private static boolean vale(ItemStack s) {
        return !s.isEmpty() && !MovilRegistro.esMovil(s);
    }

    private static int celdaX(int i) {
        return (W - COLUMNAS * CELDA) / 2 + (i % COLUMNAS) * CELDA;
    }

    private static int celdaY(int i) {
        return REJILLA_Y + (i / COLUMNAS) * CELDA;
    }

    @Override
    public void tic() {
        ItemStack s = en(casilla);
        if (casilla >= 0 && (!vale(s) || cantidad > s.getCount()) && paso != Paso.ENVIANDO && paso != Paso.HECHO) {
            cantidad = Math.max(1, Math.min(cantidad, s.getCount()));
            if (!vale(s)) casilla = -1;
        }
        if (paso != Paso.ENVIANDO) return;
        if (BancoCliente.resultados != resultadosVistos) {
            Resultado r = BancoCliente.ultimoResultado;
            paso = r == Resultado.HECHO ? Paso.HECHO : Paso.ELIGIENDO;
            error = r == Resultado.HECHO ? null : r;
        } else if (--espera <= 0) paso = Paso.ELIGIENDO;
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
        if (paso == Paso.HECHO) {
            Ui.circulo(g, W / 2, ARRIBA + 40, 16, Ui.ACENTO);
            Ui.glifo(g, Ui.G_OK, W / 2 - 4, ARRIBA + 36, BancoUi.OSCURO);
            Ui.centrado(g, I18n.get("banco.miscelanea.objeto.enviado"), W / 2, ARRIBA + 66, Ui.TEXTO);
            g.renderItem(enviado, W / 2 - 8, ARRIBA + 80);
            g.renderItemDecorations(Ui.fuente(), enviado, W / 2 - 8, ARRIBA + 80);
            Ui.centrado(g, Ui.cortar(I18n.get("banco.miscelanea.bizum.para", aQuien.nombre()), W - 12), W / 2, ARRIBA + 104, Ui.TEXTO2);
            boolean encima = Ui.dentro(mx, my, 6, ENVIAR_Y, W - 12, ENVIAR_H);
            BancoUi.boton(g, 6, ENVIAR_Y, W - 12, ENVIAR_H, I18n.get("banco.miscelanea.bizum.listo"), encima ? BancoUi.TECLA_ENCIMA : BancoUi.TECLA, Ui.TEXTO);
            return;
        }
        Gente.fila(g, aQuien.id(), aQuien.nombre(), false, I18n.get("movil.miscelanea.agenda.conectado"), Ui.ACENTO, PERSONA_Y, W - 34, false);
        for (int i = 0; i < COLUMNAS * FILAS; i++) {
            int x = celdaX(i), y = celdaY(i);
            ItemStack s = en(i);
            boolean sirve = vale(s), encima = sirve && Ui.dentro(mx, my, x, y, CELDA, CELDA);
            Ui.redondo(g, x + 1, y + 1, CELDA - 2, CELDA - 2, 3, i == casilla ? Ui.ACENTO : encima ? BancoUi.TECLA_ENCIMA : BancoUi.TECLA);
            if (s.isEmpty()) continue;
            g.renderItem(s, x + 2, y + 2);
            g.renderItemDecorations(Ui.fuente(), s, x + 2, y + 2);
            // los objetos se dibujan por encima: lo que va encima de ellos, más arriba todavía
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            // el móvil no se puede enviar: se ve apagado
            if (!sirve) Ui.rect(g, x + 1, y + 1, CELDA - 2, CELDA - 2, 0xA00F1419);
            g.pose().popPose();
        }
        ItemStack elegido = en(casilla);
        int y = CANTIDAD_Y;
        if (error != null)
            Ui.centrado(g, Ui.cortar(I18n.get("banco.miscelanea.resultado." + error.name().toLowerCase(java.util.Locale.ROOT)), W - 8), W / 2, y + 3, Ui.ROJO);
        else if (casilla < 0) Ui.centrado(g, Ui.cortar(I18n.get("banco.miscelanea.objeto.elige"), W - 8), W / 2, y + 3, Ui.TEXTO2);
        else {
            Ui.texto(g, Ui.cortar(elegido.getHoverName().getString(), W - 70), 8, y + 3, Ui.TEXTO);
            String n = cantidad + "/" + elegido.getCount();
            boolean menos = Ui.enCirculo(mx, my, W - 52, y + 7, 7), mas = Ui.enCirculo(mx, my, W - 14, y + 7, 7);
            Ui.boton(g, W - 52, y + 7, 7, menos ? BancoUi.TECLA_ENCIMA : BancoUi.TECLA, Ui.G_MENOS, Ui.TEXTO);
            Ui.centrado(g, n, W - 33, y + 3, Ui.TEXTO);
            Ui.boton(g, W - 14, y + 7, 7, mas ? BancoUi.TECLA_ENCIMA : BancoUi.TECLA, Ui.G_MAS, Ui.TEXTO);
        }
        boolean sePuede = casilla >= 0 && vale(elegido), encima = Ui.dentro(mx, my, 6, ENVIAR_Y, W - 12, ENVIAR_H);
        int fondo = !sePuede ? Ui.LINEA : paso == Paso.ELIGIENDO ? Ui.ACENTO : Ui.AMARILLO;
        String rotulo = switch (paso) {
            case CONFIRMANDO -> I18n.get("banco.miscelanea.bizum.confirmar");
            case ENVIANDO -> "...";
            default -> I18n.get("banco.miscelanea.objeto.enviar");
        };
        BancoUi.boton(g, 6, ENVIAR_Y, W - 12, ENVIAR_H, rotulo, encima && sePuede ? BancoUi.aclarar(fondo) : fondo, sePuede ? BancoUi.OSCURO : BancoUi.APAGADO);
    }

    @Override
    public boolean clic(double mx, double my, int boton) {
        if (paso == Paso.HECHO) {
            if (!Ui.dentro(mx, my, 6, ENVIAR_Y, W - 12, ENVIAR_H)) return false;
            Ui.clic();
            movil.atras();
            return true;
        }
        if (paso == Paso.ENVIANDO) return true;
        if (Ui.dentro(mx, my, 6, ENVIAR_Y, W - 12, ENVIAR_H)) {
            if (casilla < 0 || !vale(en(casilla))) return true;
            Ui.clic();
            if (paso == Paso.ELIGIENDO) paso = Paso.CONFIRMANDO;
            else {
                paso = Paso.ENVIANDO;
                resultadosVistos = BancoCliente.resultados;
                espera = 100;
                enviado = en(casilla).copyWithCount(cantidad);
                BancoCliente.objeto(aQuien.id(), casilla, cantidad);
            }
            return true;
        }
        // cualquier otro toque deshace la confirmación
        paso = Paso.ELIGIENDO;
        error = null;
        if (casilla >= 0) {
            int y = CANTIDAD_Y;
            if (Ui.enCirculo(mx, my, W - 52, y + 7, 8)) {
                Ui.clic();
                cantidad = Math.max(1, cantidad - 1);
                return true;
            }
            if (Ui.enCirculo(mx, my, W - 14, y + 7, 8)) {
                Ui.clic();
                cantidad = Math.min(en(casilla).getCount(), cantidad + 1);
                return true;
            }
        }
        for (int i = 0; i < COLUMNAS * FILAS; i++)
            if (Ui.dentro(mx, my, celdaX(i), celdaY(i), CELDA, CELDA) && vale(en(i))) {
                Ui.clic();
                casilla = i;
                cantidad = en(i).getCount();
                return true;
            }
        return false;
    }

    @Override
    public boolean rueda(double mx, double my, double cuanto) {
        if (casilla < 0 || paso == Paso.ENVIANDO || paso == Paso.HECHO) return false;
        cantidad = Math.max(1, Math.min(en(casilla).getCount(), cantidad + (cuanto > 0 ? 1 : -1)));
        return true;
    }
}
