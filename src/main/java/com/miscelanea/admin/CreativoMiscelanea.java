package com.miscelanea.admin;

import com.miscelanea.Miscelanea;
import com.miscelanea.armas.BallestaItem;
import com.miscelanea.armas.Ballesta;
import com.miscelanea.armas.BfgItem;
import com.miscelanea.armas.EscopetaItem;
import com.miscelanea.armas.LanzacohetesItem;
import com.miscelanea.armas.MazoItem;
import com.miscelanea.armasfuego.comun.ArmaFuegoItem;
import com.miscelanea.armasfuego.comun.Cobre;
import com.miscelanea.armasfuego.comun.EquilibrioArmas;
import com.miscelanea.armasfuego.escopeta.EscopetaPresionItem;
import com.miscelanea.armasfuego.escopeta.Presion;
import com.miscelanea.armasfuego.escopeta.TipoCartucho;
import com.miscelanea.armasfuego.gatling.GatlingItem;
import com.miscelanea.armasfuego.oeste.CanonManoItem;
import com.miscelanea.armasfuego.oeste.EstucheViolinItem;
import com.miscelanea.armasfuego.oeste.MosqueteItem;
import com.miscelanea.armasfuego.oeste.ThompsonItem;
import com.miscelanea.armasfuego.oeste.WinchesterItem;
import com.miscelanea.armasfuego.pistola.Carga;
import com.miscelanea.armasfuego.pistola.Revolver;
import com.miscelanea.armasfuego.pistola.RevolverItem;
import com.miscelanea.armasfuego.pistola.Tambor;
import com.miscelanea.armasfuego.rifle.Pintura;
import com.miscelanea.armasfuego.rifle.Rifle;
import com.miscelanea.armasfuego.rifle.RifleItem;
import com.miscelanea.aspira.AspirafantasmasItem;
import com.miscelanea.aspira.Calor;
import com.miscelanea.aspira.MochilaItem;
import com.miscelanea.aspira.Modo;
import com.miscelanea.cocina.PaellaItem;
import com.miscelanea.feria.ChapaItem;
import com.miscelanea.gravedad.GravedadItem;
import com.miscelanea.hacha.HachaItem;
import com.miscelanea.laboratorio.LabRegistro;
import com.miscelanea.laboratorio.Sueros;
import com.miscelanea.laser.Laser;
import com.miscelanea.laser.PunteroLaserItem;
import com.miscelanea.llave.LlaveEspadaItem;
import com.miscelanea.medigun.Medigun;
import com.miscelanea.medigun.MedigunItem;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.porra.BateriaItem;
import com.miscelanea.rave.BarraLuminosaItem;
import com.miscelanea.rave.RaveRegistro;
import com.miscelanea.registry.ModItems;
import com.miscelanea.sangre.HachaSangreItem;
import com.miscelanea.tinta.ArmaTinta;
import com.miscelanea.tinta.LanzatintasItem;
import com.miscelanea.tinta.RodilloItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.miscelanea.admin.Creativo.OBJETO_DE_LA_LISTA;
import static com.miscelanea.admin.Creativo.PILA;
import static com.miscelanea.admin.Creativo.SI_NO;
import static com.miscelanea.admin.Creativo.decimal;
import static com.miscelanea.admin.Creativo.entero;
import static com.miscelanea.admin.Creativo.lista;
import static com.miscelanea.admin.Creativo.permitirClave;
import static com.miscelanea.admin.Creativo.unoDe;

