package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Tamanos;
import com.miscelanea.pociones.TicPociones;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * Lo que comparten las pruebas de las pociones que vienen de Nova 3. Los jugadores de mentira no hacen tic: el tic de
 * las pociones se llama a mano ({@link TicPociones#tic}).
 */
final class PocionesComun {

    private PocionesComun() {}

    static boolean casi(double a, double b) {
        return Math.abs(a - b) < 0.02D;
    }

    static GameProfile perfil(String nombre) {
        return new GameProfile(UUID.nameUUIDFromBytes(("pociones_" + nombre).getBytes(StandardCharsets.UTF_8)), nombre);
    }

    /** Un jugador de mentira distinto para cada prueba, en ese sitio (relativo a la prueba). */
    static ServerPlayer jugador(GameTestHelper h, String nombre, double x, double y, double z) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), perfil(nombre));
        colocar(h, j, x, y, z);
        return j;
    }

    static void colocar(GameTestHelper h, ServerPlayer j, double x, double y, double z) {
        j.removeAllEffects();
        TicPociones.tic(j);
        j.getInventory().clearContent();
        j.setShiftKeyDown(false);
        Vec3 c = h.absoluteVec(new Vec3(x, y, z));
        j.setPos(c.x, c.y, c.z);
        j.setDeltaMovement(Vec3.ZERO);
    }

    /** Un jugador de mentira que sí recibe daño. */
    static final class Vulnerable extends FakePlayer {
        Vulnerable(ServerLevel mundo, GameProfile perfil) {
            super(mundo, perfil);
        }

        @Override
        public boolean isInvulnerableTo(DamageSource fuente) {
            return false;
        }

        /** El jugador de mentira de Forge no deja que otro jugador le haga daño: este, como uno de verdad (según el PvP). */
        @Override
        public boolean canHarmPlayer(net.minecraft.world.entity.player.Player otro) {
            return getServer() != null && getServer().isPvpAllowed();
        }
    }

    /**
     * Un jugador que se muere de verdad (el de mentira de Forge no: su {@code die} no hace nada). No es de mentira: una
     * conexión que no manda nada y sin estadísticas.
     */
    static final class Mortal extends ServerPlayer {
        Mortal(ServerLevel mundo, GameProfile perfil) {
            super(mundo.getServer(), mundo, perfil);
            this.connection = new SinRed(mundo.getServer(), this);
        }

        @Override
        public void displayClientMessage(net.minecraft.network.chat.Component texto, boolean barra) {
        }

        @Override
        public void awardStat(net.minecraft.stats.Stat<?> estadistica, int cuanto) {
        }

        @Override
        public void resetStat(net.minecraft.stats.Stat<?> estadistica) {
        }

        @Override
        public boolean canHarmPlayer(net.minecraft.world.entity.player.Player otro) {
            return getServer() != null && getServer().isPvpAllowed();
        }
    }

    /** Una conexión que no manda nada. */
    static final class SinRed extends net.minecraft.server.network.ServerGamePacketListenerImpl {
        SinRed(MinecraftServer servidor, ServerPlayer jugador) {
            super(servidor, new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND), jugador);
        }

        @Override
        public void send(net.minecraft.network.protocol.Packet<?> paquete) {
        }

        @Override
        public void send(net.minecraft.network.protocol.Packet<?> paquete, @javax.annotation.Nullable net.minecraft.network.PacketSendListener oyente) {
        }
    }

    static Mortal mortal(GameTestHelper h, String nombre, double x, double y, double z) {
        Mortal j = new Mortal(h.getLevel(), perfil("m_" + nombre));
        preparar(h, j, x, y, z);
        return j;
    }

    static ServerPlayer vulnerable(GameTestHelper h, String nombre, double x, double y, double z) {
        ServerPlayer j = new Vulnerable(h.getLevel(), perfil("v_" + nombre));
        preparar(h, j, x, y, z);
        return j;
    }

    static void preparar(GameTestHelper h, ServerPlayer j, double x, double y, double z) {
        colocar(h, j, x, y, z);
        try {
            java.lang.reflect.Field f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(j, 0);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se puede preparar a un jugador que reciba daño: " + e);
        }
        j.setHealth(20.0F);
        j.invulnerableTime = 0;
    }

    static Pig cerdo(GameTestHelper h, double x, double y, double z) {
        Pig p = h.spawn(EntityType.PIG, new Vec3(x, y, z));
        p.setDeltaMovement(Vec3.ZERO);
        return p;
    }

    static void dar(LivingEntity e, Pocion p, int nivel) {
        comprobar(e.addEffect(new MobEffectInstance(p.efecto(), 2000, nivel)), "no se le puede poner " + p + " a " + e);
    }

    /** Hace la prueba buscando alrededor solo entre esas criaturas, y lo deja todo como estaba. */
    static void entre(List<? extends LivingEntity> todos, Runnable que) {
        List<ServerPlayer> js = new ArrayList<>();
        for (LivingEntity e : todos) if (e instanceof ServerPlayer j) js.add(j);
        entre(js, todos, que);
    }

    /** Igual, con esos jugadores alrededor (para el imán y la palmada) y esas criaturas. */
    static void entre(List<ServerPlayer> jugadores, List<? extends LivingEntity> todos, Runnable que) {
        TicPociones.Cercanos.Buscar antes = TicPociones.Cercanos.buscar;
        Function<LivingEntity, List<ServerPlayer>> antesJ = TicPociones.Cercanos.jugadores;
        List<LivingEntity> l = new ArrayList<>(todos);
        TicPociones.Cercanos.buscar = (e, r) -> l.stream().filter(o -> o.distanceTo(e) <= r + 2.0D).toList();
        TicPociones.Cercanos.jugadores = e -> jugadores;
        try {
            que.run();
        } finally {
            TicPociones.Cercanos.buscar = antes;
            TicPociones.Cercanos.jugadores = antesJ;
        }
    }

    /** Con el PvP del servidor así mientras dura, y como estaba al acabar. */
    static void conPvp(GameTestHelper h, boolean pvp, Runnable que) {
        MinecraftServer s = h.getLevel().getServer();
        boolean antes = s.isPvpAllowed();
        try {
            s.setPvpAllowed(pvp);
            que.run();
        } finally {
            s.setPvpAllowed(antes);
        }
    }

    /**
     * Con una clave de la configuración cambiada mientras dura (en memoria, con {@link ConfigServidor#fijar}); al acabar
     * vuelve a mandar el archivo. {@code normal} se queda por compatibilidad con las llamadas: ya no hace falta.
     */
    static void conClave(String clave, Object valor, Object normal, Runnable que) {
        if (!ConfigServidor.fijar(clave, valor)) throw new IllegalArgumentException("no se puede fijar " + clave + " = " + valor);
        try {
            que.run();
        } finally {
            ConfigServidor.fijar(clave, null);
        }
    }

    /**
     * Con ese modo del tamaño (los mixins propios o Pehkui) mientras dura. Si se pide Pehkui y no está, no se hace nada
     * (la prueba de la elección ya mira que esté cuando tiene que estar).
     */
    static void conModo(Tamanos.Modo modo, Runnable que) {
        if (modo == Tamanos.Modo.PEHKUI && !Tamanos.hayPehkui()) return;
        Tamanos.forzar(modo);
        try {
            que.run();
        } finally {
            Tamanos.forzar(null);
        }
    }

    static ItemStack botella(Item tipo, Potion p) {
        return PotionUtils.setPotion(new ItemStack(tipo), p);
    }

    /** Lo que sale del soporte de pociones con esa botella y ese ingrediente (sin cambiar el tipo de botella). */
    static Potion destilar(Potion de, Item ingrediente, Item tipo) {
        ItemStack r = BrewingRecipeRegistry.getOutput(botella(tipo, de), new ItemStack(ingrediente));
        comprobar(r.is(tipo), "al destilar " + de + " con " + ingrediente + " sale " + r);
        return PotionUtils.getPotion(r);
    }
}
