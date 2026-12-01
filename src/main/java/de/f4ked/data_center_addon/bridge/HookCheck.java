package de.f4ked.data_center_addon.bridge;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Watches the add-on's mixins as they are applied. The add-on's hooks into Data Center use {@code require = 0},
 * so a Data Center update that changes a method makes the hook stop silently instead of crashing the game.
 * This plugin notes which hooks really ended up in Data Center's code, so {@link HookReport} can name the
 * missing ones.
 * <p>
 * A hook counts as in place when the target class calls its handler method after the mixin was applied.
 * Accessors and invokers have no handlers and count as in place once their mixin applied.
 * <p>
 * Runs while classes load, before Minecraft is set up: it must not touch any game class.
 */
public final class HookCheck implements IMixinConfigPlugin {
    private static final Set<String> INJECTORS = Set.of(
            "Lorg/spongepowered/asm/mixin/injection/Inject;",
            "Lorg/spongepowered/asm/mixin/injection/Redirect;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;");

    /** Mixins that should apply, by simple name. */
    private static final Set<String> EXPECTED = ConcurrentHashMap.newKeySet();
    /** Per applied mixin (simple name): the handlers that did not end up in the target; empty = all in place. */
    private static final Map<String, List<String>> APPLIED = new ConcurrentHashMap<>();

    /** The mixins that should have applied so far, sorted. */
    public static List<String> expected() {
        List<String> list = new ArrayList<>(EXPECTED);
        Collections.sort(list);
        return list;
    }

    /** Per mixin that applied: the handlers missing in its target. Mixins that never applied are absent. */
    public static Map<String, List<String>> applied() {
        return new TreeMap<>(APPLIED);
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        EXPECTED.add(simple(mixinClassName));
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        List<String> missing = new ArrayList<>();
        try {
            ClassNode mixin = mixinInfo.getClassNode(0);
            Set<String> called = calls(targetClass);
            for (MethodNode method : mixin.methods) {
                if (isHandler(method) && called.stream().noneMatch(name -> name.endsWith(method.name))) {
                    missing.add(method.name);
                }
            }
        } catch (RuntimeException e) {
            // the check must never break loading; an unreadable mixin counts as in place
        }
        APPLIED.merge(simple(mixinClassName), missing, (a, b) -> {
            List<String> all = new ArrayList<>(a);
            all.addAll(b);
            return all;
        });
    }

    /** The names of all methods the class calls on itself (where mixin's merged handlers live). */
    private static Set<String> calls(ClassNode target) {
        Set<String> names = new HashSet<>();
        for (MethodNode method : target.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(target.name)) {
                    names.add(call.name);
                }
            }
        }
        return names;
    }

    private static boolean isHandler(MethodNode method) {
        return annotated(method.visibleAnnotations) || annotated(method.invisibleAnnotations);
    }

    private static boolean annotated(List<AnnotationNode> annotations) {
        if (annotations != null) {
            for (AnnotationNode annotation : annotations) {
                if (INJECTORS.contains(annotation.desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String simple(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }
}
