package com.miscelanea.client.prueba;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.movil.AppCliente;
import com.miscelanea.client.movil.AppsCliente;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.MovilScreen;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.camaras.VistaCamaras;
import com.miscelanea.client.movil.chats.ChatsCliente;
import com.miscelanea.client.movil.chats.VistaChat;
import com.miscelanea.client.movil.fotos.CamaraCliente;
import com.miscelanea.client.movil.fotos.Deslumbre;
import com.miscelanea.client.movil.fotos.Filtro;
import com.miscelanea.client.movil.fotos.FotosCliente;
import com.miscelanea.client.movil.fotos.GrabadoraCliente;
import com.miscelanea.client.movil.fotos.VideosCliente;
import com.miscelanea.client.movil.fotos.VistaElegirChat;
import com.miscelanea.client.movil.fotos.VistaFoto;
import com.miscelanea.client.movil.minegram.VistaPublicacion;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.fotos.DatosFotos;
import com.miscelanea.movil.fotos.Fotos;
import com.miscelanea.movil.fotos.Imagenes;
import com.miscelanea.movil.mapa.Ubicacion;
import com.miscelanea.movil.marco.MarcoFotoBlock;
import com.miscelanea.movil.marco.MarcoFotoBlockEntity;
import com.miscelanea.movil.minegram.DatosMinegram;
import com.miscelanea.movil.minegram.Minegram;
import com.miscelanea.movil.voz.NotasVoz;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static com.miscelanea.client.prueba.PruebaCI.comprobar;
import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos de la cámara, las fotos, los vídeos, Minegram, el mapa y lo que se conserva de Miscelánea (capturas
 * 140–179): visor y foto de verdad (que no salga negra), filtro de antes, flash (con su luz y el fogonazo), selfie con la
 * mano y con palo, galería, vídeo grabado de verdad y reproduciéndose, foto y vídeo en un chat, notas de voz, Minegram,
 * mapa con una ubicación compartida, cámaras de vigilancia y un marco con una foto nueva.
 */
final class PasosFotos {

    private PasosFotos() {}

    private static final String ANA = "Ana_Fotos";
    private static volatile int chatAna = -1;
    private static volatile String fotoDeAna = "", videoId = "";
    private static volatile long pubDeAna = -1;
    private static volatile int fotosAntes = -1;
    private static volatile BlockPos marco, camara;

    private static UUID id(String nombre) {
        return UUID.nameUUIDFromBytes(nombre.getBytes(StandardCharsets.UTF_8));
    }

    private static MovilScreen movil() {
        if (Minecraft.getInstance().screen instanceof MovilScreen m) return m;
        throw new IllegalStateException("el móvil no está abierto: " + Minecraft.getInstance().screen);
    }

