package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.Canal;
import com.miscelanea.base.CanalPacket;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.chats.Mensaje;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.fotos.DatosFotos;
import com.miscelanea.movil.fotos.Flash;
import com.miscelanea.movil.fotos.Fotos;
import com.miscelanea.movil.fotos.ImportarGaleria;
import com.miscelanea.movil.fotos.Imagenes;
import com.miscelanea.movil.fotos.VideoArchivo;
import com.miscelanea.movil.fotos.Videos;
import com.miscelanea.movil.marco.MarcoFotoBlockEntity;
import com.miscelanea.movil.marco.Marcos;
import com.miscelanea.movil.red.Bajadas;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.movil.red.Subidas;
import com.miscelanea.movil.voz.NotasVoz;
import com.miscelanea.movil.voz.SonidoMvz;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * Lo que Miscelánea tenía y Nova 3 no, enchufado al móvil nuevo: las notas de voz de los chats, el sonido de los vídeos,
 * el flash que deslumbra, los marcos de fotos (con los de antes) y la importación de la galería vieja. Se pide todo como
 * lo pediría un cliente ({@link MovilRed#despachar}) y se mira lo que contesta el servidor ({@code MovilRed.CANAL.salida}).
 * El trabajo de fondo se hace en el mismo hilo para poder mirarlo al momento.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class ConservadoPruebas {

    private static ServerPlayer jugador(GameTestHelper h, String nombre, boolean conMovil) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("cons_" + nombre).getBytes()), nombre));
        j.getInventory().clearContent();
        if (conMovil) j.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        return j;
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    private record Envio(UUID para, String app, String tipo, byte[] datos) {
        boolean es(ServerPlayer j, String queApp, String queTipo) {
            return para.equals(j.getUUID()) && app.equals(queApp) && tipo.equals(queTipo);
        }

        FriendlyByteBuf leer() {
            return new FriendlyByteBuf(Unpooled.wrappedBuffer(datos));
        }
    }

    /** Hace algo con todo el trabajo de fondo en este hilo y devuelve lo que el servidor ha mandado por el móvil. */
    private static List<Envio> capturar(Runnable que) {
        List<Envio> enviado = new ArrayList<>();
        BiConsumer<ServerPlayer, CanalPacket.AlCliente> antes = MovilRed.CANAL.salida;
        Executor fondo = Fotos.fondo, disco = Fotos.disco, vozDisco = NotasVoz.disco, vozFondo = NotasVoz.fondo, videos = Videos.fondo, bajadas = Bajadas.disco;
        MovilRed.CANAL.salida = (quien, m) -> enviado.add(new Envio(quien.getUUID(), m.grupo(), m.tipo(), m.datos()));
        Fotos.fondo = Runnable::run;
        Fotos.disco = Runnable::run;
        NotasVoz.disco = Runnable::run;
        NotasVoz.fondo = Runnable::run;
        Videos.fondo = Runnable::run;
        Bajadas.disco = Runnable::run;
        try {
            que.run();
        } finally {
            MovilRed.CANAL.salida = antes;
            Fotos.fondo = fondo;
            Fotos.disco = disco;
            NotasVoz.disco = vozDisco;
            NotasVoz.fondo = vozFondo;
            Videos.fondo = videos;
            Bajadas.disco = bajadas;
        }
        return enviado;
    }

    private static FriendlyByteBuf ultimo(List<Envio> enviado, ServerPlayer j, String app, String tipo) {
        for (int i = enviado.size() - 1; i >= 0; i--)
            if (enviado.get(i).es(j, app, tipo)) return enviado.get(i).leer();
        return null;
    }

    /** Lo que le ha llegado entero a ese jugador con esa clave por las bajadas de esa app, o null. */
    private static byte[] bajado(List<Envio> enviado, ServerPlayer j, String app, String clave) {
        byte[] todo = null;
        int llegados = 0;
        for (Envio e : enviado) {
            if (!e.es(j, app, "bajada")) continue;
            FriendlyByteBuf b = e.leer();
            if (!b.readUtf().equals(clave)) continue;
            int total = b.readVarInt(), i = b.readVarInt();
            byte[] t = b.readByteArray();
            if (todo == null) todo = new byte[total];
            System.arraycopy(t, 0, todo, i * Subidas.TROZO, t.length);
            llegados += t.length;
        }
        return todo != null && llegados == todo.length ? todo : null;
    }

    /** Sube algo por {@link Subidas} como lo haría el cliente y dice en qué acabó: hecha, sigue, el motivo o nada. */
    private static String subir(ServerPlayer j, String app, String tipo, int ref, byte[] datos) {
        int n = Subidas.trozos(datos.length);
        List<Envio> enviado = capturar(() -> {
            Subidas.reiniciarTopes();
            Chats.reiniciarTopes();
            MovilRed.despachar(j, app, "subir", buf(b -> {
                b.writeUtf(tipo);
                b.writeVarInt(ref);
                b.writeVarInt(datos.length);
                b.writeVarInt(n);
            }));
            for (int i = 0; i < n; i++) {
                int k = i;
                byte[] t = Arrays.copyOfRange(datos, k * Subidas.TROZO, Math.min(datos.length, (k + 1) * Subidas.TROZO));
                MovilRed.despachar(j, app, "trozo", buf(b -> {
                    b.writeVarInt(ref);
                    b.writeVarInt(k);
                    b.writeByteArray(t);
                }));
            }
        });
        String r = "nada";
        for (Envio e : enviado) {
            if (!e.es(j, app, "subida")) continue;
            FriendlyByteBuf b = e.leer();
            if (b.readVarInt() != ref) continue;
            int estado = b.readVarInt();
            String esta = estado == Subidas.SIGUE ? "sigue" : estado == Subidas.HECHA ? "hecha" : b.readUtf();
            // el primer rechazo es el que cuenta (los trozos de detrás de una subida rechazada dicen «caducada»)
            if (r.equals("nada") || r.equals("sigue")) r = esta;
        }
        return r;
    }

    // ------------------------------------------------------------------ sonido de mentira

    /** Un sonido con esa forma: {@code tramas} paquetes de unos pocos bytes (no hace falta que sea Opus de verdad). */
    private static byte[] sonido(int tramas) {
        List<byte[]> p = new ArrayList<>();
        for (int i = 0; i < tramas; i++) p.add(new byte[]{(byte) i, 1, 2, 3, 4, 5});
        return SonidoMvz.escribir(p);
    }

    /** Lo que sube el cliente para una nota de voz: el chat, la forma de onda y el sonido. */
    private static byte[] nota(int chat, byte[] sonido) {
        ByteBuffer b = ByteBuffer.allocate(NotasVoz.CABECERA + sonido.length);
        b.putInt(chat);
        for (int i = 0; i < NotasVoz.ONDA; i++) b.put((byte) (i * 6));
        b.put(sonido);
        return b.array();
    }

    private static Mensaje ultimoMensaje(GameTestHelper h, int chat) {
        Chat c = DatosChats.de(h.getLevel().getServer()).chat(chat);
        return c == null ? null : c.ultimo();
    }

    // ================================================================== notas de voz

    /**
     * Una nota de voz sube por trozos, se comprueba, se guarda y entra en el chat como un mensaje más (lo que dura sale de
     * contar sus tramas). La oye quien está en el chat; quien no, recibe lo mismo que si no existiera.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void notaDeVozAlChat(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "nv_ana", true), beto = jugador(h, "nv_beto", true), carla = jugador(h, "nv_carla", true);
        Chat c = Chats.abrirPrivado(ana, beto.getUUID());
        comprobar(c != null, "no se abre el chat");
        byte[] s = sonido(60);
        String r = subir(ana, Chats.APP.id(), NotasVoz.TIPO, 1, nota(c.id, s));
        comprobar(r.equals("hecha"), "una nota de voz normal no entra: " + r);
        Mensaje m = ultimoMensaje(h, c.id);
        comprobar(m != null && m.tipoAdjunto().equals(NotasVoz.TIPO), "el último mensaje no es la nota: " + m);
        String id = m.adjunto().getString("id");
        comprobar(NotasVoz.idValido(id) && m.adjunto().getInt("ms") == 60 * SonidoMvz.MS_TRAMA && m.adjunto().getByteArray("onda").length == NotasVoz.ONDA,
                "la nota no lleva su id, lo que dura y su onda: " + m.adjunto());
        comprobar(Files.isRegularFile(NotasVoz.carpeta(h.getLevel().getServer()).resolve(id + ".mvz")), "el archivo de la nota no está");

        // Beto la oye
        List<Envio> e = capturar(() -> {
            MovilRed.despachar(beto, Chats.APP.id(), "voz", buf(b -> {
                b.writeVarInt(c.id);
                b.writeUtf(id);
            }));
            Bajadas.vaciar(h.getLevel().getServer());
        });
        comprobar(Arrays.equals(bajado(e, beto, Chats.APP.id(), NotasVoz.CLAVE + id), s), "a Beto no le llega la nota tal cual");
        // Carla no está en el chat: como si no existiera
        e = capturar(() -> {
            MovilRed.despachar(carla, Chats.APP.id(), "voz", buf(b -> {
                b.writeVarInt(c.id);
                b.writeUtf(id);
            }));
            Bajadas.vaciar(h.getLevel().getServer());
        });
        comprobar(bajado(e, carla, Chats.APP.id(), NotasVoz.CLAVE + id) == null && ultimo(e, carla, Chats.APP.id(), "voz_no") != null,
                "a quien no está en el chat le llega la nota");
        // ni con un id cualquiera
        e = capturar(() -> MovilRed.despachar(beto, Chats.APP.id(), "voz", buf(b -> {
            b.writeVarInt(c.id);
            b.writeUtf("0123456789abcdef");
        })));
        comprobar(ultimo(e, beto, Chats.APP.id(), "voz_no") != null, "con un id que no está en el chat no se contesta «no hay»");
        h.succeed();
    }

    /** Lo que un cliente trucado podría mandar como nota de voz no entra: ni en otro chat, ni corta, ni larga, ni rota, ni apagadas. */
    @GameTest(template = Pruebas.VACIA)
    public static void notaDeVozRechazos(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "nvr_ana", true), beto = jugador(h, "nvr_beto", true), carla = jugador(h, "nvr_carla", true);
        Chat c = Chats.abrirPrivado(ana, beto.getUUID()), otro = Chats.abrirPrivado(beto, carla.getUUID());
        comprobar(c != null && otro != null, "no se abren los chats");
        Mensaje antes = ultimoMensaje(h, otro.id);
        // en un chat en el que no está
        comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 2, nota(otro.id, sonido(60))).equals(NotasVoz.NO_VALE), "entra una nota en un chat ajeno");
        comprobar(ultimoMensaje(h, otro.id) == antes, "el chat ajeno ha cambiado");
        // demasiado corta
        comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 3, nota(c.id, sonido(10))).equals(NotasVoz.CORTA), "entra una nota de 200 ms");
        // con la forma rota: lo que dice la cabecera no cuadra con lo que hay
        byte[] roto = sonido(60);
        roto[7] = 70;
        comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 4, nota(c.id, roto)).equals(NotasVoz.NO_VALE), "entra una nota con la forma rota");
        byte[] pegado = Arrays.copyOf(sonido(60), sonido(60).length + 5);
        comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 5, nota(c.id, pegado)).equals(NotasVoz.NO_VALE), "entra una nota con algo pegado detrás");
        // más larga de lo que se admite
        MovilDePrueba.conOpcion(NotasVoz.SEGUNDOS, 3, () -> comprobar(
                subir(ana, Chats.APP.id(), NotasVoz.TIPO, 6, nota(c.id, sonido(3 * 50 + 10))).equals(NotasVoz.NO_VALE), "entra una nota más larga que el tope"));
        // más grande de lo que se admite (se rechaza al empezar)
        MovilDePrueba.conOpcion(NotasVoz.MAX_KB, 8, () -> {
            byte[] gorda = SonidoMvz.escribir(java.util.Collections.nCopies(60, new byte[200]));
            String r = subir(ana, Chats.APP.id(), NotasVoz.TIPO, 7, nota(c.id, gorda));
            comprobar(r.equals(Subidas.GRANDE), "entra una nota más grande que el tope: " + r + " (" + gorda.length + " bytes)");
        });
        // con las notas apagadas
        MovilDePrueba.conOpcion(NotasVoz.ACTIVAS, false, () -> comprobar(
                subir(ana, Chats.APP.id(), NotasVoz.TIPO, 8, nota(c.id, sonido(60))).equals(NotasVoz.APAGADAS), "entra una nota con las notas apagadas"));
        // sin móvil no se atiende nada
        ServerPlayer sin = jugador(h, "nvr_sin", false);
        comprobar(subir(sin, Chats.APP.id(), NotasVoz.TIPO, 9, nota(c.id, sonido(60))).equals("nada"), "sin móvil se atiende una nota");
        comprobar(ultimoMensaje(h, c.id) == null || !NotasVoz.TIPO.equals(ultimoMensaje(h, c.id).tipoAdjunto()), "ha entrado alguna nota mala");
        h.succeed();
    }

    /** La forma del sonido: lo que se admite y lo que no (Java puro, lo usan el servidor y el cliente). */
    @GameTest(template = Pruebas.VACIA)
    public static void formaDelSonido(GameTestHelper h) {
        byte[] s = sonido(25);
        comprobar(SonidoMvz.valido(s, 25) && !SonidoMvz.valido(s, 24), "el tope de tramas no se mira");
        comprobar(SonidoMvz.duracion(s, 100) == 500, "lo que dura no sale de las tramas");
        comprobar(SonidoMvz.tramas(SonidoMvz.recortar(s, 10)) == 10 && SonidoMvz.valido(SonidoMvz.recortar(s, 10), 10), "recortar no deja un sonido válido");
        comprobar(!SonidoMvz.valido(new byte[]{'M', 'V', 'Z', '1', 0, 0, 0, 0}, 10), "vale un sonido sin tramas");
        comprobar(!SonidoMvz.valido(new byte[]{'X', 'V', 'Z', '1', 0, 0, 0, 1, 0, 0}, 10), "vale un sonido sin su cabecera");
        byte[] grande = SonidoMvz.escribir(List.of(new byte[SonidoMvz.MAX_PAQUETE + 1]));
        comprobar(!SonidoMvz.valido(grande, 10), "vale un paquete más grande de lo que puede ser");
        h.succeed();
    }

    // ================================================================== el sonido de los vídeos

    private static byte[] fotograma(int w, int hh, int tono) {
        int[] px = new int[w * hh];
        for (int i = 0; i < px.length; i++) px[i] = (tono << 16) | ((i % w) * 255 / w << 8) | 40;
        return Imagenes.jpeg(Imagenes.deEnteros(px, w, hh), 0.8F);
    }

    /** Un vídeo de 2 s y 10 fps, con o sin ese sonido. */
    private static byte[] video(byte[] sonido) {
        int n = 20;
        int[] t = new int[n];
        List<byte[]> f = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            t[i] = i * 100;
            f.add(fotograma(64, 96, i * 10));
        }
        return VideoArchivo.escribir(64, 96, 2000, t, f, sonido);
    }

    /**
     * Un vídeo con sonido se guarda con su sonido tal cual (se comprueba su forma y que no dure más que el vídeo); sin
     * sonido admitido en el servidor, o con un sonido roto o más largo, no se guarda.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void videoConSonido(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        UUID dueno = UUID.nameUUIDFromBytes("cons_vs_ana".getBytes());
        byte[] son = sonido(90);
        DatosFotos.Foto f = Videos.guardarYa(s, dueno, video(son));
        byte[] guardado = Files.readAllBytes(Fotos.archivoVideo(s, f.id));
        VideoArchivo.Indice ix = VideoArchivo.leer(guardado, Videos.limites());
        comprobar(Arrays.equals(ix.sonido(guardado), son), "el sonido no se guarda tal cual");
        comprobar(f.video() && f.duracion == 2000, "el vídeo no se apunta con su duración");
        // sin sonido también vale
        DatosFotos.Foto mudo = Videos.guardarYa(s, dueno, video(null));
        byte[] g2 = Files.readAllBytes(Fotos.archivoVideo(s, mudo.id));
        comprobar(VideoArchivo.leer(g2, Videos.limites()).sonido(g2) == null, "un vídeo mudo sale con sonido");

        // lo que no vale
        String[] motivo = new String[1];
        for (byte[] malo : new byte[][]{sonido(2000 / SonidoMvz.MS_TRAMA + 30), Arrays.copyOf(son, son.length - 3)}) {
            try {
                Videos.guardarYa(s, dueno, video(malo));
                motivo[0] = "guardado";
            } catch (Imagenes.NoVale e) {
                motivo[0] = e.getMessage();
            }
            comprobar(VideoArchivo.SONIDO.equals(motivo[0]), "un vídeo con el sonido malo acaba en " + motivo[0]);
        }
        MovilDePrueba.conOpcion(Videos.SONIDO, false, () -> {
            try {
                Videos.guardarYa(s, dueno, video(son));
                motivo[0] = "guardado";
            } catch (Exception e) {
                motivo[0] = e.getMessage();
            }
            comprobar(VideoArchivo.SONIDO.equals(motivo[0]), "sin sonido admitido, un vídeo con sonido acaba en " + motivo[0]);
        });
        // al armarlo, el sonido se recorta a lo que dura el vídeo
        VideoArchivo.Limites l = Videos.limites(15, true);
        int[] t = {0, 100, 200, 300, 400};
        List<byte[]> fs = new ArrayList<>();
        for (int i = 0; i < 5; i++) fs.add(fotograma(64, 96, i * 40));
        VideoArchivo.Armado a = VideoArchivo.armar(64, 96, t, fs, 500, 100, Videos.maxBytes(), l, sonido(200));
        comprobar(a != null, "no se arma un vídeo con sonido");
        VideoArchivo.Indice ia = VideoArchivo.leer(a.datos(), l);
        comprobar(SonidoMvz.tramas(ia.sonido(a.datos())) <= a.duracion() / SonidoMvz.MS_TRAMA, "el sonido armado dura más que el vídeo");
        h.succeed();
    }

    // ================================================================== el flash

    /**
     * El fogonazo llega a quien está delante y mira a la cámara, no a quien está detrás o de espaldas; y solo cuando
     * llega la foto de ese flash (un flash sin foto no deslumbra).
     */
    @GameTest(template = Pruebas.VACIA)
    public static void flashDeslumbra(GameTestHelper h) {
        Vec3 ojo = new Vec3(0, 0, 0), al = new Vec3(0, 0, 1);
        comprobar(Flash.fuerza(ojo, al, new Vec3(0, 0, 4), new Vec3(0, 0, -1)) > 0.5F, "de frente y cerca no deslumbra");
        comprobar(Flash.fuerza(ojo, al, new Vec3(0, 0, 4), new Vec3(0, 0, 1)) == 0, "de espaldas deslumbra");
        comprobar(Flash.fuerza(ojo, al, new Vec3(0, 0, -4), new Vec3(0, 0, 1)) == 0, "detrás de la cámara deslumbra");
        comprobar(Flash.fuerza(ojo, al, new Vec3(0, 0, Flash.ALCANCE + 1), new Vec3(0, 0, -1)) == 0, "muy lejos deslumbra");

        ServerPlayer ana = jugador(h, "fl_ana", true), beto = jugador(h, "fl_beto", true), carla = jugador(h, "fl_carla", true);
        colocarFlash(h, ana, beto, carla);
        Function<ServerPlayer, Collection<ServerPlayer>> antes = Flash.candidatos;
        MinecraftServer s = h.getLevel().getServer();
        boolean pvp = s.isPvpAllowed();
        // el servidor de las pruebas viene sin PvP: sin él el flash no deslumbra a jugadores
        s.setPvpAllowed(true);
        Flash.candidatos = j -> List.of(ana, beto, carla);
        Flash.reiniciar();
        try {
            // pedir el flash da luz, pero no deslumbra a nadie
            List<Envio> e = capturar(() -> MovilRed.despachar(ana, Fotos.CAMARA.id(), "flash", buf(b -> {})));
            comprobar(ultimo(e, beto, Fotos.CAMARA.id(), "deslumbrar") == null, "un flash sin foto deslumbra");
            // llega su foto: el fogonazo, a quien toca
            List<ServerPlayer> deslumbrados = new ArrayList<>();
            e = capturar(() -> deslumbrados.addAll(Flash.alLlegarFoto(ana)));
            comprobar(deslumbrados.contains(beto) && !deslumbrados.contains(carla) && !deslumbrados.contains(ana),
                    "el flash deslumbra a quien no toca: " + deslumbrados.size());
            comprobar(ultimo(e, beto, Fotos.CAMARA.id(), "deslumbrar") != null && ultimo(e, carla, Fotos.CAMARA.id(), "deslumbrar") == null,
                    "el fogonazo no llega a quien toca");
            // otra foto sin flash nuevo: nada
            comprobar(Flash.alLlegarFoto(ana).isEmpty(), "una foto sin su flash deslumbra");
        } finally {
            s.setPvpAllowed(pvp);
            Flash.candidatos = antes;
            Flash.reiniciar();
        }
        h.succeed();
    }

    /** Ana en el centro mirando al sur; Beto delante mirándola; Carla detrás. */
    private static void colocarFlash(GameTestHelper h, ServerPlayer ana, ServerPlayer beto, ServerPlayer carla) {
        BlockPos base = h.absolutePos(new BlockPos(2, 3, 2));
        ana.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
        beto.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 4.5, 180, 0);
        if (carla != null) carla.moveTo(base.getX() + 0.5, base.getY(), base.getZ() - 3.5, 180, 0);
    }

    /**
     * El flash no sirve de arma: la foto que llega tarde no deslumbra, a cada víctima como mucho un fogonazo cada 3 s,
     * sin PvP no deslumbra a jugadores, ni desde el vanish, ni a través de una pared, ni con la cámara apagada; un vídeo
     * con flash da un fogonazo al empezar, uno solo.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void flashNoEsUnArma(GameTestHelper h) {
        MinecraftServer s = h.getLevel().getServer();
        ServerPlayer ana = jugador(h, "fla_ana", true), beto = jugador(h, "fla_beto", true);
        colocarFlash(h, ana, beto, null);
        Function<ServerPlayer, Collection<ServerPlayer>> antes = Flash.candidatos;
        java.util.function.LongSupplier hora = Flash.ahora;
        java.util.function.BiPredicate<ServerPlayer, UUID> vanish = Agenda.verConectado;
        boolean pvp = s.isPvpAllowed();
        long[] t = {1_000_000L};
        Flash.candidatos = j -> List.of(ana, beto);
        Flash.ahora = () -> t[0];
        Flash.reiniciar();
        s.setPvpAllowed(true);
        try {
            // la foto llega demasiado tarde: nada
            capturar(() -> Flash.pedir(ana));
            t[0] += Flash.MS_ESPERA_FOTO + 1;
            comprobar(capturarDeslumbrados(() -> Flash.alLlegarFoto(ana)).isEmpty(), "una foto que llega tarde deslumbra");
            // tope por víctima
            comprobar(capturarDeslumbrados(() -> Flash.deslumbrar(ana)).contains(beto), "de frente no deslumbra");
            t[0] += 1000;
            comprobar(capturarDeslumbrados(() -> Flash.deslumbrar(ana)).isEmpty(), "deslumbra dos veces al mismo en menos de 3 s");
            t[0] += Flash.MS_ENTRE_DESLUMBRES;
            comprobar(capturarDeslumbrados(() -> Flash.deslumbrar(ana)).contains(beto), "pasados 3 s ya no deslumbra");
            // sin PvP
            t[0] += Flash.MS_ENTRE_DESLUMBRES;
            s.setPvpAllowed(false);
            comprobar(capturarDeslumbrados(() -> Flash.deslumbrar(ana)).isEmpty(), "sin PvP deslumbra a un jugador");
            s.setPvpAllowed(true);
            // en vanish (Beto no la ve)
            Agenda.verConectado = (para, quien) -> !quien.equals(ana.getUUID());
            comprobar(capturarDeslumbrados(() -> Flash.deslumbrar(ana)).isEmpty(), "desde el vanish deslumbra");
            Agenda.verConectado = vanish;
            // una pared en medio
            BlockPos pared = BlockPos.containing(ana.getX(), ana.getEyeY(), ana.getZ() + 2);
            h.getLevel().setBlockAndUpdate(pared, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            comprobar(capturarDeslumbrados(() -> Flash.deslumbrar(ana)).isEmpty(), "deslumbra a través de una pared");
            h.getLevel().setBlockAndUpdate(pared, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            // con la cámara apagada ni se atiende
            MovilDePrueba.conOpcion(com.miscelanea.movil.Apps.claveActiva(Fotos.CAMARA.id()), false, () ->
                    comprobar(!MovilRed.despachar(ana, Fotos.CAMARA.id(), "flash", buf(b -> {})), "con la cámara apagada se atiende el flash"));
            // un vídeo: el fogonazo al empezar, uno solo
            ServerPlayer dani = jugador(h, "fla_dani", true);
            dani.moveTo(ana.getX(), ana.getY(), ana.getZ(), 0, 0);
            Flash.candidatos = j -> List.of(dani, beto);
            t[0] += Flash.MS_ENTRE_DESLUMBRES;
            List<Envio> e = capturar(() -> {
                MovilRed.despachar(dani, Fotos.CAMARA.id(), "grabando", buf(b -> b.writeBoolean(true)));
                MovilRed.despachar(dani, Fotos.CAMARA.id(), "flash", buf(b -> {}));
            });
            comprobar(ultimo(e, beto, Fotos.CAMARA.id(), "deslumbrar") != null, "el flash al empezar un vídeo no deslumbra");
            comprobar(Flash.grabando(dani.getUUID()), "no se apunta el vídeo en marcha");
            capturar(() -> MovilRed.despachar(dani, Fotos.CAMARA.id(), "grabando", buf(b -> b.writeBoolean(false))));
            comprobar(!Flash.grabando(dani.getUUID()), "el vídeo sigue en marcha al pararlo");
        } finally {
            Flash.candidatos = antes;
            Flash.ahora = hora;
            Agenda.verConectado = vanish;
            s.setPvpAllowed(pvp);
            Flash.reiniciar();
        }
        h.succeed();
    }

    private static List<ServerPlayer> capturarDeslumbrados(java.util.function.Supplier<List<ServerPlayer>> que) {
        List<ServerPlayer> l = new ArrayList<>();
        capturar(() -> l.addAll(que.get()));
        return l;
    }

    // ================================================================== los marcos

    /**
     * Con el móvil en la mano, el marco pasa por las fotos de la galería (no los vídeos); su foto la puede pedir
     * cualquiera que esté cerca, lleve o no móvil, con la posición del marco; nadie más.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void marcoConFotosNuevas(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        ServerPlayer ana = jugador(h, "mc_ana", true), carla = jugador(h, "mc_carla", false);
        List<String> ids = new ArrayList<>();
        capturar(() -> {
            try {
                for (int i = 0; i < 2; i++) ids.add(Fotos.guardarYa(s, ana.getUUID(), fotograma(120, 160, 60 + i * 80)).id);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        h.getLevel().setBlock(pos, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        MarcoFotoBlockEntity be = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(pos);
        comprobar(be != null, "no está el marco");
        Marcos.Puesta p1 = Marcos.siguiente(ana, be, 1);
        comprobar(p1 != null && p1.total() == 2 && be.id().equals(ids.get(0)), "la primera foto del marco no es la más vieja: " + be.id());
        Marcos.siguiente(ana, be, 1);
        comprobar(be.id().equals(ids.get(1)), "el marco no pasa a la siguiente");
        Marcos.siguiente(ana, be, 1);
        comprobar(be.id().equals(ids.get(0)), "el marco no vuelve a empezar");
        comprobar(Marcos.siguiente(carla, be, 1) == null, "quien no tiene fotos pone algo en el marco");

        // la pide Carla, sin móvil, con la posición del marco
        carla.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 0, 0);
        List<Envio> e = capturar(() -> {
            Canal.nuevoSegundo();
            Marcos.CANAL.despachar(carla, "marco", "foto", buf(b -> b.writeBlockPos(pos)));
            Bajadas.vaciar(s);
        });
        comprobar(bajado(e, carla, Fotos.APP.id(), "m:" + be.id()) != null, "a quien pasa por delante no le llega la foto del marco");
        // donde no hay marco, o desde muy lejos: nada
        e = capturar(() -> {
            Canal.nuevoSegundo();
            Marcos.CANAL.despachar(carla, "marco", "foto", buf(b -> b.writeBlockPos(pos.east())));
            Bajadas.vaciar(s);
        });
        comprobar(e.stream().noneMatch(x -> x.es(carla, Fotos.APP.id(), "bajada")), "se manda una foto donde no hay marco");
        carla.moveTo(pos.getX() + 200.5, pos.getY(), pos.getZ(), 0, 0);
        e = capturar(() -> {
            Canal.nuevoSegundo();
            Marcos.CANAL.despachar(carla, "marco", "foto", buf(b -> b.writeBlockPos(pos)));
            Bajadas.vaciar(s);
        });
        comprobar(e.stream().noneMatch(x -> x.es(carla, Fotos.APP.id(), "bajada")), "se manda la foto de un marco que está lejísimos");
        h.succeed();
    }

    /**
     * Un marco del móvil de antes (con el número de una copia vieja) pasa su foto una vez a la galería nueva y la sigue
     * enseñando; otro marco con la misma copia usa la misma foto. El archivo viejo no se toca.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void marcoDeAntesSigueEnsenandoSuFoto(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        int n = 900_000 + Math.floorMod(UUID.randomUUID().hashCode(), 90_000);
        Path vieja = s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("miscelanea_movil").resolve("adjuntos").resolve(n + ".jpg");
        Files.createDirectories(vieja.getParent());
        byte[] jpeg = fotograma(180, 320, 200);
        Files.write(vieja, jpeg);
        BlockPos p1 = h.absolutePos(new BlockPos(1, 2, 1)), p2 = h.absolutePos(new BlockPos(3, 2, 1));
        h.getLevel().setBlock(p1, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        h.getLevel().setBlock(p2, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        MarcoFotoBlockEntity a = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(p1), b = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(p2);
        CompoundTag t = new CompoundTag();
        t.putInt("foto", n);
        t.putInt("indice", 3);
        a.load(t);
        b.load(t);
        comprobar(a.vieja() == n && a.id().isEmpty(), "el marco viejo no se lee");
        int antes = DatosFotos.de(s).todas().size();
        capturar(() -> {
            Marcos.traerVieja(a);
            Marcos.traerVieja(b);
        });
        comprobar(!a.id().isEmpty() && a.id().equals(b.id()), "los marcos de antes no enseñan la foto traída: " + a.id() + " / " + b.id());
        comprobar(DatosFotos.de(s).todas().size() == antes + 1, "la misma foto vieja se trae dos veces");
        DatosFotos.Foto f = DatosFotos.de(s).foto(a.id());
        comprobar(f != null && f.dueno.equals(Marcos.DUENO_VIEJOS), "la foto traída no es de los marcos de antes");
        comprobar(DatosMovil.de(s).general("marcos").getCompound("viejos").getString(Integer.toString(n)).equals(a.id()), "no se apunta lo traído");
        comprobar(Files.isRegularFile(vieja) && Arrays.equals(Files.readAllBytes(vieja), jpeg), "se toca el archivo viejo");
        // se guarda con lo viejo dentro (por si hay que volver)
        CompoundTag g = a.saveWithoutMetadata();
        comprobar(g.getString("id").equals(a.id()) && g.getInt("foto") == n, "el marco no guarda lo nuevo y lo viejo: " + g);
        h.succeed();
    }

    // ================================================================== la galería de antes

    /**
     * Las fotos de la galería vieja pasan una sola vez a la nueva (no los vídeos), por el mismo camino que una subida;
     * queda la marca y una segunda vez no trae nada. Lo viejo no se toca.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void galeriaDeAntesSeImportaUnaVez(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        Path dir = Files.createTempDirectory("miscelanea-galeria-vieja");
        Path indice = dir.resolve("miscelanea_movil.dat"), carpeta = dir.resolve("fotos");
        UUID ana = UUID.nameUUIDFromBytes(("cons_gi_ana_" + System.nanoTime()).getBytes()), beto = UUID.nameUUIDFromBytes(("cons_gi_beto_" + System.nanoTime()).getBytes());
        // Ana: dos fotos y un vídeo; Beto: una foto que falta y otra que no es una imagen
        ListTag perfiles = new ListTag();
        perfiles.add(perfil(ana, new int[]{1, 2, 3}, new int[]{0, 0, 4000}));
        perfiles.add(perfil(beto, new int[]{5, 6}, new int[]{0, 0}));
        CompoundTag datos = new CompoundTag();
        datos.put("perfiles", perfiles);
        CompoundTag raiz = new CompoundTag();
        raiz.put("data", datos);
        NbtIo.writeCompressed(raiz, indice.toFile());
        Files.createDirectories(carpeta.resolve(ana.toString()));
        Files.createDirectories(carpeta.resolve(beto.toString()));
        Files.write(carpeta.resolve(ana.toString()).resolve("1.jpg"), fotograma(180, 320, 30));
        Files.write(carpeta.resolve(ana.toString()).resolve("2.jpg"), fotograma(180, 320, 90));
        Files.write(carpeta.resolve(ana.toString()).resolve("3.jpg"), fotograma(180, 320, 150));
        Files.write(carpeta.resolve(beto.toString()).resolve("6.jpg"), "no es una foto".getBytes());

        DatosFotos d = DatosFotos.de(s);
        CompoundTag marca = d.importado() == null ? null : d.importado().copy();
        try {
            d.ponerImportado(null);
            capturar(() -> ImportarGaleria.importar(s, indice, carpeta));
            comprobar(d.cuantas(ana) == 2, "no se traen las dos fotos de Ana (ni se deja el vídeo): " + d.cuantas(ana));
            comprobar(d.cuantas(beto) == 0, "se trae algo de Beto: " + d.cuantas(beto));
            CompoundTag m = d.importado();
            comprobar(m != null && m.getBoolean("acabada") && m.getInt("fotos") == 2 && m.getInt("saltadas") == 2, "la marca no dice lo que pasó: " + m);
            // una segunda vez no trae nada
            capturar(() -> ImportarGaleria.importar(s, indice, carpeta));
            comprobar(d.cuantas(ana) == 2, "la galería de antes se importa dos veces");
            comprobar(Files.isRegularFile(carpeta.resolve(ana.toString()).resolve("1.jpg")) && Files.isRegularFile(indice), "se toca la galería vieja");

            // con el índice viejo roto, no se importa nada ni se marca
            d.ponerImportado(null);
            Files.write(indice, "roto".getBytes());
            capturar(() -> ImportarGaleria.importar(s, indice, carpeta));
            comprobar(d.importado() == null, "con el índice viejo roto se marca la importación");
        } finally {
            d.ponerImportado(marca);
        }
        h.succeed();
    }

    private static CompoundTag perfil(UUID id, int[] fotos, int[] ms) {
        CompoundTag p = new CompoundTag();
        p.putUUID("id", id);
        p.putString("n", "x");
        ListTag l = new ListTag();
        for (int i = 0; i < fotos.length; i++) {
            CompoundTag f = new CompoundTag();
            f.putInt("id", fotos[i]);
            f.putLong("t", 1_700_000_000_000L + i);
            if (ms[i] > 0) f.putInt("ms", ms[i]);
            l.add(f);
        }
        p.put("fotos", l);
        return p;
    }

    // ================================================================== arreglos de la revisión: notas de voz

    /** Con el disco de las notas lleno no se puede mandar otra (se dice al empezar la subida). */
    @GameTest(template = Pruebas.VACIA)
    public static void notaDeVozConElDiscoLleno(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "nvl_ana", true), beto = jugador(h, "nvl_beto", true);
        Chat c = Chats.abrirPrivado(ana, beto.getUUID());
        comprobar(c != null && NotasVoz.ocupado() >= 0, "no se abre el chat o las notas no se han contado");
        long falta = 512L * 1024 * 1024 - NotasVoz.ocupado() - 100;
        MovilDePrueba.conOpcion(NotasVoz.TOTAL_MB, 512, () -> {
            NotasVoz.sumarOcupadoParaPruebas(falta);
            try {
                String r = subir(ana, Chats.APP.id(), NotasVoz.TIPO, 21, nota(c.id, sonido(60)));
                comprobar(r.equals(NotasVoz.LLENO), "con el disco lleno entra una nota: " + r);
            } finally {
                NotasVoz.sumarOcupadoParaPruebas(-falta);
            }
        });
        h.succeed();
    }

    /** Cada jugador tiene su tope de notas: al llegar, no puede mandar más (los demás sí). */
    @GameTest(template = Pruebas.VACIA)
    public static void notaDeVozTopePorJugador(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "nvt_ana", true), beto = jugador(h, "nvt_beto", true);
        Chat c = Chats.abrirPrivado(ana, beto.getUUID());
        comprobar(c != null, "no se abre el chat");
        MovilDePrueba.conOpcion(NotasVoz.POR_JUGADOR, 1, () -> {
            comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 22, nota(c.id, sonido(60))).equals("hecha"), "la primera nota no entra");
            long[] suyo = NotasVoz.deAutor(ana.getUUID());
            comprobar(suyo != null && suyo[0] == 1 && suyo[1] > 0, "la nota no cuenta en lo de Ana: " + Arrays.toString(suyo));
            String r = subir(ana, Chats.APP.id(), NotasVoz.TIPO, 23, nota(c.id, sonido(60)));
            comprobar(r.equals(NotasVoz.TOPE), "pasado su tope entra otra nota de Ana: " + r);
            comprobar(subir(beto, Chats.APP.id(), NotasVoz.TIPO, 24, nota(c.id, sonido(60))).equals("hecha"), "el tope de Ana frena a Beto");
        });
        h.succeed();
    }

    /**
     * Una nota que se va del historial (o cuyo chat se borra al quedarse sin nadie) ya no la oye nadie: su archivo se
     * borra al momento y deja de contar en el disco y en lo de su autor.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void notaDeVozSeBorraAlIrse(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        ServerPlayer ana = jugador(h, "nvb_ana", true), beto = jugador(h, "nvb_beto", true), carla = jugador(h, "nvb_carla", true);
        Chat c = Chats.abrirPrivado(ana, beto.getUUID());
        comprobar(c != null, "no se abre el chat");
        comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 31, nota(c.id, sonido(60))).equals("hecha"), "la nota no entra");
        String id = c.ultimo().adjunto().getString("id");
        Path archivo = NotasVoz.carpeta(s).resolve(id + ".mvz");
        long tam = Files.size(archivo), antes = NotasVoz.ocupado();
        MovilDePrueba.conOpcion(Chats.HISTORIAL, 10, () -> capturar(() -> {
            for (int i = 0; i < 10; i++) Chats.escribir(s, c, beto.getUUID(), "nvb_beto", "hola " + i, null);
        }));
        comprobar(!NotasVoz.enChat(c, id), "la nota sigue en el historial");
        comprobar(!Files.exists(archivo), "el archivo de una nota que se ha ido del historial sigue ahí");
        comprobar(NotasVoz.ocupado() == antes - tam, "lo que ocupan no baja: " + antes + " -> " + NotasVoz.ocupado());
        comprobar(NotasVoz.deAutor(ana.getUUID())[0] == 0, "la nota sigue contando para Ana");

        // un grupo que se queda sin nadie: sus notas se van con él
        Chat g = Chats.crearGrupo(ana, "Grupo nvb", List.of(beto.getUUID(), carla.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        comprobar(subir(carla, Chats.APP.id(), NotasVoz.TIPO, 32, nota(g.id, sonido(60))).equals("hecha"), "la nota no entra en el grupo");
        String id2 = g.ultimo().adjunto().getString("id");
        Path archivo2 = NotasVoz.carpeta(s).resolve(id2 + ".mvz");
        capturar(() -> {
            Chats.quitar(ana, g.id, carla.getUUID());
            comprobar(Files.exists(archivo2), "al sacar a Carla se borra la nota que los demás aún oyen");
            Chats.salir(beto, g.id);
            Chats.salir(ana, g.id);
        });
        comprobar(DatosChats.de(s).chat(g.id) == null, "el grupo vacío no se borra");
        comprobar(!Files.exists(archivo2), "la nota de un grupo borrado sigue en el disco");
        comprobar(NotasVoz.deAutor(carla.getUUID())[0] == 0, "la nota del grupo borrado sigue contando para Carla");
        h.succeed();
    }

    /** Al salir, las lecturas de notas a medias de ese jugador se olvidan. */
    @GameTest(template = Pruebas.VACIA)
    public static void notaDeVozOlvidaLecturasAlSalir(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "nvs_ana", true), beto = jugador(h, "nvs_beto", true);
        Chat c = Chats.abrirPrivado(ana, beto.getUUID());
        comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 41, nota(c.id, sonido(60))).equals("hecha"), "la nota no entra");
        String id = c.ultimo().adjunto().getString("id");
        // la lectura se queda a medias (el disco no hace nada)
        Executor disco = NotasVoz.disco;
        NotasVoz.disco = r -> {};
        try {
            MovilRed.despachar(beto, Chats.APP.id(), "voz", buf(b -> {
                b.writeVarInt(c.id);
                b.writeUtf(id);
            }));
            comprobar(NotasVoz.leyendo(beto.getUUID()) == 1, "la lectura no se apunta");
            NotasVoz.sale(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(beto));
            comprobar(NotasVoz.leyendo(beto.getUUID()) == 0, "al salir se queda la lectura a medias");
        } finally {
            NotasVoz.disco = disco;
        }
        h.succeed();
    }

    // ================================================================== arreglos de la revisión: el sonido es sonido

    /** Un códec de mentira: «descomprime» lo que no empieza por 0x7F (lo que sí, no se puede) y «comprime» en 3 bytes. */
    private static void conCodecDeMentira(Runnable que) {
        var dec = com.miscelanea.movil.voz.MovilVoz.nuevoDecodificador;
        var cod = com.miscelanea.movil.voz.MovilVoz.nuevoCodificador;
        com.miscelanea.movil.voz.MovilVoz.nuevoDecodificador = () -> new com.miscelanea.movil.voz.MovilVoz.Decodificador() {
            @Override
            public short[] decodificar(byte[] opus) {
                if (opus[0] == 0x7F) throw new IllegalStateException("no es opus");
                if (opus[0] == 0x7E) return new short[480];
                return new short[SonidoMvz.MUESTRAS];
            }

            @Override
            public void cerrar() {}
        };
        com.miscelanea.movil.voz.MovilVoz.nuevoCodificador = () -> new com.miscelanea.movil.voz.MovilVoz.Codificador() {
            @Override
            public byte[] codificar(short[] pcm) {
                return new byte[]{7, 7, 7};
            }

            @Override
            public void cerrar() {}
        };
        try {
            que.run();
        } finally {
            com.miscelanea.movil.voz.MovilVoz.nuevoDecodificador = dec;
            com.miscelanea.movil.voz.MovilVoz.nuevoCodificador = cod;
        }
    }

    /** Un sonido con una trama mala en medio (la 20 empieza por {@code malo}). */
    private static byte[] sonidoConTrama(int tramas, byte malo) {
        List<byte[]> p = new ArrayList<>();
        for (int i = 0; i < tramas; i++) p.add(i == 20 ? new byte[]{malo, 1, 2} : new byte[]{(byte) i, 1, 2, 3, 4, 5});
        return SonidoMvz.escribir(p);
    }

    /**
     * Basura con forma de sonido: tramas de más de 400 bytes, segundos demasiado gordos o bytes al azar no valen; con
     * códec en el servidor, lo que no se puede descomprimir tampoco, y lo que vale se guarda vuelto a comprimir.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void sonidoConBasura(GameTestHelper h) throws Exception {
        comprobar(!SonidoMvz.valido(SonidoMvz.escribir(List.of(new byte[SonidoMvz.MAX_PAQUETE + 1])), 10), "vale una trama de 401 bytes");
        comprobar(SonidoMvz.valido(SonidoMvz.escribir(java.util.Collections.nCopies(50, new byte[150])), 100), "no vale un segundo normal");
        comprobar(!SonidoMvz.valido(SonidoMvz.escribir(java.util.Collections.nCopies(50, new byte[200])), 100), "vale un segundo de 10 KB");
        java.util.Random azar = new java.util.Random(1234);
        for (int i = 0; i < 50; i++) {
            byte[] basura = new byte[8 + azar.nextInt(4000)];
            azar.nextBytes(basura);
            if (i % 2 == 0) System.arraycopy(SonidoMvz.MAGIA, 0, basura, 0, 4);
            comprobar(SonidoMvz.limpiar(basura, 1500) == null, "vale basura al azar (" + i + ")");
        }
        // sin códec en el servidor: la forma basta y se guarda tal cual
        byte[] bueno = sonido(60);
        comprobar(Arrays.equals(SonidoMvz.limpiar(bueno, 100), bueno), "sin códec se cambia el sonido");
        conCodecDeMentira(() -> {
            byte[] limpio = SonidoMvz.limpiar(bueno, 100);
            comprobar(limpio != null && SonidoMvz.tramas(limpio) == 60 && SonidoMvz.paquetes(limpio).stream().allMatch(x -> Arrays.equals(x, new byte[]{7, 7, 7})),
                    "con códec no se vuelve a comprimir");
            comprobar(SonidoMvz.limpiar(sonidoConTrama(60, (byte) 0x7F), 100) == null, "vale una trama que no se puede descomprimir");
            comprobar(SonidoMvz.limpiar(sonidoConTrama(60, (byte) 0x7E), 100) == null, "vale una trama que no dura 20 ms");

            // por las notas: la mala no entra y la buena se guarda vuelta a comprimir
            ServerPlayer ana = jugador(h, "sb_ana", true), beto = jugador(h, "sb_beto", true);
            Chat c = Chats.abrirPrivado(ana, beto.getUUID());
            comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 51, nota(c.id, sonidoConTrama(60, (byte) 0x7F))).equals(NotasVoz.NO_VALE),
                    "entra una nota que no se puede descomprimir");
            comprobar(subir(ana, Chats.APP.id(), NotasVoz.TIPO, 52, nota(c.id, bueno)).equals("hecha"), "no entra una nota buena");
            try {
                byte[] guardado = Files.readAllBytes(NotasVoz.carpeta(h.getLevel().getServer()).resolve(c.ultimo().adjunto().getString("id") + ".mvz"));
                comprobar(Arrays.equals(guardado, limpio), "la nota no se guarda vuelta a comprimir");
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            // y por los vídeos
            String motivo;
            try {
                Videos.guardarYa(h.getLevel().getServer(), UUID.nameUUIDFromBytes("cons_sb_dueno".getBytes()), video(sonidoConTrama(90, (byte) 0x7F)));
                motivo = "guardado";
            } catch (Exception e) {
                motivo = e.getMessage();
            }
            comprobar(VideoArchivo.SONIDO.equals(motivo), "un vídeo con un sonido que no se puede descomprimir acaba en " + motivo);
        });
        // basura como nota de voz, sin códec
        ServerPlayer carla = jugador(h, "sb_carla", true), dani = jugador(h, "sb_dani", true);
        Chat c2 = Chats.abrirPrivado(carla, dani.getUUID());
        byte[] basura = new byte[3000];
        new java.util.Random(99).nextBytes(basura);
        comprobar(subir(carla, Chats.APP.id(), NotasVoz.TIPO, 53, nota(c2.id, basura)).equals(NotasVoz.NO_VALE), "entra basura como nota de voz");
        h.succeed();
    }

    // ================================================================== arreglos de la revisión: cámaras de vigilancia

    private static java.util.Set<Integer> mirar(ServerPlayer j, int... canales) {
        com.miscelanea.camaras.CamarasServidor.recibir(j, com.miscelanea.camaras.CamarasRed.C_VER, buf(b -> {
            b.writeVarInt(canales.length);
            for (int c : canales) b.writeVarInt(c);
        }));
        return com.miscelanea.camaras.CamarasServidor.mira(j.getUUID());
    }

    /**
     * Las cámaras solo se miran con la app (móvil encima, app activa, sin retener) o con una tele o un monitor cerca, y
     * como mucho las que se pueden ver a la vez.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void camarasSoloConAppOTele(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "cam_ana", true), beto = jugador(h, "cam_beto", false);
        BlockPos sitio = h.absolutePos(new BlockPos(1, 2, 1));
        ana.moveTo(sitio.getX() + 0.5, sitio.getY(), sitio.getZ() + 0.5);
        beto.moveTo(sitio.getX() + 0.5, sitio.getY(), sitio.getZ() + 0.5);
        try {
            comprobar(mirar(ana, 55).equals(java.util.Set.of(55)), "con el móvil y la app no se mira la cámara");
            comprobar(mirar(beto, 55).isEmpty(), "sin móvil ni tele se mira una cámara");
            MovilDePrueba.conOpcion(com.miscelanea.movil.Apps.claveActiva("camaras"), false, () ->
                    comprobar(mirar(ana, 56).isEmpty(), "con la app apagada se mira una cámara"));
            java.util.function.Predicate<ServerPlayer> retenido = MovilRed.retenido;
            MovilRed.retenido = j -> j == ana;
            try {
                comprobar(mirar(ana, 57).isEmpty(), "con el móvil retenido se mira una cámara");
            } finally {
                MovilRed.retenido = retenido;
            }
            // con una tele al lado, sin móvil, sí
            BlockPos tele = h.absolutePos(new BlockPos(3, 2, 3));
            h.getLevel().setBlockAndUpdate(tele, com.miscelanea.camaras.CamarasRegistro.TELE.get().defaultBlockState());
            comprobar(mirar(beto, 58).equals(java.util.Set.of(58)), "con una tele al lado no se mira la cámara");
            // lejos de la tele, no
            beto.moveTo(sitio.getX() + 200.5, sitio.getY(), sitio.getZ());
            comprobar(mirar(beto, 58).isEmpty(), "lejos de la tele se sigue mirando");
            // tope de canales
            int[] muchos = new int[30];
            for (int i = 0; i < muchos.length; i++) muchos[i] = 60 + i;
            comprobar(mirar(ana, muchos).size() <= com.miscelanea.camaras.CamarasConfig.maxPorJugador() + 1, "se miran más canales de los que caben");
        } finally {
            mirar(ana);
            h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(3, 2, 3)), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    // ================================================================== arreglos de la revisión: marcos

    /** Un marco de antes cuya copia no está queda como fallido: ni se vuelve a leer ni se vuelve a apuntar. */
    @GameTest(template = Pruebas.VACIA)
    public static void marcoDeAntesSinCopia(GameTestHelper h) {
        MinecraftServer s = h.getLevel().getServer();
        int n = 800_000 + Math.floorMod(UUID.randomUUID().hashCode(), 90_000);
        BlockPos p = h.absolutePos(new BlockPos(1, 2, 1));
        h.getLevel().setBlock(p, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        MarcoFotoBlockEntity be = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(p);
        CompoundTag t = new CompoundTag();
        t.putInt("foto", n);
        be.load(t);
        capturar(() -> Marcos.traerVieja(be));
        comprobar(DatosMovil.de(s).general("marcos").getCompound("viejos").getString(Integer.toString(n)).equals(Marcos.FALLIDA),
                "la copia que no está no se apunta como fallida");
        int[] lecturas = {0};
        Executor disco = Fotos.disco;
        Fotos.disco = r -> lecturas[0]++;
        try {
            Marcos.traerVieja(be);
        } finally {
            Fotos.disco = disco;
        }
        comprobar(lecturas[0] == 0 && be.id().isEmpty(), "una copia fallida se vuelve a buscar");
        h.succeed();
    }

    /** La foto de un marco que ya no está en la galería no se manda. */
    @GameTest(template = Pruebas.VACIA)
    public static void marcoConFotoBorrada(GameTestHelper h) {
        MinecraftServer s = h.getLevel().getServer();
        ServerPlayer carla = jugador(h, "mb_carla", false);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        h.getLevel().setBlock(pos, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        MarcoFotoBlockEntity be = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(pos);
        be.poner("0123456789abcdef", 0);
        carla.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 0, 0);
        List<Envio> e = capturar(() -> {
            Canal.nuevoSegundo();
            Marcos.CANAL.despachar(carla, "marco", "foto", buf(b -> b.writeBlockPos(pos)));
            Bajadas.vaciar(s);
        });
        comprobar(e.stream().noneMatch(x -> x.es(carla, Fotos.APP.id(), "bajada")), "se manda la foto de un marco que ya no está en la galería");
        h.succeed();
    }

    /** Las fotos traídas de los marcos de antes se borran cuando ya no las enseña ningún marco. */
    @GameTest(template = Pruebas.VACIA)
    public static void marcoDeAntesSeBorraSinMarcos(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        int n = 700_000 + Math.floorMod(UUID.randomUUID().hashCode(), 90_000);
        Path vieja = s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("miscelanea_movil").resolve("adjuntos").resolve(n + ".jpg");
        Files.createDirectories(vieja.getParent());
        Files.write(vieja, fotograma(180, 320, 120));
        BlockPos p1 = h.absolutePos(new BlockPos(1, 2, 1)), p2 = h.absolutePos(new BlockPos(3, 2, 1));
        h.getLevel().setBlock(p1, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        h.getLevel().setBlock(p2, com.miscelanea.registry.ModBlocks.MARCO_FOTO.get().defaultBlockState(), 3);
        MarcoFotoBlockEntity a = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(p1), b = (MarcoFotoBlockEntity) h.getLevel().getBlockEntity(p2);
        CompoundTag t = new CompoundTag();
        t.putInt("foto", n);
        a.load(t);
        b.load(t);
        capturar(() -> {
            Marcos.traerVieja(a);
            Marcos.traerVieja(b);
        });
        String id = a.id();
        comprobar(!id.isEmpty() && Marcos.usos(s, id) == 2, "no se apunta que la enseñan dos marcos: " + Marcos.usos(s, id));
        // uno pasa a una foto de su dueña: la traída sigue (la enseña el otro)
        String otra = capturarFoto(s, UUID.nameUUIDFromBytes("cons_mbs_ana".getBytes()));
        capturar(() -> a.poner(otra, 0));
        comprobar(DatosFotos.de(s).foto(id) != null && Marcos.usos(s, id) == 1, "la foto traída se borra aunque la enseña otro marco");
        // se quita el otro marco: ya no la enseña nadie
        capturar(() -> h.getLevel().setBlock(p2, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3));
        comprobar(DatosFotos.de(s).foto(id) == null, "la foto traída sigue aunque ya no la enseña ningún marco");
        comprobar(Files.isRegularFile(vieja), "se toca el archivo viejo");
        h.succeed();
    }

    private static String capturarFoto(MinecraftServer s, UUID dueno) {
        String[] id = new String[1];
        capturar(() -> {
            try {
                id[0] = Fotos.guardarYa(s, dueno, fotograma(120, 160, 70)).id;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        return id[0];
    }

    // ================================================================== arreglos de la revisión: la galería de antes

    /** Índice viejo de mentira con tres fotos de un dueño nuevo; devuelve {índice, carpeta} y el dueño en {@code dueno}. */
    private static Path[] galeriaVieja(UUID dueno) throws Exception {
        Path dir = Files.createTempDirectory("miscelanea-galeria-vieja");
        Path indice = dir.resolve("miscelanea_movil.dat"), carpeta = dir.resolve("fotos");
        ListTag perfiles = new ListTag();
        perfiles.add(perfil(dueno, new int[]{1, 2, 3}, new int[]{0, 0, 0}));
        CompoundTag datos = new CompoundTag();
        datos.put("perfiles", perfiles);
        CompoundTag raiz = new CompoundTag();
        raiz.put("data", datos);
        NbtIo.writeCompressed(raiz, indice.toFile());
        Files.createDirectories(carpeta.resolve(dueno.toString()));
        for (int i = 1; i <= 3; i++) Files.write(carpeta.resolve(dueno.toString()).resolve(i + ".jpg"), fotograma(180, 320, 40 * i));
        return new Path[]{indice, carpeta};
    }

    /** Lo que no cabía por los topes se apunta aparte y se vuelve a intentar al subirlos (solo entonces). */
    @GameTest(template = Pruebas.VACIA)
    public static void galeriaDeAntesReintentaLoQueNoCabia(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        UUID ana = UUID.nameUUIDFromBytes(("cons_gt_ana_" + System.nanoTime()).getBytes());
        Path[] g = galeriaVieja(ana);
        DatosFotos d = DatosFotos.de(s);
        CompoundTag marca = d.importado() == null ? null : d.importado().copy();
        try {
            d.ponerImportado(null);
            MovilDePrueba.conOpcion(Fotos.POR_JUGADOR, 1, () -> {
                capturar(() -> ImportarGaleria.importar(s, g[0], g[1]));
                comprobar(d.cuantas(ana) == 1, "con tope 1 no se trae solo una: " + d.cuantas(ana));
                CompoundTag m = d.importado();
                comprobar(m.getBoolean("acabada") && m.getList("porTope", net.minecraft.nbt.Tag.TAG_STRING).size() == 2, "lo que no cabe no se apunta aparte: " + m);
                // con los mismos topes no se vuelve a intentar
                capturar(() -> ImportarGaleria.importar(s, g[0], g[1]));
                comprobar(d.cuantas(ana) == 1, "con los mismos topes se vuelve a intentar");
            });
            // con el tope de siempre (200), sí
            capturar(() -> ImportarGaleria.importar(s, g[0], g[1]));
            comprobar(d.cuantas(ana) == 3, "al subir el tope no se trae lo que no cabía: " + d.cuantas(ana));
            CompoundTag m = d.importado();
            comprobar(m.getBoolean("acabada") && !m.contains("porTope") && m.getInt("fotos") == 3, "la marca no queda al día: " + m);
        } finally {
            d.ponerImportado(marca);
        }
        h.succeed();
    }

    /** Si el servidor se para a medias, la siguiente vez sigue donde se quedó (no trae dos veces lo ya traído). */
    @GameTest(template = Pruebas.VACIA)
    public static void galeriaDeAntesSigueTrasUnaParada(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        UUID ana = UUID.nameUUIDFromBytes(("cons_gp_ana_" + System.nanoTime()).getBytes());
        Path[] g = galeriaVieja(ana);
        DatosFotos d = DatosFotos.de(s);
        CompoundTag marca = d.importado() == null ? null : d.importado().copy();
        try {
            // como si se hubiera parado después de traer la primera (ya en la galería nueva)
            capturarFoto(s, ana);
            CompoundTag m = new CompoundTag();
            m.putLong("empezada", 1L);
            ListTag hechas = new ListTag();
            hechas.add(net.minecraft.nbt.StringTag.valueOf(ana + "/1"));
            m.put("hechas", hechas);
            d.ponerImportado(m);
            capturar(() -> ImportarGaleria.importar(s, g[0], g[1]));
            comprobar(d.cuantas(ana) == 3, "no sigue donde se quedó (o trae dos veces la primera): " + d.cuantas(ana));
            comprobar(d.importado().getBoolean("acabada") && d.importado().getInt("fotos") == 3, "no se acaba bien: " + d.importado());
        } finally {
            d.ponerImportado(marca);
        }
        h.succeed();
    }

    // ================================================================== arreglos de la revisión: la pantalla de vídeo

    /** En la pantalla de vídeo solo se pone un vídeo tuyo: uno de otro no. */
    @GameTest(template = Pruebas.VACIA)
    public static void pantallaNoPoneVideoAjeno(GameTestHelper h) throws Exception {
        MinecraftServer s = h.getLevel().getServer();
        ServerPlayer ana = jugador(h, "pv_ana", true), beto = jugador(h, "pv_beto", true);
        DatosFotos.Foto suyo = Videos.guardarYa(s, ana.getUUID(), video(null));
        BlockPos pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlockAndUpdate(pos, com.miscelanea.rave.RaveRegistro.PANTALLA.get().defaultBlockState());
        ana.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 3.5);
        beto.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 3.5);
        comprobar(h.getLevel().getBlockEntity(pos) instanceof com.miscelanea.rave.PantallaVideoBlockEntity, "no está la pantalla");
        var be = (com.miscelanea.rave.PantallaVideoBlockEntity) h.getLevel().getBlockEntity(pos);
        comprobar(!com.miscelanea.rave.RaveRed.ponerVideo(beto, pos, suyo.id) && be.video().isEmpty(), "Beto pone en la pantalla el vídeo de Ana");
        comprobar(!com.miscelanea.rave.RaveRed.ponerVideo(beto, pos, "0123456789abcdef") && be.video().isEmpty(), "se pone un vídeo que no existe");
        comprobar(com.miscelanea.rave.RaveRed.ponerVideo(ana, pos, suyo.id) && be.video().equals(suyo.id), "Ana no puede poner su vídeo");
        h.succeed();
    }
}