/**
 * Las claves propias de los objetos de Miscelánea que el creativo limitado de un rango deja pasar ({@link Creativo#permitirClave}):
 * lo que llevan los objetos de las pestañas de Miscelánea (el color del láser, el dibujo de una chapa, el estuche con
 * su Thompson...) y el estado que cogen al usarlos (la munición y los tiempos de las armas, el calor, la carga...). Sin
 * esto, un arma ya usada no se podría volver a colocar en el inventario en creativo, ni usar.
 *
 * <p>Cada valor está acotado: la munición, hasta lo que cabe en el arma; los colores, a los que hay; lo que va dentro
 * (la bayoneta, el arma del estuche, los virotes de la ballesta, la munición cargada) tiene que estar en la lista del
 * rango y pasar el mismo examen. Los contadores de tiempo van de 0 a un minuto y los momentos (la hora del juego en la
 * que se disparó, por ejemplo) solo dan una espera: uno en el futuro solo hace esperar más.
 *
 * <p><b>No pasan</b> (a propósito): lo que guarda criaturas o efectos a medida (la mochila del Aspirafantasmas con lo
 * capturado, su tanque y su reserva de efectos; las mezclas y el veneno de Dream), la übercarga ya activa de la
 * Medigun, la escarcha del hacha, a quién tiene agarrado el arma de gravedad y cualquier clave que no esté aquí.
 */
public final class CreativoMiscelanea {

    private CreativoMiscelanea() {}

    /** Un contador de tics (enfriamientos, animaciones): de cero a un minuto. */
    static final Creativo.Valor TICS = entero(0, 1200);
    /** Un momento del juego (cuándo se disparó, hasta cuándo espera): solo da una espera. */
    static final Creativo.Valor MOMENTO = entero(0, Long.MAX_VALUE);
    /** Una cuenta que solo crece (tiros hechos, sangre bebida...): no da nada. */
    static final Creativo.Valor CUENTA = entero(0, Integer.MAX_VALUE);
    /** Un color en RGB. */
    static final Creativo.Valor RGB = entero(0, 0xFFFFFF);
    /** El óxido del cobre. */
    static final Creativo.Valor OXIDO = entero(0, 3);

    private static boolean registrado;

    /** Lo llama {@code Creativo.registrar()} (en el arranque común: servidor y cliente hacen el mismo examen). */
    static synchronized void registrar() {
        if (registrado) return;
        registrado = true;

        // GeckoLib: el número de animación que se pone a cualquier objeto animado al usarlo
        permitirClave(o -> o instanceof GeoItem, "GeckoLibID", entero(0, Long.MAX_VALUE));

        colores();
        armas();
        armasDeFuego();
        herramientas();
        Miscelanea.LOGGER.debug("Creativo por rango: claves propias de Miscelánea apuntadas");
    }

    private static Predicate<Item> es(Class<?> clase) {
        return clase::isInstance;
    }

    private static Predicate<Item> es(java.util.function.Supplier<? extends Item> objeto) {
        return o -> o == objeto.get();
    }

    /** Lo que sale en las pestañas en varios colores o dibujos. */
    private static void colores() {
        List<String> tintes = new ArrayList<>();
        for (DyeColor c : DyeColor.values()) tintes.add(c.getName());
        permitirClave(es(PunteroLaserItem.class), Laser.COLOR, entero(0, Laser.COLORES.length - 1));
        permitirClave(es(MedigunItem.class), Medigun.COLOR, RGB);
        permitirClave(o -> o instanceof LanzatintasItem || o instanceof RodilloItem, ArmaTinta.COLOR, RGB);
        permitirClave(es(MovilItem.class), MovilItem.COLOR, RGB);
        permitirClave(es(ModItems.BALA_PINTURA), Pintura.COLOR, entero(0, 15));
        permitirClave(es(ChapaItem.class), "chapa", entero(0, ChapaItem.DIBUJOS.length - 1));
        permitirClave(o -> o instanceof BarraLuminosaItem || o == RaveRegistro.PULSERA.get() || o == RaveRegistro.COLLAR.get(), "color", unoDe(tintes));
        // los muebles y neones de colores: el color de su bloque (el juego no pone ningún otro estado que no exista)
        permitirClave(o -> o instanceof BlockItem && Miscelanea.MOD_ID.equals(BuiltInRegistries.ITEM.getKey(o).getNamespace()), "BlockStateTag",
                (v, ex) -> v instanceof CompoundTag c && c.size() == 1 && c.get("color") instanceof StringTag t && tintes.contains(t.getAsString()));
        permitirClave(es(LabRegistro.SUERO), "Tipo", entero(0, Sueros.TIPOS - 1));
        permitirClave(es(LabRegistro.SUERO), "Conocido", SI_NO);
        permitirClave(es(PaellaItem.class), PaellaItem.BACALAO, SI_NO);
    }

