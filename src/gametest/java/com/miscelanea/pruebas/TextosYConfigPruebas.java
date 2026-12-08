package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.base.Base;
import com.miscelanea.base.Textos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/** Los textos que llegan de un cliente y las claves sueltas de la configuración. */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class TextosYConfigPruebas {

    @GameTest(template = Pruebas.VACIA)
    public static void textosBuenos(GameTestHelper h) {
        comprobar("Hola".equals(Textos.limpiar("  Hola  ", 10, false)), "no quita los espacios de alrededor");
        comprobar("Año ñandú".equals(Textos.limpiar("Año ñandú", 20, false)), "no deja letras con tilde");
        comprobar("".equals(Textos.limpiar("   ", 10, true)), "vacío cuando puede estarlo no da \"\"");
        comprobar("".equals(Textos.limpiar("ㅤ", 10, true)), "solo relleno cuando puede estar vacío no da \"\"");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void textosMalos(GameTestHelper h) {
        comprobar(Textos.limpiar(null, 10, true) == null, "null vale");
        comprobar(Textos.limpiar("   ", 10, false) == null, "vacío vale cuando no puede estarlo");
        comprobar(Textos.limpiar("demasiado largo", 5, false) == null, "más largo que el máximo vale");
        comprobar(Textos.limpiar("dos\nlíneas", 20, false) == null, "un salto de línea vale");
        comprobar(Textos.limpiar("§cRojo", 20, false) == null, "un código de color vale");
        comprobar(Textos.limpiar("No​va", 20, false) == null, "un carácter de ancho cero vale");
        comprobar(Textos.limpiar("⠀ㅤ", 20, false) == null, "solo rellenos invisibles vale");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void exigir(GameTestHelper h) {
        Textos.exigir(true, "no tiene que fallar");
        boolean fallo = false;
        try {
            Textos.exigir(false, "a propósito");
        } catch (IllegalArgumentException e) {
            fallo = true;
        }
        comprobar(fallo, "exigir(false) no falla");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void clavesDeLaBase(GameTestHelper h) {
        List<String> claves = ConfigServidor.claves();
        comprobar(claves.contains(Base.ACCIONES_POR_SEGUNDO) && claves.contains(Base.SEGUNDOS_ENTRE_ESCRITURAS), "faltan claves de la base: " + claves);
        comprobar(ConfigServidor.entero(Base.ACCIONES_POR_SEGUNDO) == 40, "acciones por segundo no vale 40 sino " + ConfigServidor.entero(Base.ACCIONES_POR_SEGUNDO));
        comprobar(ConfigServidor.entero(Base.SEGUNDOS_ENTRE_ESCRITURAS) == 5, "segundos entre escrituras no vale 5");
        // en el archivo, como secciones: [base.red] acciones_por_segundo = 40
        comprobar(ConfigServidor.SPEC.getValues().get(List.of("base", "red", "acciones_por_segundo")) instanceof ForgeConfigSpec.IntValue,
                "la clave no está en el archivo como base.red.acciones_por_segundo");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void claveQueNoExiste(GameTestHelper h) {
        comprobar(!ConfigServidor.bool("no.existe") && ConfigServidor.entero("no.existe") == 0 && ConfigServidor.texto("no.existe").isEmpty(),
                "una clave que no existe no da false / 0 / \"\"");
        // con el tipo equivocado tampoco
        comprobar(!ConfigServidor.bool(Base.ACCIONES_POR_SEGUNDO) && ConfigServidor.texto(Base.ACCIONES_POR_SEGUNDO).isEmpty(),
                "un número leído como interruptor o texto no da false / \"\"");
        boolean fallo = false;
        try {
            ConfigServidor.definirEntero(new ForgeConfigSpec.Builder(), Base.ACCIONES_POR_SEGUNDO, 1, 0, 2, "repetida");
        } catch (IllegalStateException e) {
            fallo = true;
        }
        comprobar(fallo, "se ha podido definir dos veces la misma clave");
        h.succeed();
    }
}
