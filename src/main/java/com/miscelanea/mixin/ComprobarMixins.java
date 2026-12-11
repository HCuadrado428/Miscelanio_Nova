package com.miscelanea.mixin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Los mixins que marcan y recogen los mensajes del vanish llevan {@code require = 0}: si otro mod (o una versión de
 * Forge) cambia el sitio donde se enganchan, el juego arranca igual. Pero entonces el vanish deja escapar algo, así que
 * aquí, después de aplicar cada uno, se mira que cada uno de sus enganches se haya puesto de verdad en la clase del
 * juego; si no, sale un aviso en el registro del servidor diciendo cuál.
 *
 * <p>Además deja dicho a qué clases van todos los mixins del mod (propiedad {@code miscelanea.mixins.destinos}), para que
 * la CI pueda cargarlas todas en un servidor sin jugadores ({@code base.MixinsAlArrancar}).
 */
public class ComprobarMixins implements IMixinConfigPlugin {

    private static final Logger LOGGER = LogManager.getLogger("miscelanea");

    /** Los mixins que se vigilan (los del vanish, con {@code require = 0}). */
    private static final Set<String> VIGILADOS = Set.of("ListaJugadoresMixin", "ConexionJugadorMixin", "JugadorServidorMixin", "LogrosMixin",
            "ConsultaMixin");
    private static final Set<String> INYECTORES = Set.of("Lorg/spongepowered/asm/mixin/injection/Inject;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;");

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        // a qué clases van los mixins del mod, para quien quiera cargarlas todas y ver que se aplican
        // (base.MixinsAlArrancar, en la CI): desde el mod no se puede llamar a las clases de este paquete
        System.setProperty("miscelanea.mixins.destinos", String.join(",", myTargets).replace('/', '.'));
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        String corto = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        if (!VIGILADOS.contains(corto)) return;
        try {
            ClassNode mixin = mixinInfo.getClassNode(0);
            for (MethodNode m : mixin.methods) {
                if (!inyector(m)) continue;
                if (!llamado(targetClass, m.name)) {
                    LOGGER.warn("Miscelánea: el enganche {}.{} no se ha aplicado a {} (¿otro mod cambia ese código?). El vanish puede dejar"
                            + " ver algo que debería tapar (entradas, salidas, muertes, logros o la consulta del servidor).", corto, m.name, targetClassName);
                }
            }
        } catch (RuntimeException e) {
            LOGGER.warn("Miscelánea: no se ha podido comprobar el mixin {}", corto, e);
        }
    }

    private static boolean inyector(MethodNode m) {
        for (List<AnnotationNode> l : List.of(m.visibleAnnotations == null ? List.<AnnotationNode>of() : m.visibleAnnotations,
                m.invisibleAnnotations == null ? List.<AnnotationNode>of() : m.invisibleAnnotations))
            for (AnnotationNode a : l)
                if (INYECTORES.contains(a.desc)) return true;
        return false;
    }

    /** Si algún método de la clase del juego llama a ese enganche (Mixin le cambia el nombre, pero acaba igual). */
    private static boolean llamado(ClassNode clase, String nombre) {
        for (MethodNode m : clase.methods)
            for (AbstractInsnNode i : m.instructions)
                if (i instanceof MethodInsnNode llamada && llamada.owner.equals(clase.name)
                        && (llamada.name.equals(nombre) || llamada.name.endsWith("$" + nombre))) return true;
        return false;
    }
}
