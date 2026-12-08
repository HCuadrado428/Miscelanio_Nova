package com.miscelanea.movil.chats;

import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lo que la agenda y los chats guardan en el servidor, para todos los jugadores: quién llevaba móvil la última vez
 * que se le vio, y los chats con sus mensajes. Va en {@code data/miscelanea_chats_nova.dat}, aparte de los datos por
 * jugador del móvil: si un día este archivo se estropea, no se lleva por delante lo demás (y al revés). Los chats del
 * móvil de antes no se traen: siguen en su archivo.
 *
 * <p>Lo que venga de una versión más nueva, o que esta no entienda, se conserva tal cual al volver a guardar (en el
 * archivo, en cada chat, en cada mensaje y en cada persona).
 */
public class DatosChats extends DatosGuardados {

    public static final int VERSION = 1;
    public static final String ARCHIVO = "miscelanea_chats_nova";
    private static final String[] CONOCIDAS_PERSONA = {"nombre", "movil", "visto"};

    /** Alguien a quien el servidor ha visto alguna vez. */
    public static final class Persona {
        public final UUID id;
        public String nombre = "";
        /** Si llevaba un móvil encima la última vez que se miró (al salir, se queda como estaba). */
        public boolean movil;
        /** Cuándo se le vio por última vez (hora de verdad). */
        public long visto;
        private CompoundTag otros;

        Persona(UUID id) {
            this.id = id;
        }
    }

    private final Map<UUID, Persona> personas = new HashMap<>();
    private final Map<Integer, Chat> chats = new LinkedHashMap<>();
    private final List<Tag> chatsIlegibles = new ArrayList<>();
    private int siguiente = 1;

    // índices (no se guardan: salen de los chats)
    private final Map<UUID, Set<Integer>> deCadaUno = new HashMap<>();
    private final Map<String, Integer> privados = new HashMap<>();

    public static DatosChats de(MinecraftServer servidor) {
        return DatosGuardados.abrir(servidor, ARCHIVO, DatosChats::new);
    }

    /** Lee un trozo como si viniera del archivo (lo hace {@link #de}; las pruebas, a mano). */
    public static DatosChats desde(CompoundTag tag) {
        DatosChats d = new DatosChats();
        d.cargarDe(tag);
        return d;
    }

    /** Una copia de ese trozo sin las claves que sí se entienden, o null si no sobra nada. */
    static CompoundTag sobrante(CompoundTag t, String... conocidas) {
        CompoundTag resto = t.copy();
        for (String clave : conocidas) resto.remove(clave);
        return resto.isEmpty() ? null : resto;
    }

    // ------------------------------------------------------------------ personas

    /** Lo que se sabe de esa persona, o null si nunca se la ha visto. */
    public Persona persona(UUID id) {
        return personas.get(id);
    }

    public Collection<Persona> personas() {
        return personas.values();
    }

    /** Apunta cómo se llama esa persona y si lleva móvil. */
    public Persona recordar(UUID id, String nombre, boolean movil) {
        Persona p = personas.computeIfAbsent(id, Persona::new);
        p.nombre = nombre;
        p.movil = movil;
        p.visto = System.currentTimeMillis();
        cambiado();
        return p;
    }

    /** El nombre de esa persona ({@code ?} si nunca se la ha visto). */
    public String nombre(UUID id) {
        Persona p = personas.get(id);
        return p == null || p.nombre.isEmpty() ? "?" : p.nombre;
    }

    // ------------------------------------------------------------------ chats

    public Chat chat(int id) {
        return chats.get(id);
    }

    public Collection<Chat> chats() {
        return chats.values();
    }

    /** Los chats en los que está esa persona. */
    public List<Chat> de(UUID quien) {
        List<Chat> l = new ArrayList<>();
        for (int id : deCadaUno.getOrDefault(quien, Set.of())) {
            Chat c = chats.get(id);
            if (c != null) l.add(c);
        }
        return l;
    }

    /** En cuántos grupos está esa persona. */
    public int grupos(UUID quien) {
        int n = 0;
        for (Chat c : de(quien)) if (c.grupo) n++;
        return n;
    }

    private static String clave(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "/" + b : b + "/" + a;
    }

    /** El chat entre esas dos personas, o null si no han abierto ninguno. */
    public Chat privado(UUID a, UUID b) {
        Integer id = privados.get(clave(a, b));
        return id == null ? null : chats.get(id);
    }

