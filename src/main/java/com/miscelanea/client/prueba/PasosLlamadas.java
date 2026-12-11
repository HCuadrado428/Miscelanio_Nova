package com.miscelanea.client.prueba;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.movil.AppsCliente;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.MovilScreen;
import com.miscelanea.client.movil.chats.ChatsCliente;
import com.miscelanea.client.movil.chats.VistaChat;
import com.miscelanea.client.movil.llamadas.LlamadasCliente;
import com.miscelanea.client.movil.llamadas.VideoLlamadaCliente;
import com.miscelanea.client.movil.llamadas.VistaLlamada;
import com.miscelanea.client.movil.llamadas.VistaTelefono;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.fotos.Imagenes;
import com.miscelanea.movil.llamadas.Llamada;
import com.miscelanea.movil.llamadas.Llamadas;
import com.miscelanea.movil.llamadas.Voz;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import org.lwjgl.glfw.GLFW;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static com.miscelanea.client.prueba.PruebaCI.comprobar;
import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos de las llamadas (capturas 180 a 191): Ana (una jugadora de mentira del servidor) me llama con el móvil
 * cerrado y abierto, cojo con la tecla, hablamos, videollamada con la cámara de delante (Ana dibujada en mi móvil) y con
 * la de atrás (lo que mando vuelve como si fuera de Ana), cuelgo y miro el historial, los contactos y el chat.
 */
final class PasosLlamadas {

    private PasosLlamadas() {}

    private static final UUID ANA = UUID.nameUUIDFromBytes("prueba:Ana".getBytes(StandardCharsets.UTF_8));

    private static ServerPlayer ana(ServerPlayer sp) {
        return FakePlayerFactory.get(sp.serverLevel(), new GameProfile(ANA, "Ana"));
    }

    private static MovilScreen pantalla() {
        if (!(Minecraft.getInstance().screen instanceof MovilScreen m)) throw new IllegalStateException("el móvil no está abierto");
        return m;
    }

