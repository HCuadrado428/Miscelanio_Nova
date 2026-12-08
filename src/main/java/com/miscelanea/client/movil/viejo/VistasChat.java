package com.miscelanea.client.movil.viejo;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * Lo que queda de la app de mensajes del móvil de antes: el campo de texto y la altura de la cabecera, que siguen usando
 * Minegram y el mapa (hasta {@code nova-movil-2}). Los chats son ya los del móvil nuevo
 * ({@code com.miscelanea.client.movil.chats}).
 */
public final class VistasChat {
    private VistasChat() {}

    public static final int Y0 = Vista.BARRA + Vista.CAB + 1;

    /** Campo de texto mínimo: escribir al final, borrar, pegar. */
    public static final class Campo {
        public final StringBuilder s = new StringBuilder();
        public final int max;

        public Campo(int max) {
            this.max = max;
        }

        public boolean caracter(char c) {
            if (Character.isSurrogate(c) || c == '§' || c < 32 || s.length() >= max) return Character.isSurrogate(c);
            s.append(c);
            return true;
        }

        public boolean tecla(int key) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (s.length() == 0) return true;
                if (Screen.hasControlDown()) {
                    int i = s.length() - 1;
                    while (i > 0 && s.charAt(i - 1) == ' ') i--;
                    while (i > 0 && s.charAt(i - 1) != ' ') i--;
                    s.setLength(Math.max(0, i));
                } else s.setLength(s.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_V && Screen.hasControlDown()) {
                String p = Minecraft.getInstance().keyboardHandler.getClipboard();
                for (char c : p.toCharArray()) if (c != '\n' && c != '\r') caracter(c);
                return true;
            }
            return false;
        }

        public void dibujar(GuiGraphics g, int x, int y, int w, String marcador, boolean foco) {
            String txt = s.toString();
            if (txt.isEmpty()) {
                Ui.texto(g, Ui.cortar(marcador, w), x, y, 0xFF66717C);
                if (foco && (Util.getMillis() / 500) % 2 == 0) Ui.rect(g, x, y - 1, 1, 9, Ui.ACENTO);
                return;
            }
            String vis = txt;
            while (Ui.ancho(vis) > w - 2 && vis.length() > 0) vis = vis.substring(1);
            Ui.texto(g, vis, x, y, Ui.TEXTO);
            if (foco && (Util.getMillis() / 500) % 2 == 0) Ui.rect(g, x + Ui.ancho(vis), y - 1, 1, 9, Ui.ACENTO);
        }
    }
}
