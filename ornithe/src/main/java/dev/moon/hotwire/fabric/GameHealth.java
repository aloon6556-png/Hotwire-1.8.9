package dev.moon.hotwire.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.resource.Identifier;
import net.minecraft.util.registry.IdRegistry;

final class GameHealth {
    private GameHealth() {
    }

    static List<String> findProblems() {
        List<String> problems = new ArrayList<>();
        check(Block.REGISTRY, Blocks.STONE, "block", problems);
        check(Item.REGISTRY, Items.APPLE, "item", problems);
        return problems;
    }

    @SuppressWarnings("ReferenceEquality")
    private static <T> void check(IdRegistry<Identifier, T> registry, T entry, String what, List<String> problems) {
        Identifier key = registry.getKey(entry);
        if (key == null) {
            problems.add("the " + what + " registry no longer knows " + entry);
            return;
        }
        if (registry.get(new Identifier(key.toString())) != entry) {
            problems.add("the " + what + " registry no longer finds " + key + " by its key");
        }
        if (registry.get(registry.getId(entry)) != entry) {
            problems.add("the " + what + " registry no longer finds " + key + " by its number");
        }
    }
}
