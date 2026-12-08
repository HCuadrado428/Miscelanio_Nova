package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Pociones;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Niebla viviente (Silent Hill) en el cliente, la de Miscelánea: una niebla espesa gris ceniza que te sigue (empieza a 2
 * bloques y lo tapa todo a 6), ceniza cayendo, una sirena lejana en bucle y grano en la imagen. A los demás jugadores, a
 * menos de {@link #CONTAGIO} bloques de alguien con niebla, la niebla también se les cierra (sin sirena), más cuanto más
 * cerca. Quién contagia lo dice el servidor con la marca del estado (solo un jugador, con PvP y sin vanish); aquí,
 * además, nunca quien está en vanish para este cliente. Que no veas a los mobs es cosa de la niebla; que ellos no te
 * vean de lejos, del servidor.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class NieblaCliente {

    private NieblaCliente() {}

    private static final ResourceLocation GRANO = new ResourceLocation(Miscelanea.MOD_ID, "textures/pociones/grano.png");
    public static final float CERCA = 2.0F, LEJOS = 6.0F, CONTAGIO = 12.0F;
    /** 0..1: cuánto se cierra la niebla (1 = la llevas tú); se suaviza entre tics. */
    private static float k, kAntes;
    private static Sirena sirena;

    private static final class Sirena extends AbstractTickableSoundInstance {
        Sirena() {
            super(Pociones.SIRENA.get(), SoundSource.AMBIENT, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.55F;
        }

        @Override
        public void tick() {
            if (!propia()) stop();
        }
    }

    /** Si la lleva uno mismo. */
    public static boolean propia() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.hasEffect(Pociones.NIEBLA_VIVIENTE.efecto());
    }

    /** Lo que se cierra la niebla por los de alrededor (0 nada, 1 pegado a uno). */
    public static float contagio(LocalPlayer p, ClientLevel l) {
        float c = 0.0F;
        for (Player o : l.players()) {
            if (o == p || !EstadoPociones.tiene(o, Pociones.NIEBLA_VIVIENTE) || VistaPociones.ocultaPorVanish.test(o)) continue;
            float d = o.distanceTo(p);
            if (d < CONTAGIO) c = Math.max(c, 1.0F - d / CONTAGIO);
        }
        return c;
    }

    /** Cuánto se cierra ahora (para la prueba en el juego). */
    public static float fuerzaAhora() {
        return k;
    }

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel l = mc.level;
        kAntes = k;
        if (p == null || l == null) {
            k = 0.0F;
            return;
        }
        boolean propia = propia();
        float objetivo = propia ? 1.0F : p.isSpectator() ? 0.0F : contagio(p, l);
        if (mc.isPaused()) objetivo = k;
        k += (objetivo - k) * 0.08F;
        if (k < 0.002F) k = 0.0F;
        if (propia && (sirena == null || !mc.getSoundManager().isActive(sirena))) {
            sirena = new Sirena();
            mc.getSoundManager().play(sirena);
        }
        // ceniza cayendo alrededor (más cuanto más cerrada)
        if (k > 0.05F && !mc.isPaused()) {
            RandomSource r = l.getRandom();
            int n = Math.round(k * 6.0F);
            for (int i = 0; i < n; i++) {
                double x = p.getX() + r.nextGaussian() * 5.0D, y = p.getEyeY() + 1.0D + r.nextDouble() * 4.0D, z = p.getZ() + r.nextGaussian() * 5.0D;
                l.addParticle(r.nextInt(4) == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH, x, y, z, 0.0D, -0.02D, 0.0D);
            }
        }
    }

    @SubscribeEvent
    public static void salir(ClientPlayerNetworkEvent.LoggingOut e) {
        k = kAntes = 0.0F;
        sirena = null;
    }

    static float fuerza(float pt) {
        return Mth.lerp(pt, kAntes, k);
    }

    @SubscribeEvent
    public static void niebla(ViewportEvent.RenderFog e) {
        float f = fuerza((float) e.getPartialTick());
        if (f < 0.004F || e.getType() != FogType.NONE) return;
        float lejos = e.getFarPlaneDistance(), cerca = e.getNearPlaneDistance();
        boolean cielo = e.getMode() == FogRenderer.FogMode.FOG_SKY;
        // de la distancia normal a 6 bloques (2,4 para el cielo), con curva: la mitad del camino ya tapa casi todo
        float ff = f * f * (3.0F - 2.0F * f);
        float nl = Mth.lerp(ff, lejos, cielo ? LEJOS * 0.4F : LEJOS);
        float nc = Mth.lerp(ff, Math.min(cerca, nl), cielo ? 0.0F : CERCA);
        e.setFarPlaneDistance(Math.min(lejos, nl));
        e.setNearPlaneDistance(Math.min(nc, nl * 0.9F));
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void colorNiebla(ViewportEvent.ComputeFogColor e) {
        float f = fuerza((float) e.getPartialTick());
        if (f < 0.004F || e.getCamera().getFluidInCamera() != FogType.NONE) return;
        // gris ceniza, un pelo cálido
        float kc = f * 0.9F;
        e.setRed(Mth.lerp(kc, e.getRed(), 0.62F));
        e.setGreen(Mth.lerp(kc, e.getGreen(), 0.6F));
        e.setBlue(Mth.lerp(kc, e.getBlue(), 0.57F));
    }

    /** El grano de la imagen y una viñeta gris: los bordes se pierden en la niebla. */
    public static void hud(ForgeGui gui, GuiGraphics g, float pt, int w, int h) {
        float f = fuerza(pt);
        if (f < 0.01F) return;
        Minecraft mc = Minecraft.getInstance();
        RandomSource r = RandomSource.create(mc.level == null ? 0L : mc.level.getGameTime() * 7919L + (long) (pt * 1000.0F));
        int t = 128;
        int ox = r.nextInt(t), oy = r.nextInt(t);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.22F * f);
        for (int y = -t; y < h + t; y += t)
            for (int x = -t; x < w + t; x += t)
                g.blit(GRANO, x + ox - t, y + oy - t, 0, 0, t, t, t, t);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        Vineta.dibujar(g, w, h, 0x4A4846, 0.5F * f, 1.05F);
    }
}
