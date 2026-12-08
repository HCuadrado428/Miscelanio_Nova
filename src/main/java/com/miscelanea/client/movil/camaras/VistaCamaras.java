package com.miscelanea.client.movil.camaras;

import com.miscelanea.client.camaras.CamarasCliente;
import com.miscelanea.client.movil.AppCliente;
import com.miscelanea.client.movil.AppsCliente;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.camaras.AppCamaras;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.util.List;

/**
 * La app Cámaras del móvil (la de vigilancia de Miscelánea, enchufada al móvil nuevo): la imagen en directo de las cámaras
 * de vigilancia, con el mismo reparto de señal que las teles ({@link CamarasCliente}). El móvil se pone de lado para
 * verla grande: todo lo de la app se dibuja girado un cuarto de vuelta (la barra de estado se queda arriba). La imagen va
 * a color, con líneas de barrido, el nombre de la cámara, «REC» y la hora. ◄ ► (o las flechas) cambian de cámara.
 */
public class VistaCamaras extends Vista {

    /** El sitio de la app (todo menos la barra de estado y la de abajo); girado, su ancho es {@link #GW} y su alto {@link #GH}. */
    static final int Y0 = ESTADO, GW = H - ESTADO - ABAJO, GH = W;
    /** Para la prueba en el juego: el canal que se está viendo. */
    public static int canalVisto = -1;

    private int canal = 1;
    /** Si el jugador ya ha cambiado de cámara (si no, se coge la primera de la lista en cuanto llega). */
    private boolean elegido;

    public static void registrar() {
        AppsCliente.registrar(new AppCliente(AppCamaras.APP, Ui.APP_CAMARAS, VistaCamaras::new));
    }

    @Override
    public void alAbrir() {
        List<Integer> l = CamarasCliente.lista();
        canal = l.isEmpty() ? 1 : l.get(0);
        CamarasCliente.pedirLista();
    }

    @Override
    public void alCerrar() {
        canalVisto = -1;
    }

    private void cambiar(int sentido) {
        elegido = true;
        List<Integer> l = CamarasCliente.lista();
        if (l.isEmpty()) {
            canal = Math.max(1, Math.min(99, canal + sentido));
            return;
        }
        int i = l.indexOf(canal);
        if (i < 0) i = sentido > 0 ? -1 : 0;
        canal = l.get(Math.floorMod(i + sentido, l.size()));
    }

    /** De las coordenadas de la vista a las de la app girada (x a lo largo del móvil, y a lo ancho). */
    private static double[] girado(double mx, double my) {
        return new double[]{my - Y0, W - mx};
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
        // la lista llega del servidor después de abrir: hasta que se elija otra, la primera que haya
        List<Integer> l = CamarasCliente.lista();
        if (!elegido && !l.isEmpty() && !l.contains(canal)) canal = l.get(0);
        CamarasCliente.visto(canal);
        CamarasCliente.pedirLista();
        canalVisto = canal;
        Ui.rect(g, 0, Y0, W, GW, 0xFF050807);
        double[] r = girado(mx, my);
        int gx = (int) r[0], gy = (int) r[1];
        g.pose().pushPose();
        // girado un cuarto de vuelta: lo que se dibuja en (x, y) sale en (W - y, Y0 + x)
        g.pose().translate(W, Y0, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(90));
        dibujarGirada(g, gx, gy);
        g.pose().popPose();
    }