    /** Abre el móvil directamente en esa app, como si se tocara su icono en el inicio. */
    private static void abrirApp(String app) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof MovilScreen)) MovilCliente.abrir(com.miscelanea.movil.MovilItem.COLOR_BASE);
        movil().inicio();
        AppCliente a = AppsCliente.activas().stream().filter(x -> x.app().id().equals(app)).findFirst()
                .orElseThrow(() -> new IllegalStateException("la app " + app + " no está entre las activas"));
        movil().abrir(a.abrir().get());
    }

    private static void abrirVista(Vista v) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof MovilScreen)) MovilCliente.abrir(com.miscelanea.movil.MovilItem.COLOR_BASE);
        movil().inicio();
        movil().abrir(v);
    }

    /** Una imagen de mentira: un degradado con un sol y unas colinas, de colores distintos según {@code i}. */
    static byte[] paisaje(int i, int w, int h) {
        int[][] paletas = {{0xFF7E5F, 0xFEB47B, 0x3A1C71}, {0x56CCF2, 0xE0F7FA, 0x2F9E44}, {0x0F2027, 0x2C5364, 0xF5C84C},
                {0xC471ED, 0xF64F59, 0x12C2E9}, {0x1D976C, 0x93F9B9, 0x0B486B}, {0xF7971E, 0xFFD200, 0x8E2DE2}, {0x355C7D, 0xC06C84, 0xF8B195}};
        int[] p = paletas[i % paletas.length];
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double t = (double) y / h;
                int c = mezclar(p[0], p[1], t);
                double dx = x - w * 0.65, dy = y - h * 0.35;
                if (dx * dx + dy * dy < (w * 0.12) * (w * 0.12)) c = mezclar(0xFFFFFF, p[2], 0.25);
                double colina = h * (0.68 + 0.06 * Math.sin(x / (double) w * Math.PI * (2 + i)));
                if (y > colina) c = mezclar(p[2], 0x000000, (y - colina) / (h - colina) * 0.6);
                px[y * w + x] = c;
            }
        return Imagenes.jpeg(Imagenes.deEnteros(px, w, h), 0.9F);
    }

    private static int mezclar(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t), g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t),
                bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** Colores distintos (5 bits por canal) y brillo medio de una imagen: lo que dice si una foto ha salido negra. */
    private static int[] variedad(java.awt.image.BufferedImage img) {
        boolean[] visto = new boolean[1 << 15];
        int distintos = 0;
        long brillo = 0;
        int[] px = Imagenes.enteros(img);
        for (int c : px) {
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF, k = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
            if (!visto[k]) {
                visto[k] = true;
                distintos++;
            }
            brillo += (299L * r + 587L * g + 114L * b) / 1000L;
        }
        return new int[]{distintos, (int) (brillo / Math.max(1, px.length))};
    }

    /** Comprueba en el servidor la última foto guardada (que no sale negra ni lisa) y la deja como PNG entre las capturas. */
    private static void comprobarUltimaFoto(int cuantasDeberia, String captura, int minColores) {
        java.io.File destino = new java.io.File(Minecraft.getInstance().gameDirectory, "screenshots/" + captura + ".png");
        enServidor(sp -> {
            DatosFotos d = DatosFotos.de(sp.server);
            comprobar("en el servidor debería haber " + cuantasDeberia + " fotos mías y hay " + d.cuantas(sp.getUUID()), d.cuantas(sp.getUUID()) == cuantasDeberia);
            DatosFotos.Foto f = d.pagina(sp.getUUID(), Long.MAX_VALUE, 1).get(0);
            try {
                byte[] datos = java.nio.file.Files.readAllBytes(DatosFotos.carpeta(sp.server).resolve(f.id + ".jpg"));
                java.awt.image.BufferedImage img = Imagenes.leerJpeg(datos, Fotos.MAX_LADO);
                int[] v = variedad(img);
                Miscelanea.LOGGER.info("[PruebaCI] foto {}: {}x{}, {} KB, {} colores, brillo {}", f.id, img.getWidth(), img.getHeight(), datos.length / 1024, v[0], v[1]);
                destino.getParentFile().mkdirs();
                javax.imageio.ImageIO.write(img, "png", destino);
                comprobar("la foto ha salido negra o casi lisa: " + v[0] + " colores, brillo " + v[1], v[0] >= minColores && v[1] > 15 && v[1] < 245);
            } catch (java.io.IOException | Imagenes.NoVale e) {
                throw new IllegalStateException("no se puede leer la foto " + f.id + ": " + e);
            }
        });
    }

    /** Qué parte de esos píxeles ({@code 0xRRGGBB}) está a menos de {@code tolerancia} (distancia de color) de un verde de la Game Boy. */
    private static double enPaletaGameboy(int[] px, int tolerancia) {
        int[] pal = Filtro.paletaGameboy();
        int dentro = 0;
        for (int c : px) {
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            for (int q : pal) {
                int dr = r - ((q >> 16) & 0xFF), dg = g - ((q >> 8) & 0xFF), db = b - (q & 0xFF);
                if (dr * dr + dg * dg + db * db <= tolerancia * tolerancia) {
                    dentro++;
                    break;
                }
            }
        }
        return px.length == 0 ? 0 : (double) dentro / px.length;
    }

    /** El visor con el filtro Game Boy: casi todo lo que se ve en él (la franja del medio, sin rótulos) son sus cuatro verdes. */
    private static void comprobarVisorGameboy(String captura) {
        int[] r = movil().enVentana(0, com.miscelanea.client.movil.fotos.VistaCamara.VISOR_Y, Vista.W, com.miscelanea.client.movil.fotos.VistaCamara.VISOR_H);
        int alto = r[3] - r[1];
        int y0 = r[1] + alto * 3 / 10, y1 = r[1] + alto * 7 / 10, x0 = r[0] + 4, x1 = r[2] - 4;
        try (com.mojang.blaze3d.platform.NativeImage img = net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            int[] px = new int[Math.max(0, (x1 - x0) * (y1 - y0))];
            int i = 0;
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) {
                    int c = img.getPixelRGBA(Math.min(img.getWidth() - 1, x), Math.min(img.getHeight() - 1, y));
                    px[i++] = ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF);
                }
            double parte = enPaletaGameboy(px, 12);
            Miscelanea.LOGGER.info("[PruebaCI] {}: {}% del visor en la paleta Game Boy", captura, Math.round(parte * 100));
            comprobar("en " + captura + " el visor no enseña el filtro: solo el " + Math.round(parte * 100) + "% está en la paleta Game Boy", parte >= 0.85);
        }
    }

    /** La foto Game Boy guardada en el servidor: casi todos sus píxeles son sus cuatro verdes (con lo que mueve el JPEG). */
    private static void comprobarFotoGameboy() {
        enServidor(sp -> {
            DatosFotos.Foto f = DatosFotos.de(sp.server).pagina(sp.getUUID(), Long.MAX_VALUE, 1).get(0);
            try {
                byte[] datos = java.nio.file.Files.readAllBytes(DatosFotos.carpeta(sp.server).resolve(f.id + ".jpg"));
                double parte = enPaletaGameboy(Imagenes.enteros(Imagenes.leerJpeg(datos, Fotos.MAX_LADO)), 48);
                Miscelanea.LOGGER.info("[PruebaCI] foto Game Boy {}: {}% en su paleta", f.id, Math.round(parte * 100));
                comprobar("la foto Game Boy no tiene sus colores: solo el " + Math.round(parte * 100) + "% está en la paleta", parte >= 0.85);
            } catch (java.io.IOException | Imagenes.NoVale e) {
                throw new IllegalStateException("no se puede leer la foto " + f.id + ": " + e);
            }
        });
    }

    /** Las fotos (y vídeos) que se ven enteras en el chat abierto, en una captura de verdad: ninguna sale lisa. */
    private static void comprobarFotosDelChat(String captura) {
        if (!(movil().vista() instanceof VistaChat v)) throw new IllegalStateException("no está abierto un chat sino " + movil().vista());
        java.util.List<int[]> zonas = v.zonasFotos();
        comprobar("en " + captura + " no se ve entera ninguna foto en el chat", !zonas.isEmpty());
        try (com.mojang.blaze3d.platform.NativeImage img = net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            for (int[] z : zonas) {
                int[] r = movil().enVentana(z[0], z[1], z[2], z[3]);
                boolean[] visto = new boolean[1 << 15];
                int distintos = 0;
                for (int y = Math.max(0, r[1] + 2); y < Math.min(img.getHeight(), r[3] - 2); y++)
                    for (int x = Math.max(0, r[0] + 2); x < Math.min(img.getWidth(), r[2] - 2); x++) {
                        int c = img.getPixelRGBA(x, y), k = (((c & 0xFF) >> 3) << 10) | ((((c >> 8) & 0xFF) >> 3) << 5) | (((c >> 16) & 0xFF) >> 3);
                        if (!visto[k]) {
                            visto[k] = true;
                            distintos++;
                        }
                    }
                Miscelanea.LOGGER.info("[PruebaCI] {}: foto de burbuja en ({}, {}) {}x{}: {} colores", captura, z[0], z[1], z[2], z[3], distintos);
                comprobar("en " + captura + " una foto del chat sale lisa (" + distintos + " colores): no se ve la foto", distintos >= 40);
            }
        }
    }

    static void definir() {
        preparar();
        camara();
        selfie();
        galeriaYVideo();
        chat();
        minegramYMapa();
        conservado();
        sin("fotos_fin", 5, () -> {
            Minecraft.getInstance().setScreen(null);
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        });
    }

    /** Columnas de colores delante, siete fotos en la galería, Ana con su foto y dos notas de voz en nuestro chat. */
    private static void preparar() {
        sin("fotos_preparar", 60, () -> {
            Minecraft.getInstance().setScreen(null);
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                BlockPos o = Pasos.origen(sp);
                for (int x = -8; x <= 8; x++)
                    for (int z = -12; z <= -1; z++)
                        for (int y = 0; y < 6; y++) l.setBlockAndUpdate(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
                Block[] lanas = {Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.CYAN_WOOL, Blocks.LIGHT_BLUE_WOOL,
                        Blocks.BLUE_WOOL, Blocks.PURPLE_WOOL, Blocks.MAGENTA_WOOL};
                for (int i = 0; i < lanas.length; i++)
                    for (int y = 0; y < 1 + (i * 7) % 5; y++) l.setBlockAndUpdate(o.offset(i - 4, y, -6), lanas[i].defaultBlockState());
                for (int x = -3; x <= 3; x++) l.setBlockAndUpdate(o.offset(x, 0, -4), Blocks.GRASS_BLOCK.defaultBlockState());
                l.setBlockAndUpdate(o.offset(-1, 1, -4), Blocks.POPPY.defaultBlockState());
                l.setBlockAndUpdate(o.offset(1, 1, -4), Blocks.DANDELION.defaultBlockState());
                l.setDayTime(6000L);
                sp.getInventory().clearContent();
                sp.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
                sp.getInventory().setItem(1, new ItemStack(Items.DIAMOND_SWORD));
                sp.getInventory().selected = 1;
                Agenda.revisar(sp);
                Pasos.mirar(sp, 8.0F);

                MinecraftServer s = sp.server;
                try {
                    for (int i = 0; i < 7; i++) Fotos.guardarYa(s, sp.getUUID(), paisaje(i, 300, 400));
                    ServerPlayer ana = FakePlayerFactory.get(l, new GameProfile(id(ANA), ANA));
                    ana.getInventory().clearContent();
                    ana.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
                    Agenda.revisar(ana);
                    DatosFotos.Foto suya = Fotos.guardarYa(s, ana.getUUID(), paisaje(3, 400, 300));
                    Chat c = DatosChats.de(s).privado(sp.getUUID(), ana.getUUID());
                    if (c == null) c = DatosChats.de(s).nuevoPrivado(sp.getUUID(), ana.getUUID());
                    chatAna = c.id;
                    Chats.reiniciarTopes();
                    comprobar("Ana no ha podido mandar su foto al chat", Fotos.mandar(ana, suya.id, c.id));
                    fotoDeAna = suya.id;
                    // una nota de voz de Ana y otra mía (las burbujas; el sonido se oye con Simple Voice Chat)
                    Chats.escribir(s, c, ana.getUUID(), ANA, "", notaDeMentira("0a1b2c3d4e5f6071", 7400));
                    Chats.escribir(s, c, sp.getUUID(), Agenda.nombre(sp), "", notaDeMentira("1a2b3c4d5e6f7081", 2100));
                    DatosChats.de(s).cambiado();
                    // Ana publica su foto en Minegram y me comparte su ubicación
                    Minegram.reiniciarTopes();
                    String motivo = Minegram.publicar(ana, suya.id, "Atardecer desde la noria");
                    comprobar("Ana no puede publicar: " + motivo, motivo == null);
                    pubDeAna = DatosMinegram.de(s).deFoto(suya.id).n;
                    ana.setPos(sp.getX() + 40, sp.getY(), sp.getZ() - 25);
                    com.miscelanea.movil.mapa.Mapa.reiniciarTopes();
                    comprobar("Ana no puede compartir su ubicación", Ubicacion.compartir(ana, sp.getUUID(), 30));
                } catch (Exception e) {
                    throw new IllegalStateException("no se han podido preparar las fotos: " + e);
                }
                fotosAntes = DatosFotos.de(s).cuantas(sp.getUUID());
                Fotos.enviarEstado(sp, Fotos.CAMARA.id());
                Fotos.enviarEstado(sp, Fotos.APP.id());
                com.miscelanea.movil.Movil.sincronizar(sp);
            });
        });
    }

    private static CompoundTag notaDeMentira(String id, int ms) {
        CompoundTag t = new CompoundTag();
        t.putString("tipo", NotasVoz.TIPO);
        t.putString("id", id);
        t.putInt("ms", ms);
        byte[] onda = new byte[NotasVoz.ONDA];
        for (int i = 0; i < onda.length; i++) onda[i] = (byte) (60 + 180 * Math.abs(Math.sin(i * 0.45 + ms)));
        t.putByteArray("onda", onda);
        return t;
    }

    private static void camara() {
        final int w = Vista.W;
        // el visor: por el hueco se ve el mundo, sin HUD ni la espada en la mano
        paso("140_camara_visor", 30, () -> {
            comprobar("no han llegado las fotos preparadas", fotosAntes == 7 && !fotoDeAna.isEmpty());
            abrirApp("camara");
        });
        paso("141_camara_foto", 12, () -> {
            comprobar("la cámara no ha puesto el juego en modo cámara", CamaraCliente.enUso());
            comprobar("con la cámara abierta se sigue dibujando el HUD", MovilScreen.sinHud() && Minecraft.getInstance().options.hideGui);
            movil().mouseClicked(0, 0, 0);
        });
        sin("camara_foto_guardada", 80, () -> {});
        sin("camara_foto_comprobar", 2, () -> {
            var c = CamaraCliente.ultima;
            comprobar("no se ha hecho la foto", c != null && CamaraCliente.hechas >= 1);
            comprobar("la foto ha salido negra o casi lisa en el cliente: " + c.colores() + " colores, brillo " + c.brillo(),
                    c.colores() >= 100 && c.brillo() > 25 && c.brillo() < 245);
            comprobar("el servidor no ha guardado la foto", CamaraCliente.guardadas == 1);
            comprobarUltimaFoto(8, "142_foto_hecha", 100);
        });
        // un filtro de los de Miscelánea: Game Boy. El visor ya lo enseña (la previa pequeña filtrada)
        paso("143_camara_filtro_gameboy", 30, () -> CamaraCliente.filtro = Filtro.GAMEBOY);
        sin("camara_gameboy_visor", 2, () -> {
            comprobar("el visor no hace la previa del filtro", com.miscelanea.client.movil.fotos.PreviaFiltro.hechas > 0);
            comprobarVisorGameboy("143_camara_filtro_gameboy");
            movil().keyPressed(GLFW.GLFW_KEY_SPACE, 0, 0);
        });
        sin("camara_gameboy_guardada", 80, () -> {});
        sin("camara_gameboy_comprobar", 2, () -> {
            comprobar("el servidor no ha guardado la foto con filtro", CamaraCliente.guardadas == 2);
            comprobarUltimaFoto(9, "144_foto_gameboy", 3);
            comprobarFotoGameboy();
            CamaraCliente.filtro = Filtro.NORMAL;
        });
        // el flash, de noche: el servidor pone su luz un instante
        sin("flash_noche", 20, () -> enServidor(sp -> sp.serverLevel().setDayTime(18000L)));
        // el visor de noche con el flash encendido (el rayo amarillo) y luego, la foto
        paso("145_camara_flash", 10, () -> CamaraCliente.modoFlash = CamaraCliente.FLASH_SI);
        sin("flash_disparar", 3, () -> movil().keyPressed(GLFW.GLFW_KEY_SPACE, 0, 0));
        sin("flash_luz", 2, () -> enServidor(sp -> {
            long luces = BlockPos.betweenClosedStream(sp.blockPosition().offset(-6, -2, -6), sp.blockPosition().offset(6, 4, 6))
                    .filter(p -> sp.serverLevel().getBlockState(p).is(MovilRegistro.LUZ.get())).count();
            Miscelanea.LOGGER.info("[PruebaCI] luces del flash: {}", luces);
            comprobar("el flash no ha puesto su luz", luces > 0);
        }));
        sin("flash_guardada", 80, () -> {});
        sin("flash_comprobar", 2, () -> {
            comprobar("el servidor no ha guardado la foto con flash", CamaraCliente.guardadas == 3);
            comprobarUltimaFoto(10, "146_foto_flash", 10);
            CamaraCliente.modoFlash = CamaraCliente.FLASH_NO;
            enServidor(sp -> sp.serverLevel().setDayTime(6000L));
            Minecraft.getInstance().setScreen(null);
        });
        // el fogonazo que ve quien tiene delante a alguien con el flash
        paso("147_deslumbrado", 3, () -> Deslumbre.deslumbrar(0.9F));
    }

    private static void selfie() {
        final int w = Vista.W;
        sin("selfie_palo", 10, () -> enServidor(sp -> sp.getInventory().setItem(2, new ItemStack(MovilRegistro.PALO_SELFIE.get()))));
        paso("148_selfie_mano", 30, () -> {
            abrirApp("camara");
            movil().keyPressed(GLFW.GLFW_KEY_R, 0, 0);
            comprobar("R no pasa al selfie", CamaraCliente.selfie);
        });
        paso("149_selfie_palo", 30, () -> {
            comprobar("el selfie no pone la vista frontal", Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_FRONT);
            comprobar("con el palo encima no se puede pasar al palo", CamaraCliente.tienePalo());
            movil().keyPressed(GLFW.GLFW_KEY_P, 0, 0);
            comprobar("P no pasa al palo", CamaraCliente.palo());
        });
        sin("selfie_foto", 80, () -> movil().keyPressed(GLFW.GLFW_KEY_SPACE, 0, 0));
        sin("selfie_comprobar", 2, () -> {
            comprobar("el servidor no ha guardado el selfie", CamaraCliente.guardadas == 4);
            comprobarUltimaFoto(11, "150_foto_selfie_palo", 10);
            movil().keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
            CamaraCliente.selfie = false;
        });
    }

    private static void galeriaYVideo() {
        final int arriba = Vista.ARRIBA;
        paso("151_galeria", 60, () -> {
            comprobar("al salir de la cámara no vuelve la vista de antes", Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON
                    && !CamaraCliente.enUso());
            abrirApp("fotos");
        });
        // un vídeo de verdad: V, un clic empieza, el jugador gira y otro clic para
        sin("video_modo", 10, () -> {
            FotosCliente.GALERIA.clear();
            abrirApp("camara");
            movil().keyPressed(GLFW.GLFW_KEY_V, 0, 0);
            comprobar("V no pasa la cámara a vídeo", CamaraCliente.video);
        });
        sin("video_empezar", 2, () -> {
            comprobar("no se puede empezar a grabar", GrabadoraCliente.listo());
            movil().mouseClicked(0, 0, 0);
            comprobar("el clic no empieza a grabar", GrabadoraCliente.grabando());
        });
        for (int i = 0; i < 6; i++) {
            Runnable girar = () -> {
                var p = Minecraft.getInstance().player;
                p.setYRot(p.getYRot() + 9.0F);
                comprobar("la grabación se ha parado sola", GrabadoraCliente.grabando());
            };
            if (i == 3) paso("152_video_grabando", 8, girar);
            else sin("video_girar_" + i, 8, girar);
        }
        sin("video_parar", 5, () -> movil().mouseClicked(0, 0, 0));
        sin("video_subiendo", 120, () -> {});
        sin("video_comprobar", 5, () -> {
            var r = GrabadoraCliente.ultimo;
            comprobar("no se ha grabado el vídeo", r != null);
            comprobar("el servidor no ha guardado el vídeo", GrabadoraCliente.guardados == 1);
            comprobar("el vídeo ha salido negro o liso: " + r.coloresMin() + " colores", r.coloresMin() >= 40 && r.brilloMedio() > 15);
            CamaraCliente.video = false;
            Minecraft.getInstance().setScreen(null);
            enServidor(sp -> {
                DatosFotos.Foto f = DatosFotos.de(sp.server).pagina(sp.getUUID(), Long.MAX_VALUE, 1).get(0);
                comprobar("lo último de la galería no es el vídeo", f.video());
                videoId = f.id;
            });
        });
        paso("153_video_reproduciendo", 40, () -> {
            comprobar("no se sabe cuál es el vídeo", !videoId.isEmpty());
            abrirVista(new VistaFoto(videoId, 360, 480, System.currentTimeMillis(), true, "", 1500));
        });
        sin("video_se_reproduce", 2, () -> {
            var rep = VideosCliente.hay("vista:" + videoId);
            comprobar("el vídeo no ha llegado o no se reproduce", rep != null && rep.listo() && !rep.roto());
        });
    }

    private static void chat() {
        final int w = Vista.W, h = Vista.H;
        // el vídeo, a un chat: desde su vista, «Mandar» y el chat de Ana
        paso("154_chat_foto_video", 50, () -> {
            movil().vista().clic(w / 2.0, h - Vista.ABAJO - 10, 0);
            comprobar("no se abre la lista de chats para mandar el vídeo", movil().vista() instanceof VistaElegirChat);
            ((VistaElegirChat) movil().vista()).mandar(chatAna);
            // la foto de Ana queda arriba, fuera de la vista (debajo van las notas): su miniatura se pide como al verla
            FotosCliente.imagen(fotoDeAna, FotosCliente.Forma.MINI);
        });
        // ya bajada, la primera vez que se pide se descomprime aparte: se pide antes de mirarla
        sin("chat_mini", 10, () -> FotosCliente.imagen(fotoDeAna, FotosCliente.Forma.MINI));
        sin("chat_comprobar", 2, () -> {
            comprobar("al mandar el vídeo no se abre el chat", movil().vista() instanceof VistaChat);
            // lo que se ve de verdad: las fotos y vídeos de las burbujas no salen lisos
            comprobarFotosDelChat("154_chat_foto_video");
            var conv = ChatsCliente.conversacion(chatAna);
            var m = conv.mensajes.lastEntry().getValue();
            comprobar("en el chat no está mi vídeo", m.tipoAdjunto().equals("foto") && m.adjunto().getString("id").equals(videoId));
            comprobar("no ha llegado la miniatura de la foto de Ana", FotosCliente.imagen(fotoDeAna, FotosCliente.Forma.MINI) != null);
        });
        // y una nota de voz de Ana después del vídeo: su burbuja con la forma de onda
        sin("nota_nueva", 20, () -> enServidor(sp -> {
            Chat c = DatosChats.de(sp.server).chat(chatAna);
            Chats.escribir(sp.server, c, id(ANA), ANA, "", notaDeMentira("2a3b4c5d6e7f8091", 12300));
        }));
        paso("155_chat_nota_voz", 30, () -> {
            var conv = ChatsCliente.conversacion(chatAna);
            comprobar("no ha llegado la nota de voz", conv.mensajes.lastEntry().getValue().tipoAdjunto().equals(NotasVoz.TIPO));
        });
    }

    private static void minegramYMapa() {
        paso("156_minegram", 60, () -> {
            Minecraft.getInstance().setScreen(null);
            abrirApp("minegram");
        });
        paso("157_minegram_publicacion", 40, () -> {
            comprobar("no se ha publicado la foto de Ana", pubDeAna >= 0);
            abrirVista(new VistaPublicacion(pubDeAna));
        });
        sin("mapa_ubicacion", 60, () -> enServidor(sp -> Ubicacion.actualizar(sp.server)));
        paso("158_mapa", 60, () -> {
            Minecraft.getInstance().setScreen(null);
            abrirApp("mapa");
        });
    }

    private static void conservado() {
        // la app Cámaras: una cámara de vigilancia mirando a las columnas de colores
        sin("camaras_poner", 40, () -> {
            Minecraft.getInstance().setScreen(null);
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                BlockPos o = Pasos.origen(sp);
                BlockPos pos = o.offset(0, 3, -1);
                l.setBlockAndUpdate(pos, com.miscelanea.camaras.CamarasRegistro.VIGILANCIA.get().defaultBlockState()
                        .setValue(com.miscelanea.camaras.Montaje.FACING, Direction.NORTH));
                if (l.getBlockEntity(pos) instanceof com.miscelanea.camaras.VigilanciaBlockEntity v) {
                    v.canal(7);
                    v.nombre("Plaza");
                }
                camara = pos;
            });
        });
        paso("159_camaras_vigilancia", 100, () -> abrirApp("camaras"));
        sin("camaras_comprobar", 2, () -> {
            Miscelanea.LOGGER.info("[PruebaCI] cámaras: {}", com.miscelanea.client.camaras.CamarasCliente.estado(7));
            comprobar("la app Cámaras no enseña la cámara 7", VistaCamaras.canalVisto == 7);
        });
        // un marco con una foto de la galería nueva, de frente
        sin("marco_poner", 40, () -> {
            Minecraft.getInstance().setScreen(null);
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                if (camara != null) l.setBlockAndUpdate(camara, Blocks.AIR.defaultBlockState());
                BlockPos o = Pasos.origen(sp);
                BlockPos pos = o.offset(0, 1, -2);
                l.setBlockAndUpdate(pos.below(), Blocks.OAK_PLANKS.defaultBlockState());
                l.setBlockAndUpdate(pos, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState().setValue(MarcoFotoBlock.FACING, Direction.SOUTH));
                if (l.getBlockEntity(pos) instanceof MarcoFotoBlockEntity be) {
                    var fotos = com.miscelanea.movil.marco.Marcos.galeria(sp);
                    comprobar("no hay fotos para el marco", !fotos.isEmpty());
                    be.poner(fotos.get(0).id, 0);
                }
                marco = pos;
                Pasos.mirar(sp, 18.0F);
                sp.getInventory().selected = 3;
            });
        });
        paso("160_marco_foto", 60, () -> {});
        sin("marco_comprobar", 2, () -> {
            var be = Minecraft.getInstance().level.getBlockEntity(marco);
            comprobar("el marco no tiene la foto en el cliente", be instanceof MarcoFotoBlockEntity m && !m.id().isEmpty()
                    && FotosCliente.imagen(m.id(), FotosCliente.Forma.MINI) != null);
            enServidor(sp -> {
                sp.serverLevel().setBlockAndUpdate(marco, Blocks.AIR.defaultBlockState());
                sp.serverLevel().setBlockAndUpdate(marco.below(), Blocks.AIR.defaultBlockState());
            });
        });
    }
}
