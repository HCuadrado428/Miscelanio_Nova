package com.miscelanea.pruebas;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Lo que comparten las GameTests de Miscelánea. Cada clase de pruebas lleva {@code @GameTestHolder(Miscelanea.MOD_ID)}
 * y {@code @PrefixGameTestTemplate(false)}, y sus métodos son {@code public static} con
 * {@code @GameTest(template = Pruebas.VACIA)}: Forge las encuentra solas (no hay que apuntarlas en ningún sitio).
 * Se pasan con {@code ./gradlew runGameTestServer}.
 */
public final class Pruebas {

    private Pruebas() {}

    /** La plantilla vacía de 8×8×8 ({@code data/miscelanea/structures/vacia.nbt}, solo en las pruebas). */
    public static final String VACIA = "vacia";

    /** Si no se cumple, la prueba falla con ese mensaje. */
    public static void comprobar(boolean condicion, String mensaje) {
        if (!condicion) throw new GameTestAssertException(mensaje);
    }

    /** Un jugador de mentira propio de esa prueba (cada nombre, uno distinto y siempre el mismo). */
    public static FakePlayer jugador(GameTestHelper h, String nombre) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(nombre.getBytes(StandardCharsets.UTF_8)), nombre));
    }
}