    private void dibujarGirada(GuiGraphics g, int mx, int my) {
        int w = GW, h = Math.min(GH, w * 9 / 16), x = 0, y = (GH - h) / 2;
        boolean senal = CamarasCliente.hayEnvio(canal);
        ResourceLocation rl = senal ? CamarasCliente.senal(canal).rl : CamarasCliente.estatica();
        int tw = 128, th = 72;
        if (senal) {
            tw = CamarasCliente.senal(canal).ancho;
            th = CamarasCliente.senal(canal).alto;
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.blit(rl, x, y, w, h, 0, 0, tw, th, tw, th);
        for (int yy = y; yy < y + h; yy += 3) Ui.rect(g, x, yy, w, 1, 0x22000000);
        g.fillGradient(x, y, x + w, y + 14, 0x99000000, 0x00000000);
        g.fillGradient(x, y + h - 22, x + w, y + h, 0x00000000, 0xAA000000);

        // los rótulos
        String nombre = CamarasCliente.nombre(canal);
        String cab = String.format("CAM %02d", canal) + (nombre.isEmpty() ? "" : " " + nombre.toUpperCase(java.util.Locale.ROOT));
        g.drawString(Ui.fuente(), Component.literal(Ui.cortar(cab, w - 70)).withStyle(ChatFormatting.BOLD), 24, y + 5, 0xFFD8F5E4, true);
        if (senal) {
            boolean punto = (Util.getMillis() / 500) % 2 == 0;
            g.drawString(Ui.fuente(), Component.literal("●").withStyle(ChatFormatting.BOLD), w - 36, y + 5, punto ? 0xFFFF3030 : 0xFF601010, true);
            g.drawString(Ui.fuente(), Component.literal("REC").withStyle(ChatFormatting.BOLD), w - 26, y + 5, 0xFFD8F5E4, true);
        } else {
            g.drawCenteredString(Ui.fuente(), Component.translatable("camaras.miscelanea.vista.sin_senal").withStyle(ChatFormatting.BOLD), w / 2, y + h / 2 - 4, 0xFFFFFFFF);
        }
        LocalTime t = LocalTime.now();
        g.drawString(Ui.fuente(), String.format("%02d:%02d:%02d", t.getHour(), t.getMinute(), t.getSecond()), 6, y + h - 12, 0xFFD8F5E4, true);

        // los botones: atrás arriba a la izquierda y ◄ ► abajo
        Ui.circulo(g, 10, 10, 8, 0x90000000);
        Ui.glifo(g, Ui.G_ATRAS, 5, 5, Ui.dentro(mx, my, 0, 0, 18, 18) ? 0xFFFFFFFF : 0xFFCCCCCC);
        int by = GH - 14;
        Ui.circulo(g, w / 2 - 30, by, 8, Ui.dentro(mx, my, w / 2 - 38, by - 8, 16, 16) ? 0xC0333F3A : 0x90000000);
        Ui.glifo(g, Ui.G_ATRAS, w / 2 - 34, by - 4, 0xFFFFFFFF);
        Ui.circulo(g, w / 2 + 30, by, 8, Ui.dentro(mx, my, w / 2 + 22, by - 8, 16, 16) ? 0xC0333F3A : 0x90000000);
        Ui.glifo(g, Ui.G_DERECHA, w / 2 + 26, by - 4, 0xFFFFFFFF);
        Ui.centrado(g, String.format("%02d", canal), w / 2, by - 4, 0xFFD8F5E4);
    }

    @Override
    public boolean clic(double vx, double vy, int boton) {
        double[] r = girado(vx, vy);
        double x = r[0], y = r[1];
        if (Ui.dentro(x, y, 0, 0, 18, 18)) {
            Ui.clic();
            movil.atras();
            return true;
        }
        int by = GH - 14, w = GW;
        if (Ui.dentro(x, y, w / 2 - 38, by - 8, 16, 16)) {
            Ui.clic();
            cambiar(-1);
            return true;
        }
        if (Ui.dentro(x, y, w / 2 + 22, by - 8, 16, 16)) {
            Ui.clic();
            cambiar(1);
            return true;
        }
        return false;
    }

    @Override
    public boolean tecla(int codigo, int escaneo, int modificadores) {
        if (codigo == GLFW.GLFW_KEY_LEFT || codigo == GLFW.GLFW_KEY_A) {
            cambiar(-1);
            return true;
        }
        if (codigo == GLFW.GLFW_KEY_RIGHT || codigo == GLFW.GLFW_KEY_D) {
            cambiar(1);
            return true;
        }
        return false;
    }
}
