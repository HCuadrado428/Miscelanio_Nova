package com.miscelanea.client.movil.llamadas;

import com.miscelanea.client.movil.MovilScreen;
import com.miscelanea.client.movil.chats.Gente;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.llamadas.EstadoLlamada;
import com.miscelanea.movil.llamadas.Llamadas;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/**
 * Lo que se ve de una llamada con el móvil cerrado: el cartel de llamada entrante arriba (con la tecla para cogerla o
 * rechazarla sin abrir el móvil), una pastilla con quién y cuánto lleva mientras se habla, y un momento el final.
 */
public final class AvisoLlamada {

    private AvisoLlamada() {}

    private static final int ANCHO = 172, ALTO = 40, FIN_MS = 2500;

    static void registrar() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, RenderGuiEvent.Post.class, e -> dibujar(e.getGuiGraphics()));
    }

    /** El nombre de la tecla de coger y colgar, como sale en Controles. */
    static String tecla() {
        return LlamadasCliente.TECLA.getTranslatedKeyMessage().getString().toUpperCase();
    }

    /** Qué dice el final de una llamada, por su motivo. */
    static String textoFin(int motivo) {
        return I18n.get(switch (motivo) {
            case Llamadas.FIN_RECHAZADA -> "movil.miscelanea.llamadas.fin.rechazada";
            case Llamadas.FIN_SIN_RESPUESTA -> "movil.miscelanea.llamadas.fin.sin_respuesta";
            case Llamadas.FIN_OCUPADO -> "movil.miscelanea.llamadas.fin.ocupado";
            case Llamadas.FIN_NO_DISPONIBLE -> "movil.miscelanea.llamadas.fin.no_disponible";
            case Llamadas.FIN_CORTADA -> "movil.miscelanea.llamadas.fin.cortada";
            case Llamadas.FIN_PERDIDA -> "movil.miscelanea.llamadas.fin.perdida";
            case Llamadas.FIN_ESPERA -> "movil.miscelanea.llamadas.fin.espera";
            case Llamadas.FIN_NO_PUEDES -> "movil.miscelanea.llamadas.fin.no_puedes";
            case Llamadas.FIN_SIN_COBERTURA -> "movil.miscelanea.llamadas.fin.sin_cobertura";
            default -> "movil.miscelanea.llamadas.fin.colgada";
        });
    }

    private static void dibujar(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen instanceof MovilScreen) return;
        EstadoLlamada e = LlamadasCliente.estado;
        int x = (g.guiWidth() - ANCHO) / 2, y = 5;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        if (e != null && LlamadasCliente.entrante()) {
            // llamada entrante: el cartel grande, que late
            boolean late = (Util.getMillis() / 500L) % 2 == 0;
            Ui.redondo(g, x - 1, y - 1, ANCHO + 2, ALTO + 2, 8, late ? 0xFF35D07F : 0xFF2E3944);
            Ui.redondo(g, x, y, ANCHO, ALTO, 7, 0xFF151B22);
            Gente.avatar(g, e.chat() >= 0 ? null : e.quien(), e.nombre(), e.chat() >= 0, x + 15, y + 14, 9, false);
            Ui.texto(g, Ui.cortar(e.nombre(), ANCHO - 36), x + 30, y + 5, Ui.BLANCO);
            Ui.texto(g, Ui.cortar(I18n.get(e.video() ? "movil.miscelanea.llamadas.entrante_video" : "movil.miscelanea.llamadas.entrante"), ANCHO - 36),
                    x + 30, y + 15, Ui.TEXTO2);
            String ayuda = I18n.get("movil.miscelanea.llamadas.tecla_coger", tecla());
            Ui.texto(g, Ui.cortar(ayuda, ANCHO - 10), x + (ANCHO - Math.min(ANCHO - 10, Ui.ancho(ayuda))) / 2, y + 28, Ui.ACENTO);
        } else if (e != null) {
            // en una llamada: la pastilla
            String que = LlamadasCliente.enCurso() ? Llamadas.duracion(LlamadasCliente.duracion())
                    : I18n.get("movil.miscelanea.llamadas.llamando");
            String texto = Ui.cortar(e.nombre(), 70) + "  " + que + "  ·  " + I18n.get("movil.miscelanea.llamadas.tecla_colgar", tecla());
            int w = Ui.ancho(texto) + 22, px = (g.guiWidth() - w) / 2;
            Ui.redondo(g, px, y, w, 14, 7, 0xE0151B22);
            Ui.circulo(g, px + 8, y + 7, 3, LlamadasCliente.enCurso() ? Ui.ACENTO : Ui.AMARILLO);
            Ui.texto(g, texto, px + 15, y + 3, Ui.BLANCO);
        } else if (LlamadasCliente.finMotivo >= 0 && Util.getMillis() - LlamadasCliente.finEn < FIN_MS) {
            String texto = LlamadasCliente.finNombre + ": " + textoFin(LlamadasCliente.finMotivo);
            int w = Ui.ancho(texto) + 22, px = (g.guiWidth() - w) / 2;
            Ui.redondo(g, px, y, w, 14, 7, 0xE0151B22);
            Ui.circulo(g, px + 8, y + 7, 3, Ui.ROJO);
            Ui.texto(g, texto, px + 15, y + 3, Ui.BLANCO);
        }
        g.pose().popPose();
    }
}
