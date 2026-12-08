package com.miscelanea.banco;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Trae una sola vez el saldo del banco de antes ({@code data/miscelanea_banco.dat}: una lista {@code cuentas} de
 * {@code {u, s, h}}). Va en las mismas unidades (chips de OmegaChips o esmeraldas, como {@link Dinero}), sin conversión.
 * A cada cuenta se le suma su saldo viejo (recortado a {@code [0, tope]}) con un movimiento {@link Movimiento#TRASPASO},
 * y queda la marca {@code importado} ({@code cuando}, {@code cuentas}, {@code total}) en el banco nuevo para no volver a
 * hacerlo. El historial viejo no se trae, y el archivo viejo nunca se toca ni se borra. Si no se puede leer, no se
 * importa nada, se avisa en el registro y se vuelve a intentar en el siguiente arranque.
 */
public final class ImportarBanco {

    private ImportarBanco() {}

    /** El archivo del banco de antes de ese mundo. */
    public static Path archivoViejo(MinecraftServer servidor) {
        return DatosGuardados.archivo(servidor, "miscelanea_banco");
    }

    /** Cómo ha ido una importación. */
    public enum Como {
        /** Ya estaba hecha: no se ha tocado nada. */
        YA_HECHA,
        /** No había banco de antes: queda la marca y nada más. */
        NO_HABIA,
        /** Se ha traído el saldo. */
        HECHA,
        /** El archivo viejo no se puede leer: no se ha traído nada ni se ha puesto la marca. */
        ROTO
    }

    /** Importa desde ese archivo a esos datos, si no está hecho ya. */
    public static Como importar(Path archivo, DatosBanco d) {
        if (d.importado != null) return Como.YA_HECHA;
        CompoundTag marca = new CompoundTag();
        marca.putLong("cuando", System.currentTimeMillis());
        if (!Files.isRegularFile(archivo)) {
            marca.putInt("cuentas", 0);
            marca.putLong("total", 0);
            d.importado = marca;
            d.cambiado();
            return Como.NO_HABIA;
        }
        ListTag viejas;
        try {
            viejas = NbtIo.readCompressed(archivo.toFile()).getCompound("data").getList("cuentas", Tag.TAG_COMPOUND);
        } catch (Exception e) {
            Miscelanea.LOGGER.error("[Banco] El banco de antes ({}) no se puede leer: NO se ha traído ningún saldo. Se volverá a intentar"
                    + " en el siguiente arranque; arregla o quita ese archivo.", archivo, e);
            return Como.ROTO;
        }
        int cuentas = 0;
        long total = 0;
        for (int i = 0; i < viejas.size(); i++) {
            CompoundTag v = viejas.getCompound(i);
            if (!v.hasUUID("u")) continue;
            UUID quien = v.getUUID("u");
            long saldo = v.getLong("s");
            if (saldo < 0 || saldo > Banco.SALDO_MAXIMO) {
                Miscelanea.LOGGER.warn("[Banco] La cuenta {} del banco de antes tenía un saldo imposible ({}): se ajusta", quien, saldo);
                saldo = Math.max(0, Math.min(Banco.SALDO_MAXIMO, saldo));
            }
            if (saldo == 0) continue;
            DatosBanco.Cuenta c = d.cuenta(quien);
            long cabe = Math.min(saldo, Banco.SALDO_MAXIMO - c.saldo);
            if (cabe <= 0) continue;
            c.saldo += cabe;
            d.anotar(c, Movimiento.TRASPASO, null, "", cabe, "", Banco.tope());
            cuentas++;
            total += cabe;
        }
        marca.putInt("cuentas", cuentas);
        marca.putLong("total", total);
        d.importado = marca;
        d.cambiado();
        Miscelanea.LOGGER.info("[Banco] Traído el saldo del banco de antes: {} cuentas, {} en total (el archivo viejo se queda donde está)", cuentas, total);
        return Como.HECHA;
    }
}
