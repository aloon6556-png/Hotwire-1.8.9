package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.redefine.FieldHolders;
import dev.moon.hotwire.redefine.FieldSlots;
import dev.moon.hotwire.redefine.OffWindowObjects;
import dev.moon.hotwire.registration.Fields;
import java.lang.ref.WeakReference;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.world.RenderChunkStorage;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.HitResult;
import net.minecraft.world.chunk.WorldChunk;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ClosedWorldHolders {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClosedWorldHolders.class);
    private static WeakReference<@Nullable ClientWorld> last = new WeakReference<>(null);

    // OneClient's menu has a world of its own, which was never open and must stay.
    private static final Set<ClientWorld> OPENED =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private ClosedWorldHolders() {
    }

    public static void tick(Minecraft game) {
        ClientWorld now = Spellings.findWorld();
        if (last.refersTo(now)) {
            return;
        }
        last = new WeakReference<>(now);
        if (now != null) {
            OPENED.add(now);
        }
        int gone = FieldHolders.forgetInstances(ClosedWorldHolders::isOfClosedWorld);
        if (gone > 0) {
            LOGGER.debug("[Hotwire] {} objects of a closed world let go of with their added fields", gone);
        }
    }

    // 1.8.9 leaves the world that was left with these until the next one comes, where newer versions clear them.
    public static void letGoOfGamesOwn() {
        Minecraft game = Minecraft.getInstance();
        if (holdsLeftWorld(game.worldRenderer)) {
            game.worldRenderer.setWorld(null);
        }
        if (holdsLeftWorld(game.particleManager)) {
            game.particleManager.setWorld(null);
        }
        // Its chunks are made anew with the next world, as they are for the first.
        empty(game.worldRenderer, held -> {
            boolean left = held instanceof RenderChunkStorage && holdsLeftWorld(held);
            if (left) {
                ((RenderChunkStorage) held).releaseBuffers();
            }
            return left;
        });
        for (Object holder : List.of(game, game.gameRenderer, game.getEntityRenderDispatcher(),
                BlockEntityRenderDispatcher.INSTANCE)) {
            empty(holder, ClosedWorldHolders::isOfLeftWorld);
        }
    }

    private static boolean holdsLeftWorld(Object holder) {
        for (FieldSlots.Slot field : Fields.getReferenceFields(holder.getClass(), false)) {
            try {
                if (isOfLeftWorld(field.get(holder))) {
                    return true;
                }
            } catch (IllegalAccessException | RuntimeException e) {
                LOGGER.debug("[Hotwire] {} could not be asked for the world that was left", field, e);
            }
        }
        return false;
    }

    private static void empty(Object holder, Predicate<Object> which) {
        for (FieldSlots.Slot field : Fields.getReferenceFields(holder.getClass(), false)) {
            try {
                Object held = Modifier.isFinal(field.getModifiers()) ? null : field.get(holder);
                if (held != null && which.test(held)) {
                    field.set(holder, null);
                }
            } catch (IllegalAccessException | RuntimeException e) {
                LOGGER.debug("[Hotwire] {} keeps the world that was left", field, e);
            }
        }
    }

    public static boolean isOfLeftWorld(@Nullable Object made) {
        return switch (made) {
            case ClientWorld world -> world != Spellings.findWorld() && OPENED.contains(world);
            case ServerWorld world -> world.getServer().hasStopped();
            case Entity entity -> isOfLeftWorld(entity.world);
            case BlockEntity block -> isOfLeftWorld(block.getWorld());
            case WorldChunk chunk -> isOfLeftWorld(chunk.getWorld());
            case HitResult hit -> isOfLeftWorld(hit.entity);
            case null, default -> false;
        };
    }

    private static boolean isOfClosedWorld(Object made) {
        return switch (made) {
            case BlockEntity block -> block.getWorld() != null && OffWindowObjects.isOfClosedWorld(block.getWorld());
            case WorldChunk chunk -> OffWindowObjects.isOfClosedWorld(chunk.getWorld());
            default -> OffWindowObjects.isOfClosedWorld(made);
        };
    }
}
