package dev.moon.hotwire.fabric.registration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.resource.Identifier;
import net.minecraft.util.registry.IdRegistry;

public final class RegisteredContent {
    private static Set<Object> found = Set.of();
    private static long foundAt = -1;

    private RegisteredContent() {
    }

    public static long findSizes() {
        return GameRegistries.countAll();
    }

    /** Starts a look at which of the game's registries grow; asked again, it names them. */
    public static Supplier<List<String>> watchGrowth() {
        Map<String, Integer> before = GameRegistries.countEach();
        return () -> {
            List<String> grew = new ArrayList<>();
            GameRegistries.countEach().forEach((kind, count) -> {
                int more = count - before.getOrDefault(kind, count);
                if (more > 0) {
                    grew.add(kind + " +" + more);
                }
            });
            return grew;
        };
    }

    public static synchronized Set<Object> find() {
        long size = findSizes();
        if (size == foundAt) {
            return found;
        }
        Set<Object> registered = Collections.newSetFromMap(new IdentityHashMap<>());
        for (IdRegistry<Identifier, ?> registry : GameRegistries.findAll().values()) {
            for (Object value : registry) {
                if (value == null) {
                    continue;
                }
                registered.add(value);
                if (value instanceof Block block) {
                    registered.addAll(block.stateDefinition().all());
                }
            }
        }
        found = Collections.unmodifiableSet(registered);
        foundAt = size;
        return found;
    }
}
