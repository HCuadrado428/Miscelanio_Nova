package com.miscelanea.pociones;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

/**
 * Una poción de las de Nova 3: su efecto, sus botellas (normal, larga y, si tiene sentido, fuerte) y lo que hace falta
 * para fabricarla. Se describe con los métodos encadenados y se apunta con {@link Pociones#registrar}, que es quien la
 * mete en los registros del juego, le pone su interruptor ({@code pociones.<id>.activa}) y, si la ven los demás, su
 * marca en el estado que se reparte a los clientes ({@link EstadoPociones}). Las arrojadizas, persistentes y flechas
 * las saca el juego solo de cada botella.
 *
 * <p>Los ids de las botellas que ya tenía Miscelánea se conservan ({@link #ids}): así las botellas guardadas en cofres
 * siguen valiendo. Las nuevas usan {@code <id>}, {@code <id>_largo} y {@code <id>_fuerte}.
 */
public final class Pocion {

    public final String id;
    final MobEffectCategory categoria;
    final int color;
    /** Cuánto duran (tics) la normal, la larga y la fuerte (0: no hay). */
    int corta = 3600, larga = 9600, fuerte;
    boolean soloAdmin, seVe;
    /** Con qué se fabrica en el soporte de pociones (null: no se fabrica así). */
    Supplier<Potion> base;
    Supplier<Item> ingrediente;
    /** Su marca en el estado que ven los clientes (-1: los demás no necesitan saberlo). */
    int bit = -1;
    /** Los ids de sus botellas: normal, larga y fuerte. */
    String idNormal, idLarga, idFuerte;
    /** Ya registrados. */
    RegistryObject<MobEffect> efecto;
    RegistryObject<Potion> normal, pocionLarga, pocionFuerte;

    public Pocion(String id, MobEffectCategory categoria, int color) {
        this.id = id;
        this.categoria = categoria;
        this.color = color;
        this.idNormal = id;
        this.idLarga = id + "_largo";
        this.idFuerte = id + "_fuerte";
    }

    /** Lo que duran la normal y la larga, en tics. */
    public Pocion dura(int corta, int larga) {
        this.corta = corta;
        this.larga = larga;
        return this;
    }

    /** Tiene versión fuerte (nivel II) que dura eso. */
    public Pocion fuerte(int tics) {
        this.fuerte = tics;
        return this;
    }

    /** Los demás jugadores tienen que saber que la lleva (para dibujarla): va en el estado que se les reparte. */
    public Pocion seVe() {
        this.seVe = true;
        return this;
    }

    /** Solo para admins: sin receta y fuera del creativo limitado de los rangos. */
    public Pocion soloAdmin() {
        this.soloAdmin = true;
        return this;
    }

    /** Se fabrica con esa poción y ese ingrediente en el soporte de pociones. */
    public Pocion receta(Supplier<Potion> base, Supplier<Item> ingrediente) {
        this.base = base;
        this.ingrediente = ingrediente;
        return this;
    }

    /** Los ids que ya tenían sus botellas en Miscelánea (para no romper las guardadas). */
    public Pocion ids(String larga, String fuerte) {
        this.idLarga = larga;
        if (fuerte != null) this.idFuerte = fuerte;
        return this;
    }

    /** El efecto (ya registrado). */
    public MobEffect efecto() {
        return efecto.get();
    }

    /**
     * El efecto que da, con sus burbujitas: el color de la botella sale solo de los efectos que las llevan (sin ellas,
     * la botella sale negra).
     */
    public MobEffectInstance instancia(int tics, int nivel) {
        return new MobEffectInstance(efecto(), tics, nivel);
    }

    public boolean esSoloAdmin() {
        return soloAdmin;
    }

    public Potion normal() {
        return normal.get();
    }

    public Potion larga() {
        return pocionLarga.get();
    }

    /** La fuerte, o null si no tiene. */
    public Potion fuerte() {
        return pocionFuerte == null ? null : pocionFuerte.get();
    }

    /** Lo que dura la normal (tics). */
    public int corta() {
        return corta;
    }

    /** Su marca en el estado que se reparte (-1 si los demás no la ven). */
    public int marca() {
        return bit;
    }

    /** La clave de su interruptor en la configuración. */
    public String clave() {
        return "pociones." + id + ".activa";
    }

    /** Si su interruptor está encendido. */
    public boolean activa() {
        return ConfigServidor.bool(clave());
    }

    @Override
    public String toString() {
        return Miscelanea.MOD_ID + ":" + id;
    }
}
