package dev.moon.hotwire.redefine;

import dev.moon.hotwire.jar.AccessWidenerText;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;

/**
 * The {@code inject-interface} lines of mods that came in while the game ran. The loader gives a class the interface as
 * it loads. A class that is loaded already has it in its original bytes from then on, so it only has to be rebuilt once
 * with the mod: the split then carries the interface and its default methods beside the class.
 */
public final class InjectedInterfaces {
    private record Line(String owner, String face) {
    }

    private static final String KIND = "inject-interface";
    private static final Map<String, Set<Line>> BY_MOD = new ConcurrentHashMap<>();

    private InjectedInterfaces() {
    }

    public static boolean register(String mod, List<AccessWidenerText.Clause> clauses) {
        Set<Line> lines = new LinkedHashSet<>();
        for (AccessWidenerText.Clause clause : clauses) {
            if (clause.kind().equals(KIND)) {
                String named = clause.text().trim().split("\\s+")[2];
                int arguments = named.indexOf('<');
                lines.add(new Line(clause.owner(), arguments < 0 ? named : named.substring(0, arguments)));
            }
        }
        if (lines.isEmpty()) {
            BY_MOD.remove(mod);
            return false;
        }
        BY_MOD.put(mod, Set.copyOf(lines));
        return true;
    }

    public static Set<String> findClassesFor(Collection<String> mods, Collection<String> on,
            Function<String, @Nullable Class<?>> findLoaded) {
        Set<String> classes = new TreeSet<>();
        for (String mod : mods) {
            for (Line line : on.contains(mod) ? BY_MOD.getOrDefault(mod, Set.of()) : Set.<Line>of()) {
                Class<?> owner = findLoaded.apply(line.owner());
                if (owner != null && !has(owner, line.face())) {
                    classes.add(line.owner());
                }
            }
        }
        return classes;
    }

    private static boolean has(Class<?> owner, String face) {
        if (Linker.carriesClass(face, owner)) {
            return true;
        }
        Deque<Class<?>> open = new ArrayDeque<>();
        for (Class<?> at = owner; at != null; at = at.getSuperclass()) {
            open.addAll(List.of(at.getInterfaces()));
        }
        while (!open.isEmpty()) {
            Class<?> at = open.remove();
            if (Type.getInternalName(at).equals(face)) {
                return true;
            }
            open.addAll(List.of(at.getInterfaces()));
        }
        return false;
    }
}
