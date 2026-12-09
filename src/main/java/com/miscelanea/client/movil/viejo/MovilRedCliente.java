package com.miscelanea.client.movil.viejo;

import com.miscelanea.movil.viejo.MovilRed;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import java.util.UUID;

import static com.miscelanea.client.movil.viejo.MovilCliente.*;

/** Lectura de los paquetes del servidor (mismo orden que los escribe {@code MovilServidor}/{@code Llamadas}). */
public final class MovilRedCliente {
    private MovilRedCliente() {}

    public static Msg leerMensaje(FriendlyByteBuf b) {
        return new Msg(b.readLong(), b.readUUID(), b.readUtf(), b.readLong(), b.readUtf(), b.readVarInt() - 1, b.readVarInt() - 1, b.readVarInt(),
                b.readByteArray(64));
    }

    public static void recibir(int tipo, FriendlyByteBuf b) {
        try {
            switch (tipo) {
                case MovilRed.S_SYNC -> sync(b);
                case MovilRed.S_LLAMADA -> {
                    int estado = b.readByte(), motivo = b.readByte();
                    boolean video = b.readBoolean(), grupo = b.readBoolean();
                    String nombreGrupo = b.readUtf();
                    boolean ocultoYo = b.readBoolean();
                    int n = b.readVarInt();
                    java.util.List<Parte> partes = new java.util.ArrayList<>();
                    for (int i = 0; i < n; i++) partes.add(new Parte(b.readUUID(), b.readUtf(), b.readByte()));
                    boolean mute = b.readBoolean();
                    int dos = -1;
                    UUID dId = null;
                    String dNombre = "";
                    boolean dVideo = false;
                    if (b.readBoolean()) {
                        dos = b.readByte();
                        dId = b.readUUID();
                        dNombre = b.readUtf();
                        dVideo = b.readBoolean();
                    }
                    videoParams(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
                    MovilCliente.llamada(estado, motivo, video, grupo, nombreGrupo, ocultoYo, partes, mute, dos, dId, dNombre, dVideo);
                }
                case MovilRed.S_VIDEO -> {
                    UUID de = b.readUUID();
                    FotoCache.video(de, b.readByteArray());
                }
                case MovilRed.S_POSE -> poseRemota(b.readVarInt(), b.readByte());
                case MovilRed.S_AVISO -> aviso(Component.translatable(b.readUtf(), b.readUtf()));
                case MovilRed.S_NOTI -> MovilCliente.noti(b.readByte(), b.readUtf(), b.readUtf(), b.readBoolean());
                default -> {
                }
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static void sync(FriendlyByteBuf b) {
        miNumero = b.readUtf();
        silencio = b.readBoolean();
        tono = b.readByte();
        fondo = b.readByte();
        alarma = b.readInt();
        vozServidor = b.readBoolean();
        videoServidor = b.readBoolean();
        CONTACTOS.clear();
        int n = b.readVarInt();
        for (int i = 0; i < n; i++) CONTACTOS.add(new Contacto(b.readUUID(), b.readUtf(), b.readUtf(), b.readBoolean(), b.readByte()));
        CONTACTOS.sort((x, y) -> x.conectado() != y.conectado() ? (x.conectado() ? -1 : 1) : x.nombre().compareToIgnoreCase(y.nombre()));
        CHATS.clear();
        n = b.readVarInt();
        for (int i = 0; i < n; i++) {
            ChatInfo c = new ChatInfo();
            c.id = b.readVarInt();
            c.grupo = b.readBoolean();
            c.nombre = b.readUtf();
            int m = b.readVarInt();
            for (int j = 0; j < m; j++) c.miembros.add(b.readUUID());
            if (b.readBoolean()) c.ultimo = leerMensaje(b);
            c.noLeidos = b.readVarInt();
            CHATS.add(c);
        }
        REGISTRO.clear();
        n = b.readVarInt();
        for (int i = 0; i < n; i++) REGISTRO.add(new Registro(b.readUUID(), b.readUtf(), b.readLong(), b.readByte(), b.readVarInt(), b.readBoolean()));
        // lo que venía aquí (notas de voz, Minegram, ubicación, banco, linterna) ya es del móvil nuevo
        b.readBoolean();
        b.readVarInt();
        b.readVarInt();
        b.readBoolean();
        b.readVarInt();
        b.readBoolean();
        b.readBoolean();
        b.readBoolean();
        b.readBoolean();
        sincronizado = true;
    }
}