    /** La plataforma con lana de colores delante (para que el vídeo tenga algo que enseñar), Ana lista y un chat con ella. */
    private static void escenario(ServerPlayer sp) {
        ServerLevel l = sp.serverLevel();
        l.setDayTime(6000L);
        BlockPos o = Pasos.origen(sp);
        for (int x = -12; x <= 12; x++)
            for (int z = -12; z <= 12; z++)
                for (int y = 0; y < 7; y++) l.setBlockAndUpdate(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
        Block[] lanas = {Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.CYAN_WOOL, Blocks.BLUE_WOOL,
                Blocks.PURPLE_WOOL, Blocks.PINK_WOOL};
        for (int x = -6; x <= 6; x++)
            for (int y = 0; y < 5; y++)
                l.setBlockAndUpdate(o.offset(x, y, -6), lanas[Math.floorMod(x + y, lanas.length)].defaultBlockState());
        Pasos.mirar(sp, 5.0F);
        sp.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        sp.fallDistance = 0;
        // el móvil, en el inventario (lo demás se queda como esté)
        if (!Movil.tieneMovil(sp)) sp.getInventory().setItem(8, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(sp);
        // Ana: conectada, con móvil, un casco de oro y la cabeza girada
        ServerPlayer a = ana(sp);
        a.getInventory().clearContent();
        a.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        a.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        a.setPos(o.getX() + 3.5D, Pasos.ALTURA, o.getZ() + 0.5D);
        a.yBodyRot = 0F;
        a.setYHeadRot(28F);
        a.setXRot(-8F);
        Agenda.revisar(a);
        // un chat con Ana: la perdida solo se escribe en un chat que ya existe
        comprobar("no se abre el chat con Ana", Chats.abrirPrivado(sp, ANA) != null);
        if (Llamadas.ocupado(sp.getUUID())) Llamadas.colgar(sp);
        if (Llamadas.ocupado(ANA)) Llamadas.colgar(a);
    }

    /**
     * Cuánto se parecen dos fotogramas abajo del todo (la franja donde va la barra del HUD): la diferencia media por canal,
     * de 0 a 255. Si el primero llevara el HUD y el segundo no, saldría muy grande.
     */
    private static double diferenciaAbajo(byte[] a, byte[] b) {
        try {
            BufferedImage x = Imagenes.leerJpeg(a, Llamadas.MAX_LADO_VIDEO), y = Imagenes.leerJpeg(b, Llamadas.MAX_LADO_VIDEO);
            double suma = 0;
            int n = 0;
            for (int j = 0; j < 8; j++)
                for (int i = 0; i < 40; i++) {
                    double u = (i + 0.5) / 40, v = 1.0 - (j + 0.5) / 8 * 0.06;
                    int cx = x.getRGB((int) (u * x.getWidth()), Math.min(x.getHeight() - 1, (int) (v * x.getHeight())));
                    int cy = y.getRGB((int) (u * y.getWidth()), Math.min(y.getHeight() - 1, (int) (v * y.getHeight())));
                    for (int k = 0; k < 24; k += 8) suma += Math.abs(((cx >> k) & 0xFF) - ((cy >> k) & 0xFF));
                    n += 3;
                }
            return suma / n;
        } catch (Imagenes.NoVale e) {
            throw new IllegalStateException("un fotograma mandado no es un JPEG que se pueda leer");
        }
    }

    /** Pulsa la tecla de coger y colgar con el móvil abierto (la que tenga puesta, la O si no se ha cambiado). */
    private static void tecla() {
        int codigo = LlamadasCliente.TECLA.getKey().getValue();
        comprobar("la tecla de las llamadas no es la O: " + codigo, codigo == GLFW.GLFW_KEY_O);
        pantalla().keyPressed(codigo, 0, 0);
    }

    static void definir() {
        Minecraft mc = Minecraft.getInstance();
        sin("llamadas_preparar", 40, () -> {
            mc.setScreen(null);
            enServidor(PasosLlamadas::escenario);
        });
        // Ana me llama con el móvil guardado: el cartel de arriba, con la tecla para cogerla
        paso("180_llamada_entrante_cerrado", 25, () -> enServidor(sp -> comprobar("Ana no puede llamarme",
                Llamadas.llamar(ana(sp), sp.getUUID(), false) != null)));
        // abro el móvil: se abre en la llamada
        sin("llamada_abrir_movil", 10, () -> {
            comprobar("no me suena la llamada de Ana", LlamadasCliente.entrante() && LlamadasCliente.estado.nombre().equals("Ana"));
            MovilCliente.abrir(MovilItem.COLOR_BASE);
        });
        paso("181_llamada_entrante_abierto", 10, () ->
                comprobar("con el móvil abierto no sale la llamada", pantalla().vista() instanceof VistaLlamada));
        // la cojo con la tecla (sin tocar la pantalla)
        sin("llamada_coger", 15, PasosLlamadas::tecla);
        paso("182_en_llamada", 30, () -> {
            comprobar("la tecla no coge la llamada", LlamadasCliente.enCurso() && LlamadasCliente.dentro());
            // Ana está hablando (sin chat de voz en la prueba: se marca a mano)
            enServidor(sp -> Voz.marcarHabla(ANA, System.currentTimeMillis() + 8000L));
        });
        // con el móvil cerrado, la pastilla de la llamada
        paso("183_en_llamada_hud", 20, () -> mc.setScreen(null));

        // videollamada: Ana con la cámara de delante (se la dibuja en mi móvil) y yo también
        sin("videollamada_delantera", 20, () -> {
            enServidor(sp -> comprobar("Ana no puede poner la cámara", Llamadas.camara(ana(sp), Llamada.CAM_DELANTERA)));
            LlamadasCliente.camara(Llamada.CAM_DELANTERA);
            MovilCliente.abrir(MovilItem.COLOR_BASE);
            if (!(pantalla().vista() instanceof VistaLlamada)) pantalla().abrir(new VistaLlamada());
        });
        paso("184_videollamada_delantera", 20, () -> {
            comprobar("no se ve la videollamada", VistaLlamada.conVideo() && LlamadasCliente.miCamara() == Llamada.CAM_DELANTERA);
            comprobar("no llega la cara de Ana", LlamadasCliente.CARAS.containsKey(ANA));
        });

        // cámara de atrás: lo que mando, el servidor me lo devuelve como si fuera de Ana
        sin("videollamada_trasera", 10, () -> {
            LlamadasCliente.camara(Llamada.CAM_TRASERA);
            enServidor(sp -> Llamadas.camara(ana(sp), Llamada.CAM_TRASERA));
        });
        for (int i = 0; i < 8; i++) {
            final int n = i;
            Runnable eco = () -> {
                var p = mc.player;
                p.setYRot(p.getYRot() + (n % 2 == 0 ? 6F : -4F));
                enServidor(sp -> {
                    byte[] f = Llamadas.ultimoFotograma(sp.getUUID());
                    if (f != null) Llamadas.fotograma(ana(sp), f);
                });
            };
            if (i == 7) paso("185_videollamada_trasera", 4, eco);
            else sin("videollamada_eco_" + i, 4, eco);
        }
        sin("videollamada_trasera_comprobar", 2, () -> {
            Miscelanea.LOGGER.info("[PruebaCI] videollamada: {} fotogramas mandados (el último de {} bytes, {} de ancho), {} recibidos de Ana, el último hace {} ms",
                    VideoLlamadaCliente.enviados, VideoLlamadaCliente.ultimoBytes, VideoLlamadaCliente.ultimoAncho,
                    VideoLlamadaCliente.recibidos(ANA), VideoLlamadaCliente.haceMs(ANA));
            comprobar("no se manda vídeo con la cámara de atrás", VideoLlamadaCliente.enviados >= 5);
            comprobar("el vídeo de atrás no vuelve", VideoLlamadaCliente.recibidos(ANA) >= 3 && VideoLlamadaCliente.haceMs(ANA) < 3000);
            comprobar("un fotograma ocupa más de lo que admite el servidor", VideoLlamadaCliente.ultimoBytes <= Llamadas.MAX_FOTOGRAMA);
            comprobar("con la cámara de atrás no se quita el HUD", mc.options.hideGui && MovilScreen.sinHud());
            // el primer fotograma mandado no lleva el HUD: abajo es igual que el segundo (la barra lo cambiaría)
            comprobar("no se han guardado los primeros fotogramas", VideoLlamadaCliente.PRIMEROS[0] != null && VideoLlamadaCliente.PRIMEROS[1] != null);
            double dif = diferenciaAbajo(VideoLlamadaCliente.PRIMEROS[0], VideoLlamadaCliente.PRIMEROS[1]);
            Miscelanea.LOGGER.info("[PruebaCI] videollamada: diferencia abajo entre el primer y el segundo fotograma: {}", dif);
            comprobar("el primer fotograma de la cámara de atrás lleva el HUD (diferencia " + dif + ")", dif < 18.0);
        });
        paso("186_videollamada_completa", 8, () -> ((VistaLlamada) pantalla().vista()).completa(true));

        // cuelgo con la tecla: se dice un momento y la pantalla se cierra
        sin("llamada_colgar", 10, PasosLlamadas::tecla);
        paso("187_llamada_terminada", 8, () -> {
            comprobar("la tecla no cuelga", LlamadasCliente.estado == null && LlamadasCliente.finMotivo == Llamadas.FIN_COLGADA);
            comprobar("al colgar no se deja el HUD como estaba", !mc.options.hideGui);
            comprobar("al colgar sigue mandando vídeo", !VideoLlamadaCliente.mandando());
            comprobar("al colgar no se dice", pantalla().vista() instanceof VistaLlamada);
        });
        // (Ana tiene que esperar 5 s para volver a llamarme después de esta llamada)
        sin("llamada_terminada_espera", 110, () -> {});

        // el historial: una videollamada perdida de Ana y una que le hago yo y cuelgo
        sin("llamadas_historial", 30, () -> {
            comprobar("después del fin no se vuelve atrás", !(mc.screen instanceof MovilScreen m && m.vista() instanceof VistaLlamada));
            mc.setScreen(null);
            enServidor(sp -> {
                ServerPlayer a = ana(sp);
                Llamada l = Llamadas.llamar(a, sp.getUUID(), true);
                comprobar("Ana no puede volver a llamarme", l != null);
                Llamadas.caducar(sp.server, l, l.creada + 60_000L);
                comprobar("no se apunta la perdida", Llamadas.sinVer(sp.server, sp.getUUID()) >= 1);
                Llamadas.llamar(sp, ANA, false);
                Llamadas.colgar(sp);
            });
        });
        paso("188_inicio_con_perdida", 15, () -> {
            comprobar("no hay perdida sin ver en el móvil", LlamadasCliente.sinVer() >= 1);
            MovilCliente.abrir(MovilItem.COLOR_BASE);
            pantalla().inicio();
        });
        paso("189_historial", 20, () -> {
            var app = AppsCliente.activas().stream().filter(x -> x.app().id().equals(Llamadas.APP.id())).findFirst()
                    .orElseThrow(() -> new IllegalStateException("la app Teléfono no está activa"));
            pantalla().abrir(app.abrir().get());
            comprobar("la app no abre el teléfono", pantalla().vista() instanceof VistaTelefono);
        });
        paso("190_contactos", 20, () -> {
            comprobar("el historial no tiene las llamadas: " + LlamadasCliente.historial().size(), LlamadasCliente.historial().size() >= 3);
            comprobar("al mirar el historial siguen sin ver", LlamadasCliente.sinVer() == 0);
            ((VistaTelefono) pantalla().vista()).verContactos(true);
        });
        // en el chat con Ana: la perdida escrita y el teléfono en la cabecera
        paso("191_chat_con_llamada", 30, () -> {
            int chat = ChatsCliente.CHATS.values().stream().filter(r -> !r.grupo() && r.nombre().equals("Ana"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("no tengo chat con Ana")).id();
            pantalla().abrir(new VistaChat(chat));
        });
        sin("llamadas_fin", 5, () -> {
            comprobar("la cabecera del chat no tiene el teléfono", pantalla().vista().glifoCabecera() == LlamadasCliente.G_TELEFONO
                    || pantalla().vista().glifoCabecera2() == LlamadasCliente.G_TELEFONO);
            mc.setScreen(null);
        });
    }
}
