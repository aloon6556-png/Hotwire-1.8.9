package dev.moon.hotwire.fabric.registration;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.resource.Identifier;
import net.minecraft.util.registry.IdRegistry;

/** The two registries 1.8.9 has, with the word Hotwire uses for what is in them. */
final class GameRegistries {
    private GameRegistries() {
    }

    static Map<String, IdRegistry<Identifier, ?>> findAll() {
        Map<String, IdRegistry<Identifier, ?>> all = new LinkedHashMap<>();
        all.put("blocks", Block.REGISTRY);
        all.put("items", Item.REGISTRY);
        return all;
    }

    static Map<String, Integer> countEach() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        findAll().forEach((kind, registry) -> counts.put(kind, registry.keySet().size()));
        return counts;
    }

    static long countAll() {
        long size = 0;
        for (IdRegistry<Identifier, ?> registry : findAll().values()) {
            size = size * 31 + registry.keySet().size();
        }
        return size;
    }
}
