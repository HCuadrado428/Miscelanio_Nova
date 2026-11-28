package com.miscelanea.camaras;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Dónde están las cámaras de vigilancia de una dimensión, su canal y su nombre. Se guarda con el mundo: así se puede ver una
 * cámara aunque su zona no esté cargada (el servidor la carga mientras alguien la mira). Se apunta sola al colocar o cargar
 * una cámara y se borra al romperla.
 */
public final class CamarasGuardadas extends SavedData {
    public record Camara(int canal, String nombre) {}

    private final Map<BlockPos, Camara> camaras = new HashMap<>();

    public static CamarasGuardadas de(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(CamarasGuardadas::leer, CamarasGuardadas::new, "miscelanea_camaras");
    }

    void apuntar(BlockPos p, int canal, String nombre) {
        Camara nueva = new Camara(canal, nombre == null ? "" : nombre);
        if (!nueva.equals(camaras.put(p.immutable(), nueva))) setDirty();
    }

    void quitar(BlockPos p) {
        if (camaras.remove(p) != null) setDirty();
    }

    /** Canal de la cámara que hay en esa posición, o -1 si ahí no hay ninguna. */
    int canal(BlockPos p) {
        Camara c = camaras.get(p);
        return c == null ? -1 : c.canal();
    }

    /** La cámara de ese canal más cercana a {@code cerca} (si varias comparten canal), o null si no hay ninguna. */
    @Nullable
    BlockPos buscar(int canal, BlockPos cerca) {
        BlockPos mejor = null;
        double d = Double.MAX_VALUE;
        for (Map.Entry<BlockPos, Camara> e : camaras.entrySet()) {
            if (e.getValue().canal() != canal) continue;
            double x = e.getKey().distSqr(cerca);
            if (x < d) {
                d = x;
                mejor = e.getKey();
            }
        }
        return mejor;
    }

    /** Canales que tienen cámara, con su nombre (el primero que lo tenga). */
    Map<Integer, String> lista() {
        TreeMap<Integer, String> l = new TreeMap<>();
        for (Camara c : camaras.values()) l.merge(c.canal(), c.nombre(), (a, b) -> a.isEmpty() ? b : a);
        return l;
    }

    public int cuantas() {
        return camaras.size();
    }

    private static CamarasGuardadas leer(CompoundTag t) {
        CamarasGuardadas g = new CamarasGuardadas();
        for (Tag x : t.getList("Camaras", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            g.camaras.put(NbtUtils.readBlockPos(c.getCompound("Pos")), new Camara(c.getInt("Canal"), c.getString("Nombre")));
        }
        return g;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Map.Entry<BlockPos, Camara> e : camaras.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.put("Pos", NbtUtils.writeBlockPos(e.getKey()));
            c.putInt("Canal", e.getValue().canal());
            c.putString("Nombre", e.getValue().nombre());
            l.add(c);
        }
        t.put("Camaras", l);
        return t;
    }
}
