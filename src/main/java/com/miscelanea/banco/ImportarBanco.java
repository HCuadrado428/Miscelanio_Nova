package com.miscelanea.banco;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Trae una sola vez el saldo del banco de antes ({@code data/miscelanea_banco.dat}: una lista {@code cuentas} de
 * {@code {u, s, h}} dentro de {@code data}). Va en las mismas unidades (chips de OmegaChips o esmeraldas, como
 * {@link Dinero}), sin conversión. A cada cuenta se le suma su saldo viejo (recortado a {@code [0, tope]}) con un
 * movimiento {@link Movimiento#TRASPASO}.
 *
 * <p><b>Dos marcas</b> para no hacerlo nunca dos veces: {@code importado} ({@code cuando}, {@code cuentas},
 * {@code total}) en el banco nuevo y un archivo de texto {@code miscelanea_banco.dat.importado} al lado del viejo
 * ({@link #dejarMarca}); con cualquiera de las dos ya no se trae nada (así, aunque el banco nuevo se pierda o se vuelva a
 * una copia, no se suma otra vez). El historial viejo no se trae, y el archivo viejo nunca se toca ni se borra.
 *
 * <p>Si el archivo viejo no se puede leer (o no tiene la forma de un banco: sin {@code data} o sin {@code cuentas}), no
 * se importa nada ni queda marca: se avisa en el registro una vez y se vuelve a intentar en el siguiente arranque.
 */
public final class ImportarBanco {

    private ImportarBanco() {}

    /** Por dónde se avisa de un banco de antes que no se puede leer. Solo se cambia en las pruebas. */
    public static Consumer<String> avisos = linea -> Miscelanea.LOGGER.error(linea);

    /** El archivo del banco de antes de ese mundo. */
    public static Path archivoViejo(MinecraftServer servidor) {
        return DatosGuardados.archivo(servidor, "miscelanea_banco");
    }

    /** La marca que se deja al lado del banco de antes cuando ya se ha traído. */
    public static Path marca(Path viejo) {
        return viejo.resolveSibling(viejo.getFileName() + ".importado");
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

    /** Importa desde ese archivo a esos datos, si no está hecho ya (ni aquí ni en la marca de al lado del archivo). */
    public static Como importar(Path archivo, DatosBanco d) {
        if (d.importado != null) return Como.YA_HECHA;
        CompoundTag marca = new CompoundTag();
        marca.putLong("cuando", System.currentTimeMillis());
        if (Files.exists(marca(archivo))) {
            // ya se trajo alguna vez (el banco nuevo se ha perdido o es una copia vieja): no se vuelve a sumar
            Miscelanea.LOGGER.warn("[Banco] El banco nuevo no tenía la marca de la importación, pero {} dice que ya se hizo: no se vuelve a traer nada",
                    marca(archivo));
            marca.putBoolean("por_marca", true);
            d.importado = marca;
            d.cambiado();
            return Como.YA_HECHA;
        }
        if (!Files.isRegularFile(archivo)) {
            marca.putInt("cuentas", 0);
            marca.putLong("total", 0);
            d.importado = marca;
            d.cambiado();
            return Como.NO_HABIA;
        }
        ListTag viejas;
        try {
            CompoundTag raiz = NbtIo.readCompressed(archivo.toFile());
            if (!raiz.contains("data", Tag.TAG_COMPOUND) || !raiz.getCompound("data").contains("cuentas", Tag.TAG_LIST))
                throw new IOException("no tiene la forma de un banco (falta data.cuentas)");
            viejas = raiz.getCompound("data").getList("cuentas", Tag.TAG_COMPOUND);
        } catch (Exception e) {
            avisos.accept("[Banco] El banco de antes (" + archivo + ") no se puede leer (" + e.getMessage() + "): NO se ha traído ningún"
                    + " saldo. Se volverá a intentar en el siguiente arranque; arregla o quita ese archivo.");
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

    /**
     * Deja la marca al lado del banco de antes, sin tocarlo: un archivo de texto que dice cuándo, cuántas cuentas y
     * cuánto se trajo. @return si ha quedado escrita
     */
    public static boolean dejarMarca(Path viejo, CompoundTag hecho) {
        String texto = "El saldo de este banco ya se ha pasado al banco nuevo (miscelanea_banco_nova.dat). No borres este archivo: sin él,"
                + " se volvería a sumar.\n"
                + "cuando=" + (hecho == null ? 0 : hecho.getLong("cuando")) + "\n"
                + "cuentas=" + (hecho == null ? 0 : hecho.getInt("cuentas")) + "\n"
                + "total=" + (hecho == null ? 0 : hecho.getLong("total")) + "\n";
        try {
            Files.writeString(marca(viejo), texto, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            Miscelanea.LOGGER.warn("[Banco] No se ha podido dejar la marca {} (la del banco nuevo sí está)", marca(viejo), e);
            return false;
        }
    }
}
