package com.miscelanea.banco;

import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * El dinero en mano, en las mismas unidades que el banco de antes de Miscelánea. Con <b>OmegaChips</b> el saldo va en
 * chips (1 chip = 1 moneda de cobre): cobre 1, hierro 9, oro 81 y diamante 729, y cada bloque de monedas vale 4 de su
 * moneda. Sin OmegaChips, esmeraldas (1) y bloques de esmeralda (9). Solo cuenta lo que hay en las 36 casillas del
 * inventario. Una pieza con un nombre puesto en el yunque o encantada no se toca (alguien la ha hecho especial); otros
 * datos que pueda llevar (de OmegaChips o de otro mod) no cambian lo que vale. OmegaChips no tiene API: sus objetos se
 * buscan por su id. Las pruebas pueden poner otra tabla de billetes ({@link #usarTabla}).
 *
 * <p>Con las reglas que aprendió Nova 3: aquí no se crea ni se pierde nada. {@link #cobrar} quita exactamente lo que se
 * le pide (dando el cambio) o no quita nada, y {@link #dar} dice cuánto ha podido meter de verdad. Nunca se tira nada
 * al suelo.
 */
public final class Dinero {

    private Dinero() {}

    /** Una clase de moneda (o de bloque) y lo que vale. */
    public record Billete(Item item, long valor) {}

    /** Todo lo que vale dinero, y con lo que se paga (el cambio se da en monedas), de más a menos valor. */
    private static List<Billete> todos, monedas;
    private static Boolean omega;

    /** Si el dinero son chips de OmegaChips (y no esmeraldas). */
    public static boolean omega() {
        cargar();
        return omega;
    }

    private static Item item(String id) {
        Item i = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return i == null || i == Items.AIR ? null : i;
    }

    /**
     * Pone otra tabla de billetes (para las pruebas: la de OmegaChips con objetos de vanilla en su lugar) o, con null,
     * vuelve a la de verdad.
     *
     * @param todo     lo que vale dinero
     * @param conLasQue con lo que se da el dinero (tiene que haber una de valor 1)
     */
    public static synchronized void usarTabla(List<Billete> todo, List<Billete> conLasQue, boolean comoOmega) {
        if (todo == null) {
            todos = null;
            monedas = null;
            omega = null;
            return;
        }
        if (conLasQue.stream().noneMatch(b -> b.valor() == 1)) throw new IllegalArgumentException("sin una moneda de 1 no se puede dar cualquier cambio");
        List<Billete> t = new ArrayList<>(todo), m = new ArrayList<>(conLasQue);
        t.sort((a, b) -> Long.compare(b.valor(), a.valor()));
        m.sort((a, b) -> Long.compare(b.valor(), a.valor()));
        todos = List.copyOf(t);
        monedas = List.copyOf(m);
        omega = comoOmega;
    }

    private static synchronized void cargar() {
        if (todos != null) return;
        List<Billete> t = new ArrayList<>(), m = new ArrayList<>();
        boolean conOmega = ModList.get() != null && ModList.get().isLoaded("omegachips");
        if (conOmega) {
            String[] n = {"diamond", "gold", "iron", "copper"};
            long[] v = {729, 81, 9, 1};
            for (int i = 0; i < n.length; i++) {
                Item bloque = item("omegachips:" + n[i] + "_coin_block"), moneda = item("omegachips:" + n[i] + "_coin");
                if (bloque != null) t.add(new Billete(bloque, v[i] * 4));
                if (moneda != null) {
                    t.add(new Billete(moneda, v[i]));
                    m.add(new Billete(moneda, v[i]));
                }
            }
        }
        // sin la moneda de 1 no se podría dar cualquier cambio: entonces, esmeraldas
        if (m.isEmpty() || m.stream().noneMatch(b -> b.valor() == 1)) {
            t.clear();
            m.clear();
            t.add(new Billete(Items.EMERALD_BLOCK, 9));
            t.add(new Billete(Items.EMERALD, 1));
            m.addAll(t);
            conOmega = false;
        }
        t.sort((a, b) -> Long.compare(b.valor(), a.valor()));
        m.sort((a, b) -> Long.compare(b.valor(), a.valor()));
        todos = List.copyOf(t);
        monedas = List.copyOf(m);
        omega = conOmega;
    }

    /** Todo lo que vale dinero, de más a menos valor. */
    public static List<Billete> todos() {
        cargar();
        return todos;
    }

    /** Con lo que se da el dinero (retiradas y cambio), de más a menos valor. */
    public static List<Billete> monedas() {
        cargar();
        return monedas;
    }

    /**
     * Si esa pieza se ha hecho especial a mano (con nombre de yunque o encantada): entonces no es dinero. Lo demás que
     * lleve dentro no cuenta (no se sabe si OmegaChips u otro mod les pone datos, y no cambian lo que vale).
     */
    private static boolean especial(ItemStack s) {
        return s.hasCustomHoverName() || s.isEnchanted();
    }

    private static boolean es(ItemStack s, Item que) {
        return !s.isEmpty() && s.is(que) && !especial(s);
    }

    /** Lo que vale ese montón (0 si no es dinero o es especial). */
    public static long valor(ItemStack s) {
        if (s.isEmpty() || especial(s)) return 0;
        for (Billete b : todos()) if (s.is(b.item())) return b.valor() * s.getCount();
        return 0;
    }

    /** Cuántos objetos de ese tipo lleva (de los que cuentan como dinero). */
    public static long cuantos(Player j, Item que) {
        long n = 0;
        for (ItemStack s : j.getInventory().items)
            if (es(s, que)) n += s.getCount();
        return n;
    }

    /** Cuántos objetos de dinero lleva encima, entre todos. */
    public static long objetos(Player j) {
        long n = 0;
        for (Billete b : todos()) n += cuantos(j, b.item());
        return n;
    }

    /** Cuánto dinero lleva encima. */
    public static long enInventario(Player j) {
        long n = 0;
        for (ItemStack s : j.getInventory().items) n += valor(s);
        return n;
    }

    /** Quita hasta {@code n} objetos de ese tipo, empezando por las últimas casillas. @return cuántos ha quitado */
    private static long quitar(Inventory inv, Item que, long n) {
        NonNullList<ItemStack> casillas = inv.items;
        long quitados = 0;
        for (int i = casillas.size() - 1; i >= 0 && quitados < n; i--) {
            ItemStack s = casillas.get(i);
            if (!es(s, que)) continue;
            int k = (int) Math.min(n - quitados, s.getCount());
            s.shrink(k);
            quitados += k;
            if (s.isEmpty()) casillas.set(i, ItemStack.EMPTY);
        }
        return quitados;
    }

    /** Mete hasta {@code n} objetos de ese tipo: primero en montones empezados y luego en casillas vacías. @return cuántos han cabido */
    private static long meter(Inventory inv, Item que, long n) {
        if (n <= 0) return 0;
        NonNullList<ItemStack> casillas = inv.items;
        int tope = que.getMaxStackSize();
        long faltan = n;
        for (int i = 0; i < casillas.size() && faltan > 0; i++) {
            ItemStack s = casillas.get(i);
            // solo se apila con montones sin datos: los que traen algo se dejan como están
            if (!es(s, que) || s.hasTag() || s.getCount() >= tope) continue;
            int k = (int) Math.min(faltan, tope - s.getCount());
            s.grow(k);
            faltan -= k;
        }
        for (int i = 0; i < casillas.size() && faltan > 0; i++) {
            if (!casillas.get(i).isEmpty()) continue;
            int k = (int) Math.min(faltan, tope);
            casillas.set(i, new ItemStack(que, k));
            faltan -= k;
        }
        return n - faltan;
    }

    /** Mete {@code n} de dinero con los menos objetos posibles. @return cuánto ha cabido */
    private static long meterDinero(Inventory inv, long n) {
        long dado = 0;
        for (Billete b : monedas()) {
            long cuantos = (n - dado) / b.valor();
            if (cuantos > 0) dado += meter(inv, b.item(), cuantos) * b.valor();
        }
        return dado;
    }

    /**
     * Quita del inventario exactamente {@code n} de dinero. Gasta primero lo que más vale sin pasarse (bloques enteros,
     * monedas grandes) y el resto con lo pequeño; si con lo que lleva no se puede pagar justo, rompe una pieza más (la
     * más pequeña que quede) y devuelve el cambio en monedas. Si el cambio no cabe, no se hace nada y el inventario
     * queda como estaba.
     *
     * @return si se ha quitado (todo o nada)
     */
    public static boolean cobrar(Player j, long n) {
        Inventory inv = j.getInventory();
        if (n <= 0 || n > enInventario(j)) return false;
        List<Billete> t = todos();
        long[] hay = new long[t.size()], gasto = new long[t.size()];
        for (int k = 0; k < t.size(); k++) hay[k] = cuantos(j, t.get(k).item());
        long falta = n;
        for (int k = 0; k < t.size(); k++) {
            gasto[k] = Math.min(hay[k], falta / t.get(k).valor());
            falta -= gasto[k] * t.get(k).valor();
        }
        long cambio = 0;
        if (falta > 0) {
            // aquí cada pieza que queda vale más que lo que falta: se rompe la más pequeña
            for (int k = t.size() - 1; k >= 0; k--)
                if (hay[k] > gasto[k]) {
                    gasto[k]++;
                    cambio = t.get(k).valor() - falta;
                    falta = 0;
                    break;
                }
            if (falta > 0) return false;
        }
        List<ItemStack> antes = new ArrayList<>(inv.items.size());
        for (ItemStack s : inv.items) antes.add(s.copy());
        for (int k = 0; k < t.size(); k++) quitar(inv, t.get(k).item(), gasto[k]);
        if (meterDinero(inv, cambio) != cambio) {
            for (int i = 0; i < antes.size(); i++) inv.items.set(i, antes.get(i));
            inv.setChanged();
            return false;
        }
        inv.setChanged();
        return true;
    }

    /**
     * Mete en el inventario hasta {@code n} de dinero con los menos objetos posibles. Lo que no quepa no se da (nunca
     * va al suelo).
     *
     * @return cuánto dinero se ha dado de verdad (de 0 a {@code n})
     */
    public static long dar(Player j, long n) {
        if (n <= 0) return 0;
        Inventory inv = j.getInventory();
        long dado = meterDinero(inv, n);
        if (dado > 0) inv.setChanged();
        return dado;
    }
}
