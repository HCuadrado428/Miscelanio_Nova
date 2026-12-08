package com.miscelanea.client.movil.chats;

import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.MovilScreen;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.CarasCliente;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.Contacto;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * La ficha de un contacto de la agenda: su cara (la de su modelo de CPM o la de su piel), si está conectado, los botones
 * de lo que se puede hacer con él y su tono de llamada. Los botones los pone cada app sin tocar esta vista
 * ({@link #registrarBoton}): escribirle (Chats) y un Bizum (Banco) vienen con el móvil; llamarle, compartir la ubicación
 * o ver su Minegram los ponen esas apps.
 */
public class VistaContacto extends Vista {

    /**
     * Un botón de la ficha de un contacto.
     *
     * @param glifo   el glifo del botón ({@code Ui.G_*} o de la hoja de iconos)
     * @param color   de qué color va el glifo
     * @param rotulo  la clave del texto de debajo
     * @param visible si sale con ese contacto (y en este servidor)
     * @param alTocar qué hace al tocarlo
     */
    public record Boton(int glifo, int color, String rotulo, Predicate<Contacto> visible, BiConsumer<MovilScreen, Contacto> alTocar) {}

    private static final List<Boton> BOTONES = new ArrayList<>();

    /** Una app pone su botón en la ficha de los contactos. Salen en el orden en que se registran, tres por fila. */
    public static void registrarBoton(Boton b) {
        BOTONES.add(b);
    }

    private static final int CARA = 36, CARA_Y = ARRIBA + 8, BOTONES_Y = ARRIBA + 92, FILA_BOTONES = 38, RADIO = 12;

    private final Contacto c;
    private SoundInstance muestra;

    public VistaContacto(Contacto c) {
        this.c = c;
    }

    @Override
    public Component titulo() {
        return Component.translatable("movil.miscelanea.agenda.contacto");
    }

    @Override
    public void alCerrar() {
        if (muestra != null) Minecraft.getInstance().getSoundManager().stop(muestra);
    }

    /** Los botones que salen con este contacto. */
    private List<Boton> visibles() {
        List<Boton> l = new ArrayList<>();
        for (Boton b : BOTONES) if (b.visible().test(c)) l.add(b);
        return l;
    }

    private static int botonX(int i) {
        return W / 2 - 38 + (i % 3) * 38;
    }

    private static int botonY(int i) {
        return BOTONES_Y + (i / 3) * FILA_BOTONES;
    }

    private int tonoY() {
        int filas = Math.max(1, (visibles().size() + 2) / 3);
        return BOTONES_Y + filas * FILA_BOTONES - 8;
    }

    /** El tono que tiene puesto este contacto ({@link Ajustes#TONO_GENERAL} si ninguno). */
    private int tono() {
        CompoundTag t = MovilCliente.datos(Ajustes.APP.id()).getCompound(Ajustes.TONOS_CONTACTO);
        return t.contains(c.id().toString()) ? t.getInt(c.id().toString()) : Ajustes.TONO_GENERAL;
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
        CarasCliente.cara(g, c.id(), W / 2 - CARA / 2, CARA_Y, CARA, Ui.FONDO);
        Ui.centrado(g, Ui.cortar(c.nombre(), W - 12), W / 2, CARA_Y + CARA + 6, Ui.TEXTO);
        Ui.centrado(g, VistaAgenda.estado(c), W / 2, CARA_Y + CARA + 18, VistaAgenda.colorEstado(c));

        List<Boton> l = visibles();
        for (int i = 0; i < l.size(); i++) {
            Boton b = l.get(i);
            int x = botonX(i), y = botonY(i);
            boolean encima = Ui.enCirculo(mx, my, x, y, RADIO);
            Ui.boton(g, x, y, RADIO, encima ? 0xFF33404C : 0xFF222A32, b.glifo(), b.color());
            Ui.miniCentrado(g, Ui.cortarMini(I18n.get(b.rotulo()), 36), x, y + RADIO + 4, Ui.TEXTO2);
        }

        int ty = tonoY();
        boolean encima = Ui.dentro(mx, my, 8, ty, W - 16, 18);
        Ui.redondo(g, 8, ty, W - 16, 18, 4, encima ? 0xFF2A343E : Ui.TARJETA);
        Ui.glifo(g, Ui.G_CAMPANA, 12, ty + 5, Ui.TEXTO2);
        // la campana ya dice que es el tono: el nombre del tono (que puede ser largo) se queda con todo el ancho
        int t = tono();
        String cual = t < 0 ? I18n.get("movil.miscelanea.ajustes.tono_general") : I18n.get("movil.miscelanea.ajustes.tono" + t);
        Ui.texto(g, Ui.cortar(cual, W - 36), 24, ty + 5, Ui.AZUL);
    }

    @Override
    public boolean clic(double mx, double my, int boton) {
        List<Boton> l = visibles();
        for (int i = 0; i < l.size(); i++)
            if (Ui.enCirculo(mx, my, botonX(i), botonY(i), RADIO + 1)) {
                Ui.clic();
                l.get(i).alTocar().accept(movil, c);
                return true;
            }
        if (Ui.dentro(mx, my, 8, tonoY(), W - 16, 18)) {
            int nuevo = tono() + 1 >= Ajustes.TONOS ? Ajustes.TONO_GENERAL : tono() + 1;
            MovilCliente.accion(Ajustes.APP.id(), "tono_contacto", b -> {
                b.writeUUID(c.id());
                b.writeVarInt(nuevo);
            });
            // se oye cómo suena (el general, si se vuelve a él)
            int general = MovilCliente.datos(Ajustes.APP.id()).getInt(Ajustes.TONO);
            var sm = Minecraft.getInstance().getSoundManager();
            if (muestra != null) sm.stop(muestra);
            muestra = SimpleSoundInstance.forUI(MovilRegistro.TONO[Math.floorMod(nuevo < 0 ? general : nuevo, Ajustes.TONOS)].get(), 1.0F, 0.8F);
            sm.play(muestra);
            return true;
        }
        return false;
    }

    /** Los botones que vienen con el móvil: escribirle (si hay chats). El del Bizum lo pone el banco. */
    public static void registrarBase() {
        registrarBoton(new Boton(Ui.G_CHAT, Ui.ACENTO, "movil.miscelanea.agenda.mensaje", x -> ChatsCliente.chatsActivos(),
                (movil, x) -> {
                    ChatsCliente.porAbrir = -1;
                    MovilCliente.accion(Chats.APP.id(), "abrir", b -> b.writeUUID(x.id()));
                    movil.abrir(new EsperaChat());
                }));
    }

    /** Un momento en blanco mientras el servidor abre el chat; luego se cambia por él (o vuelve si no se puede). */
    static final class EsperaChat extends Vista {
        private int tics;

        @Override
        public Component titulo() {
            return Component.translatable("movil.miscelanea.app.chats");
        }

        @Override
        public void tic() {
            if (ChatsCliente.porAbrir >= 0) {
                int id = ChatsCliente.porAbrir;
                ChatsCliente.porAbrir = -1;
                movil.reemplazar(new VistaChat(id));
            } else if (++tics > 60) movil.atras();
        }

        @Override
        public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
            Ui.miniCentrado(g, "...", W / 2, H / 2, Ui.TEXTO2);
        }
    }
}
