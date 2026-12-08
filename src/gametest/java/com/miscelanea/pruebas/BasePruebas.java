package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/** Lo mínimo: que el mod carga en un servidor de verdad y que las GameTests funcionan. */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class BasePruebas {

    @GameTest(template = Pruebas.VACIA)
    public static void modCargado(GameTestHelper h) {
        comprobar(ModList.get().isLoaded(Miscelanea.MOD_ID), "miscelanea no está cargado");
        h.succeed();
    }
}
