package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.ArchivoSeguro;
import com.miscelanea.base.DatosGuardados;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/** La base de los datos guardados: {@link ArchivoSeguro} y {@link DatosGuardados} (versión, lo desconocido, por tandas). */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class DatosPruebas {

    /** Una carpeta nueva y vacía para una prueba. */
    private static Path carpeta() {
        try {
            return Files.createTempDirectory("miscelanea-pruebas");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void escribir(Path p, CompoundTag tag) {
        try {
            NbtIo.writeCompressed(tag, p.toFile());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CompoundTag leer(Path p) {
        try {
            return NbtIo.readCompressed(p.toFile());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Path> hermanos(Path p, String empieza) {
        try (Stream<Path> s = Files.list(p.getParent())) {
            return s.filter(x -> x.getFileName().toString().startsWith(empieza)).toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ ArchivoSeguro

    @GameTest(template = Pruebas.VACIA)
    public static void archivoQueNoExiste(GameTestHelper h) {
        Path p = carpeta().resolve("nada.dat");
        comprobar(ArchivoSeguro.comprobar(p) == ArchivoSeguro.Estado.NO_HAY, "un archivo que no existe no es NO_HAY");
        comprobar(!Files.exists(p.resolveSibling("nada.dat.bien")), "sin archivo no tiene que haber copia buena");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void archivoSanoDejaCopiaBuena(GameTestHelper h) {
        Path p = carpeta().resolve("sano.dat");
        CompoundTag t = new CompoundTag();
        t.putInt("x", 7);
        escribir(p, t);
        comprobar(ArchivoSeguro.comprobar(p) == ArchivoSeguro.Estado.BIEN, "un archivo sano no es BIEN");
        Path bien = p.resolveSibling("sano.dat.bien");
        comprobar(Files.exists(bien) && leer(bien).getInt("x") == 7, "no queda la copia .bien con lo mismo");
        comprobar(hermanos(p, "sano.dat.roto").isEmpty(), "un archivo sano no deja copia de roto");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void archivoRotoSeCopiaYNoSeToca(GameTestHelper h) throws IOException {
        Path p = carpeta().resolve("roto.dat");
        Files.writeString(p, "esto no es NBT", StandardCharsets.UTF_8);
        Path bienAntes = p.resolveSibling("roto.dat.bien");
        Files.writeString(bienAntes, "la buena de antes", StandardCharsets.UTF_8);
        comprobar(ArchivoSeguro.comprobar(p) == ArchivoSeguro.Estado.ROTO, "un archivo roto no es ROTO");
        List<Path> copias = hermanos(p, "roto.dat.roto-");
        comprobar(copias.size() == 1, "hay " + copias.size() + " copias de roto, no 1");
        comprobar(Files.readString(copias.get(0), StandardCharsets.UTF_8).equals("esto no es NBT"), "la copia de roto no es igual");
        comprobar(Files.readString(p, StandardCharsets.UTF_8).equals("esto no es NBT"), "el archivo roto se ha tocado");
        comprobar(Files.readString(bienAntes, StandardCharsets.UTF_8).equals("la buena de antes"), "la copia .bien se ha pisado con uno roto");
        h.succeed();
    }

    // ------------------------------------------------------------------ DatosGuardados en memoria

    /** Lo que se guarda vuelve igual al leerlo. */
    @GameTest(template = Pruebas.VACIA)
    public static void idaYVuelta(GameTestHelper h) {
        DatosDePrueba d = DatosDePrueba.desde(new CompoundTag());
        d.contador = 12;
        d.nombre = "Elena";
        CompoundTag t = d.save(new CompoundTag());
        comprobar(t.getInt("version") == 2, "la versión guardada es " + t.getInt("version"));
        DatosDePrueba otra = DatosDePrueba.desde(t);
        comprobar(otra.contador == 12 && otra.nombre.equals("Elena"), "al volver: " + otra.contador + " " + otra.nombre);
        h.succeed();
    }

    /** Lo que no se entiende (de otra versión, de otro sistema) vuelve al archivo tal cual. */
    @GameTest(template = Pruebas.VACIA)
    public static void conservaLoDesconocido(GameTestHelper h) {
        CompoundTag t = new CompoundTag();
        t.putInt("version", 2);
        t.putInt("contador", 3);
        t.putString("raro", "de una versión futura");
        CompoundTag dentro = new CompoundTag();
        dentro.putLong("n", 99L);
        t.put("otra_cosa", dentro);
        DatosDePrueba d = DatosDePrueba.desde(t);
        d.contador = 4;
        CompoundTag g = d.save(new CompoundTag());
        comprobar(g.getInt("contador") == 4, "no se ha guardado el cambio");
        comprobar(g.getString("raro").equals("de una versión futura"), "se ha perdido lo que no se entiende");
        comprobar(g.getCompound("otra_cosa").getLong("n") == 99L, "se ha perdido un trozo que no se entiende");
        h.succeed();
    }

    /** Un archivo de una versión más nueva sigue diciendo que es de esa versión al volver a guardarlo. */
    @GameTest(template = Pruebas.VACIA)
    public static void versionMasNuevaSeQueda(GameTestHelper h) {
        CompoundTag t = new CompoundTag();
        t.putInt("version", 7);
        t.putInt("contador", 1);
        CompoundTag g = DatosDePrueba.desde(t).save(new CompoundTag());
        comprobar(g.getInt("version") == 7, "la versión ha bajado a " + g.getInt("version"));
        h.succeed();
    }

    /** Lo que el sistema quita (aquí, un nombre vacío) se quita de verdad, aunque viniera en el archivo. */
    @GameTest(template = Pruebas.VACIA)
    public static void loQueSeQuitaNoVuelve(GameTestHelper h) {
        CompoundTag t = new CompoundTag();
        t.putString("nombre", "Dtuoncat");
        DatosDePrueba d = DatosDePrueba.desde(t);
        d.nombre = "";
        comprobar(!d.save(new CompoundTag()).contains("nombre"), "el nombre quitado ha vuelto");
        h.succeed();
    }

    // ------------------------------------------------------------------ DatosGuardados en el mundo

    /** Un nombre de archivo propio de esta prueba, sin restos de otra vez. */
    private static String nombre(MinecraftServer s, String que) throws IOException {
        String n = "prueba_datos_" + que;
        Path p = DatosGuardados.archivo(s, n);
        Files.deleteIfExists(p);
        return n;
    }

    @GameTest(template = Pruebas.VACIA)
    public static void abrirEscribirYLeer(GameTestHelper h) throws IOException {
        MinecraftServer s = h.getLevel().getServer();
        String n = nombre(s, "abrir");
        DatosDePrueba d = DatosGuardados.abrir(s, n, DatosDePrueba::new);
        comprobar(DatosGuardados.abrir(s, n, DatosDePrueba::new) == d, "abrir dos veces da dos datos distintos");
        comprobar(!d.roto(), "unos datos nuevos salen rotos");
        d.contador = 5;
        d.cambiado();
        comprobar(d.volcarYa(), "volcarYa dice que no ha podido");
        CompoundTag enDisco = leer(DatosGuardados.archivo(s, n));
        comprobar(enDisco.getCompound("data").getInt("contador") == 5, "en el disco: " + enDisco);
        comprobar(enDisco.getCompound("data").getInt("version") == 2, "en el disco no está la versión");
        comprobar(enDisco.contains("DataVersion"), "en el disco falta DataVersion (como lo deja el juego)");
        h.succeed();
    }

    /** Mientras cambia, se escribe como mucho cada cadaMs; volcarYa escribe lo que quede. */
    @GameTest(template = Pruebas.VACIA)
    public static void porTandas(GameTestHelper h) throws IOException {
        MinecraftServer s = h.getLevel().getServer();
        String n = nombre(s, "tandas");
        DatosDePrueba d = DatosGuardados.abrir(s, n, DatosDePrueba::new);
        d.cadaMs = 3_600_000L;
        d.contador = 1;
        d.cambiado();
        d.volcarSiToca(Runnable::run);
        comprobar(leer(DatosGuardados.archivo(s, n)).getCompound("data").getInt("contador") == 1, "la primera vez no se ha escrito");
        d.contador = 2;
        d.cambiado();
        d.volcarSiToca(Runnable::run);
        comprobar(leer(DatosGuardados.archivo(s, n)).getCompound("data").getInt("contador") == 1, "se ha escrito antes de tiempo");
        comprobar(d.isDirty(), "lo que falta por escribir ya no consta como cambiado");
        d.volcarYa();
        comprobar(leer(DatosGuardados.archivo(s, n)).getCompound("data").getInt("contador") == 2, "volcarYa no lo ha escrito");
        h.succeed();
    }

    /** Una copia vieja que se escribe tarde (el hilo de disco va lento) no pisa una más nueva. */
    @GameTest(template = Pruebas.VACIA)
    public static void unaViejaNoPisaUnaNueva(GameTestHelper h) throws IOException {
        MinecraftServer s = h.getLevel().getServer();
        String n = nombre(s, "orden");
        DatosDePrueba d = DatosGuardados.abrir(s, n, DatosDePrueba::new);
        List<Runnable> pendientes = new ArrayList<>();
        d.contador = 1;
        d.cambiado();
        d.volcarSiToca(pendientes::add);
        d.contador = 2;
        d.cambiado();
        d.volcarYa();
        pendientes.forEach(Runnable::run);
        int enDisco = leer(DatosGuardados.archivo(s, n)).getCompound("data").getInt("contador");
        comprobar(enDisco == 2, "una copia vieja ha pisado a la nueva: en el disco hay " + enDisco);
        h.succeed();
    }

    /** Si el archivo estaba roto al abrirlo, queda copia, los datos dicen que están rotos y no se escribe encima. */
    @GameTest(template = Pruebas.VACIA)
    public static void rotoNoSePisa(GameTestHelper h) throws IOException {
        MinecraftServer s = h.getLevel().getServer();
        String n = nombre(s, "roto");
        Path p = DatosGuardados.archivo(s, n);
        Files.createDirectories(p.getParent());
        Files.writeString(p, "basura", StandardCharsets.UTF_8);
        DatosDePrueba d = DatosGuardados.abrir(s, n, DatosDePrueba::new);
        comprobar(d.roto(), "unos datos con el archivo roto no dicen que están rotos");
        comprobar(!hermanos(p, n + ".dat.roto-").isEmpty(), "no ha quedado copia del roto");
        d.contador = 9;
        d.cambiado();
        d.volcarYa();
        comprobar(Files.readString(p, StandardCharsets.UTF_8).equals("basura"), "se ha escrito encima de un archivo roto");
        h.succeed();
    }
}