    /** Las armas de Miscelánea que no son de fuego. */
    private static void armas() {
        permitirClave(es(EscopetaItem.class), EscopetaItem.DISPARO, TICS);
        permitirClave(es(EscopetaItem.class), EscopetaItem.GANCHO, SI_NO);
        permitirClave(es(EscopetaItem.class), EscopetaItem.ESPERA, TICS);
        permitirClave(es(EscopetaItem.class), EscopetaItem.LANZADO, TICS);
        permitirClave(es(BfgItem.class), BfgItem.DISPARO, TICS);
        permitirClave(es(LanzacohetesItem.class), LanzacohetesItem.CARGADOR, entero(0, LanzacohetesItem.MAX));
        for (String k : new String[]{LanzacohetesItem.DISPARO, LanzacohetesItem.RECARGA_T, LanzacohetesItem.RECARGANDO})
            permitirClave(es(LanzacohetesItem.class), k, TICS);
        // la ballesta: los virotes cargados son flechas de verdad (una cada uno, de las que el rango puede coger)
        permitirClave(es(BallestaItem.class), Ballesta.VIROTES, lista(Ballesta.MAX, (v, ex) -> v instanceof CompoundTag c && entero(1, 1).vale(c.get("Count"), ex) && PILA.vale(v, ex)));
        permitirClave(es(BallestaItem.class), Ballesta.DISPARO, TICS);
        permitirClave(es(BallestaItem.class), Ballesta.RECARGA, TICS);
        permitirClave(es(BallestaItem.class), Ballesta.RECARGA_K, entero(0, Ballesta.MAX));
        permitirClave(es(BallestaItem.class), Ballesta.TIROS, CUENTA);
        permitirClave(es(BallestaItem.class), Ballesta.ULTIMO, MOMENTO);
        permitirClave(es(MazoItem.class), MazoItem.LANZADO, MOMENTO);
        permitirClave(es(MazoItem.class), MazoItem.PICADO, SI_NO);
        permitirClave(es(MazoItem.class), MazoItem.LISTO, SI_NO);
        permitirClave(es(MazoItem.class), MazoItem.TRUENO, entero(0, MazoItem.MAX_TRUENO));
        permitirClave(es(MazoItem.class), MazoItem.ESTELA, TICS);
        // de quién es el mazo (lo coge al llevarlo): un UUID y un nombre de jugador, sin más
        permitirClave(es(MazoItem.class), MazoItem.DUENO, (v, ex) -> v instanceof IntArrayTag a && a.size() == 4);
        permitirClave(es(MazoItem.class), MazoItem.DUENO_NOMBRE, (v, ex) -> v instanceof StringTag t && t.getAsString().matches("[A-Za-z0-9_]{1,16}"));
        permitirClave(es(HachaItem.class), HachaItem.LANZADA, SI_NO);
        permitirClave(es(HachaItem.class), HachaItem.HELADA, SI_NO);
        permitirClave(es(HachaItem.class), HachaItem.CD_LIGERO, MOMENTO);
        permitirClave(es(HachaItem.class), HachaItem.CD_PESADO, MOMENTO);
        permitirClave(es(LlaveEspadaItem.class), "Lanzada", SI_NO);
        permitirClave(es(LlaveEspadaItem.class), "LanzadaT", TICS);
        permitirClave(es(HachaSangreItem.class), HachaSangreItem.SANGRE, entero(0, HachaSangreItem.DEPOSITO));
        permitirClave(es(HachaSangreItem.class), HachaSangreItem.BEBIDO, CUENTA);
        permitirClave(es(HachaSangreItem.class), HachaSangreItem.COBRO, SI_NO);
        permitirClave(es(HachaSangreItem.class), HachaSangreItem.SECA, CUENTA);
        permitirClave(es(HachaSangreItem.class), HachaSangreItem.LIBRE, MOMENTO);
        permitirClave(es(LanzatintasItem.class), LanzatintasItem.DISPARANDO, SI_NO);
        permitirClave(es(RodilloItem.class), RodilloItem.RODANDO, SI_NO);
        permitirClave(es(RodilloItem.class), RodilloItem.FLICK_T, TICS);
        permitirClave(es(RodilloItem.class), RodilloItem.FLICK_V, TICS);
    }

