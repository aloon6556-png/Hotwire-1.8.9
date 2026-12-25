package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.registration.Owners;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resource.Identifier;
import net.minecraft.util.registry.IdRegistry;

public final class RegistryEntries {
    private RegistryEntries() {
    }

    public static List<String> describe(String mod) {
        List<String> out = new ArrayList<>();
        GameRegistries.findAll().forEach((kind, registry) -> {
            int count = 0;
            for (Object value : registry) {
                if (value != null && mod.equals(Owners.findModOf(value.getClass()))) {
                    count++;
                }
            }
            if (count > 0) {
                out.add("registry entries " + count + " of the game's " + kind);
            }
        });
        return out;
    }

    public static Set<String> findModsWithEntries() {
        Set<String> found = new HashSet<>();
        Map<Class<?>, Boolean> asked = new HashMap<>();
        GameRegistries.findAll().values().forEach(registry -> addModsOf(registry, found, asked));
        return found;
    }

    private static <T> void addModsOf(IdRegistry<Identifier, T> registry, Set<String> found,
            Map<Class<?>, Boolean> asked) {
        for (T value : registry) {
            Identifier id = value == null ? null : registry.getKey(value);
            if (id != null) {
                found.add(id.getNamespace());
            }
            if (value != null && asked.putIfAbsent(value.getClass(), true) == null) {
                String owner = Owners.findModOf(value.getClass());
                if (owner != null) {
                    found.add(owner);
                }
            }
        }
    }
}
