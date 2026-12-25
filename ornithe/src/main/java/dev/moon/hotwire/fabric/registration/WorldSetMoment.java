package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.redefine.StartArguments;
import dev.moon.hotwire.redefine.StaticCalls;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.slf4j.LoggerFactory;

public final class WorldSetMoment {
    // The message shown while the world loads comes along.
    private static final String DESC = Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(ClientWorld.class),
            Type.getType(String.class));
    // The world alone, as the game hands it to what draws it.
    private static final List<String> ALONE = List.of(
            Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(ClientWorld.class)),
            Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(World.class)));
    public static final String NAME = findName();

    private static final String KEY = Type.getInternalName(Minecraft.class) + "." + NAME + DESC;

    private static final Map<String, Map<String, Set<String>>> HANDED_ON = findHandedOn();

    private WorldSetMoment() {
    }

    public static void save(ClientWorld level, @Nullable String message) {
        StartArguments.save(KEY, level, message == null ? "" : message);
        forEachHandedOn(moment -> StartArguments.save(moment, level));
    }

    public static void forget() {
        StartArguments.forget(KEY);
        forEachHandedOn(StartArguments::forget);
    }

    private static void forEachHandedOn(Consumer<String> work) {
        HANDED_ON.forEach((desc, owners) -> owners.forEach((owner, names) -> names.forEach(name ->
                work.accept(owner + "." + name + desc))));
    }

    public static Set<String> getHandedOn(String owner) {
        Set<String> names = new HashSet<>();
        HANDED_ON.values().forEach(owners -> names.addAll(owners.getOrDefault(owner, Set.of())));
        return names;
    }

    private static Map<String, Map<String, Set<String>>> findHandedOn() {
        Map<String, Map<String, Set<String>>> found = new HashMap<>();
        try (InputStream file = Minecraft.class.getResourceAsStream(
                "/" + Minecraft.class.getName().replace('.', '/') + ".class")) {
            byte[] game = file == null ? null : file.readAllBytes();
            for (String desc : game == null ? List.<String>of() : ALONE) {
                found.put(desc, StaticCalls.findGiven(game, desc));
            }
        } catch (IOException e) {
            LoggerFactory.getLogger(WorldSetMoment.class).debug("[Hotwire] the game's class could not be read", e);
        }
        if (found.values().stream().allMatch(Map::isEmpty)) {
            LoggerFactory.getLogger(WorldSetMoment.class).warn("[Hotwire] nothing is known to take the world as it is"
                    + " set: a mod turned on in a world misses what its hooks there make");
        }
        return found;
    }

    private static String findName() {
        return MethodNames.find(Minecraft.class, DESC, Opcodes.ACC_PUBLIC, "setWorld");
    }
}