    /** Las armas de fuego: la munición que llevan (hasta lo que cabe y de la que el rango puede coger) y su estado. */
    private static void armasDeFuego() {
        Predicate<Item> fuego = es(ArmaFuegoItem.class);
        permitirClave(fuego, ArmaFuegoItem.BALAS, (v, ex) -> entero(0, ((ArmaFuegoItem) ex.objeto()).capacidad(ex.pila())).vale(v, ex));
        permitirClave(fuego, ArmaFuegoItem.TIPO, OBJETO_DE_LA_LISTA);
        permitirClave(fuego, ArmaFuegoItem.ATASCO, SI_NO);
        permitirClave(fuego, ArmaFuegoItem.MODO, entero(ArmaFuegoItem.MODO_NADA, ArmaFuegoItem.MODO_RAFAGA));
        permitirClave(fuego, ArmaFuegoItem.DISPARO_T, MOMENTO);
        permitirClave(fuego, ArmaFuegoItem.FIN_CARGA, MOMENTO);
        // las de cobre: el óxido y la cera
        Predicate<Item> cobre = o -> o instanceof ArmaFuegoItem || o instanceof RifleItem || o instanceof RevolverItem || o instanceof EscopetaPresionItem;
        permitirClave(cobre, Cobre.OXIDO, OXIDO);
        permitirClave(cobre, Cobre.ENCERADO, SI_NO);
        permitirClave(cobre, "Encerada", SI_NO);
        permitirClave(cobre, Cobre.USOS, CUENTA);
        permitirClave(cobre, Cobre.CERA, entero(0, 100000));
        permitirClave(cobre, Cobre.ENCERADAS, entero(0, 64));
        permitirClave(es(ThompsonItem.class), ThompsonItem.RAFAGA, entero(0, 1000));
        permitirClave(es(ThompsonItem.class), "Acum", decimal(0, 1000));
        permitirClave(es(CanonManoItem.class), CanonManoItem.MECHA, MOMENTO);
        permitirClave(es(MosqueteItem.class), MosqueteItem.CHISPA, MOMENTO);
        permitirClave(es(MosqueteItem.class), MosqueteItem.SIN_BAYONETA, SI_NO);
        permitirClave(es(MosqueteItem.class), MosqueteItem.BAYONETA, PILA);
        permitirClave(es(WinchesterItem.class), WinchesterItem.DEPOSITO, lista(64, OBJETO_DE_LA_LISTA));
        permitirClave(es(EstucheViolinItem.class), EstucheViolinItem.ARMA, PILA);
        // el rifle
        permitirClave(es(RifleItem.class), Rifle.RECAMARA, (v, ex) -> v instanceof StringTag t && (t.getAsString().isEmpty() || OBJETO_DE_LA_LISTA.vale(v, ex)));
        permitirClave(es(RifleItem.class), Rifle.GASTADA, SI_NO);
        permitirClave(es(RifleItem.class), Rifle.CERROJO, TICS);
        permitirClave(es(RifleItem.class), Rifle.RECAMARA_COLOR, entero(0, 15));
        permitirClave(es(RifleItem.class), "Disparos", CUENTA);
        // el revólver: cada recámara, vacía o con una carga de las que el rango puede coger
        permitirClave(es(RevolverItem.class), Tambor.TAMBOR, (v, ex) -> {
            if (!(v instanceof IntArrayTag a) || a.size() > Tambor.N) return false;
            for (int i : a.getAsIntArray()) {
                if (i < 0 || i >= Carga.values().length) return false;
                Item bala = Carga.values()[i].item();
                if (bala != null && !ex.enLista(bala)) return false;
            }
            return true;
        });
        permitirClave(es(RevolverItem.class), Tambor.POS, entero(0, Tambor.N - 1));
        permitirClave(es(RevolverItem.class), Tambor.GIRADO, SI_NO);
        permitirClave(es(RevolverItem.class), Tambor.GIRO_T, MOMENTO);
        permitirClave(es(RevolverItem.class), Revolver.GASTADAS, entero(0, Tambor.N));
        permitirClave(es(RevolverItem.class), Revolver.CARGA_T, MOMENTO);
        // la escopeta de presión: la presión, hasta su tope; la tolva, de un tipo de cartucho de la lista
        permitirClave(es(EscopetaPresionItem.class), Presion.PRESION, (v, ex) -> decimal(0, Presion.tope(ex.pila())).vale(v, ex));
        permitirClave(es(EscopetaPresionItem.class), Presion.DISPAROS, entero(0, 64));
        permitirClave(es(EscopetaPresionItem.class), Presion.TOLVA, (v, ex) -> v instanceof StringTag t && TipoCartucho.porId(t.getAsString()) != null
                && ex.enLista(TipoCartucho.porId(t.getAsString()).item()));
        permitirClave(es(EscopetaPresionItem.class), Presion.TOLVA_N, entero(0, Presion.TOLVA_MAX));
        permitirClave(es(EscopetaPresionItem.class), Presion.REVENTADA, MOMENTO);
        // la gatling: el calor, las balas (hasta la cinta más larga) y de qué es la cinta
        permitirClave(es(GatlingItem.class), GatlingItem.CALOR, decimal(0, 100));
        permitirClave(es(GatlingItem.class), GatlingItem.BALAS, (v, ex) -> entero(0, EquilibrioArmas.gatlingCinta() * 3L).vale(v, ex));
        permitirClave(es(GatlingItem.class), GatlingItem.CINTA, (v, ex) -> v instanceof StringTag t && (t.getAsString().isEmpty() || OBJETO_DE_LA_LISTA.vale(v, ex)));
    }

    /** Herramientas y aparatos con estado. */
    private static void herramientas() {
        permitirClave(es(MedigunItem.class), Medigun.CARGA, decimal(0, Medigun.MAX));
        permitirClave(es(MedigunItem.class), Medigun.CURANDO, SI_NO);
        permitirClave(es(AspirafantasmasItem.class), "Modo", entero(0, Modo.values().length - 1));
        permitirClave(es(AspirafantasmasItem.class), AspirafantasmasItem.ACTIVA, SI_NO);
        permitirClave(es(AspirafantasmasItem.class), "Heat", decimal(0, Calor.MAX));
        permitirClave(es(AspirafantasmasItem.class), "Overheated", SI_NO);
        permitirClave(es(MochilaItem.class), "Carga", decimal(0, 100));
        permitirClave(es(GravedadItem.class), GravedadItem.PUNT, entero(0, 8));
        permitirClave(es(BateriaItem.class), "Gasto", decimal(0, BateriaItem.MAX));
        permitirClave(es(BateriaItem.class), "UltimoUso", MOMENTO);
        permitirClave(es(BateriaItem.class), BateriaItem.DESCARGANDO, TICS);
    }
}