    /** Crea el chat entre dos personas (si ya existía, devuelve ese). No comprueba permisos: eso es cosa de {@link Chats}. */
    public Chat nuevoPrivado(UUID creador, UUID otro) {
        Chat ya = privado(creador, otro);
        if (ya != null) return ya;
        Chat c = nuevo(false, creador);
        meter(c, creador);
        meter(c, otro);
        privados.put(clave(creador, otro), c.id);
        return c;
    }

    /** Crea un grupo con solo quien lo crea dentro. No comprueba permisos ni límites: eso es cosa de {@link Chats}. */
    public Chat nuevoGrupo(String nombre, UUID creador) {
        Chat c = nuevo(true, creador);
        c.nombre = nombre;
        meter(c, creador);
        return c;
    }

    private Chat nuevo(boolean grupo, UUID creador) {
        Chat c = new Chat(siguiente++, grupo);
        c.creador = creador;
        c.creado = System.currentTimeMillis();
        chats.put(c.id, c);
        cambiado();
        return c;
    }

    /**
     * Mete a alguien en un chat. Lo que había antes lo da por leído, pero <b>lo puede leer</b>: quien entra en un grupo ve
     * el historial de antes de entrar. Es una decisión (como en Nova 3), no un descuido: si un día no se quiere, aquí es
     * donde hay que apuntar desde qué mensaje ve cada uno.
     */
    public void meter(Chat c, UUID quien) {
        c.miembros.putIfAbsent(quien, c.siguiente - 1);
        deCadaUno.computeIfAbsent(quien, u -> new LinkedHashSet<>()).add(c.id);
        cambiado();
    }

    /**
     * Saca a alguien de un chat. Si era quien lo creó, el grupo pasa al que más tiempo lleva; si no queda nadie, el
     * chat se borra.
     */
    public void sacar(Chat c, UUID quien) {
        c.olvidar(quien);
        Set<Integer> suyos = deCadaUno.get(quien);
        if (suyos != null) suyos.remove(c.id);
        if (c.miembros.isEmpty()) chats.remove(c.id);
        else if (quien.equals(c.creador)) c.creador = c.miembros.keySet().iterator().next();
        cambiado();
    }

    private void indexar(Chat c) {
        for (UUID m : c.miembros.keySet()) deCadaUno.computeIfAbsent(m, u -> new LinkedHashSet<>()).add(c.id);
        if (!c.grupo && c.miembros.size() == 2) {
            UUID[] dos = c.miembros.keySet().toArray(new UUID[0]);
            privados.put(clave(dos[0], dos[1]), c.id);
        }
    }

    // ------------------------------------------------------------------ archivo

    @Override
    protected int version() {
        return VERSION;
    }

    @Override
    protected void leer(CompoundTag tag) {
        CompoundTag ps = tag.getCompound("personas");
        for (String clave : ps.getAllKeys()) {
            try {
                Persona p = new Persona(UUID.fromString(clave));
                CompoundTag t = ps.getCompound(clave);
                p.nombre = t.getString("nombre");
                p.movil = t.getBoolean("movil");
                p.visto = t.getLong("visto");
                p.otros = sobrante(t, CONOCIDAS_PERSONA);
                personas.put(p.id, p);
            } catch (IllegalArgumentException e) {
                // no es una persona: se queda en lo que venía en el archivo y vuelve a él tal cual
            }
        }
        int mayor = 0;
        for (Tag t : tag.getList("chats", Tag.TAG_COMPOUND)) {
            Chat c = Chat.cargar((CompoundTag) t);
            if (c == null || chats.containsKey(c.id)) {
                chatsIlegibles.add(t.copy());
                continue;
            }
            chats.put(c.id, c);
            indexar(c);
            mayor = Math.max(mayor, c.id);
        }
        siguiente = Math.max(Math.max(1, tag.getInt("siguiente")), mayor + 1);
    }

    @Override
    protected void escribir(CompoundTag tag) {
        tag.putInt("siguiente", siguiente);
        CompoundTag ps = tag.getCompound("personas");
        personas.forEach((id, p) -> {
            CompoundTag t = p.otros == null ? new CompoundTag() : p.otros.copy();
            t.putString("nombre", p.nombre);
            t.putBoolean("movil", p.movil);
            t.putLong("visto", p.visto);
            ps.put(id.toString(), t);
        });
        tag.put("personas", ps);
        ListTag cs = new ListTag();
        for (Chat c : chats.values()) cs.add(c.guardar());
        for (Tag raro : chatsIlegibles) cs.add(raro.copy());
        tag.put("chats", cs);
    }
}
