package com.miscelanea.pruebas;

import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;

/** Unos datos guardados de juguete para probar {@link DatosGuardados}: un contador y un nombre. */
public class DatosDePrueba extends DatosGuardados {

    public int contador;
    public String nombre = "";
    /** Cada cuánto se escribe (para las pruebas de las tandas). */
    public long cadaMs = 0;

    @Override
    protected int version() {
        return 2;
    }

    @Override
    protected long cadaMs() {
        return cadaMs;
    }

    @Override
    protected void leer(CompoundTag tag) {
        contador = tag.getInt("contador");
        nombre = tag.getString("nombre");
    }

    @Override
    protected void escribir(CompoundTag tag) {
        tag.putInt("contador", contador);
        if (nombre.isEmpty()) tag.remove("nombre");
        else tag.putString("nombre", nombre);
    }

    /** Lee un trozo como si viniera del archivo (lo mismo que hace el juego al abrirlo). */
    public static DatosDePrueba desde(CompoundTag tag) {
        DatosDePrueba d = new DatosDePrueba();
        d.cargarDe(tag);
        return d;
    }
}
