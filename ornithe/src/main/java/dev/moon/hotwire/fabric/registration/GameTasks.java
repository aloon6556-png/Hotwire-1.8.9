package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.fabric.mixin.client.MinecraftAccessor;
import dev.moon.hotwire.fabric.mixin.server.MinecraftServerAccessor;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.jvm.ClassMemo;
import dev.moon.hotwire.redefine.FieldSlots;
import dev.moon.hotwire.registration.CollectionParts;
import dev.moon.hotwire.registration.Fields;
import dev.moon.hotwire.registration.GameRegistrations;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.registration.RegistrationJournal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import net.minecraft.client.Minecraft;
import net.minecraft.server.integrated.IntegratedServer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The tasks a mod queued on the game's two threads, which wait for its on once it is off. */
public final class GameTasks {
    private static final Logger LOGGER = LoggerFactory.getLogger(GameTasks.class);

    private record Removal(Queue<FutureTask<?>> queue, FutureTask<?> task) implements RegistrationJournal.Take {
        @Override
        public void restore() {
            synchronized (this.queue) {
                this.queue.add(this.task);
            }
        }

        @Override
        public String describe() {
            return "the task " + this.task.getClass().getName();
        }

        @Override
        public boolean isStale() {
            return findQueues().stream().noneMatch(queue -> queue == this.queue);
        }
    }

    private static final int WRAPPED_DEPTH = 6;

    private final Set<String> modsOff = new HashSet<>();
    private final Map<String, Integer> waiting = new HashMap<>();

    public synchronized void takeOut(Collection<String> mods) {
        this.modsOff.addAll(mods);
        this.drain(mods);
    }

    public synchronized void takeOutAgain(Collection<String> mods) {
        this.drain(mods.stream().filter(this.modsOff::contains).toList());
    }

    private static final Set<String> KOTLIN_WORK = Set.of("kotlin.Function", "kotlin.coroutines.Continuation",
            "kotlin.coroutines.CoroutineContext");
    private static final ClassMemo<Boolean> IS_WORK = new ClassMemo<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return type.isHidden() || FutureTask.class.isAssignableFrom(type) || hasWorkInterface(type);
        }
    };

    private static boolean hasWorkInterface(Class<?> type) {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            for (Class<?> one : at.getInterfaces()) {
                if (one.isAnnotationPresent(FunctionalInterface.class) || KOTLIN_WORK.contains(one.getName())
                        || hasWorkInterface(one)) {
                    return true;
                }
            }
        }
        return false;
    }

    // What was handed in sits inside a future, and inside an adapter where it was a Runnable.
    private @Nullable String findOwnerOf(Object task, int depth) {
        String mod = Owners.findModOrShipper(task.getClass());
        if (depth == 0 || (mod != null && this.modsOff.contains(mod)) || CollectionParts.isGameObject(task)) {
            return mod;
        }
        for (FieldSlots.Slot field : Fields.getReferenceFields(task.getClass(), false)) {
            Object captured;
            try {
                captured = field.get(task);
            } catch (IllegalAccessException | RuntimeException e) {
                continue;
            }
            String inner = captured == null || CollectionParts.isGameObject(captured)
                    || !(captured instanceof Callable<?> || IS_WORK.get(captured.getClass())) ? null
                    : this.findOwnerOf(captured, depth - 1);
            if (inner != null && this.modsOff.contains(inner)) {
                return inner;
            }
        }
        return mod;
    }

    private void drain(Collection<String> mods) {
        for (Queue<FutureTask<?>> queue : findQueues()) {
            synchronized (queue) {
                for (FutureTask<?> task : List.copyOf(queue)) {
                    String mod = this.findOwnerOf(task, WRAPPED_DEPTH);
                    if (mod != null && mods.contains(mod) && queue.remove(task)) {
                        GameRegistrations.getJournal().addTake(mod, new Removal(queue, task));
                        this.waiting.merge(mod, 1, Integer::sum);
                    }
                }
            }
        }
        mods.forEach(mod -> {
            int removed = this.waiting.getOrDefault(mod, 0);
            if (removed > 0) {
                LOGGER.info("[Hotwire] {} tasks {} had queued on the game's threads wait until its on", removed, mod);
            }
        });
    }

    public synchronized void onBack(Collection<String> mods) {
        this.modsOff.removeAll(mods);
        mods.forEach(this.waiting::remove);
    }

    private static List<Queue<FutureTask<?>>> findQueues() {
        List<Queue<FutureTask<?>>> queues = new ArrayList<>();
        Minecraft client = Minecraft.getInstance();
        queues.add(((MinecraftAccessor) client).hotwire$getTasks());
        IntegratedServer server = Spellings.findServer();
        if (server != null) {
            queues.add(((MinecraftServerAccessor) server).hotwire$getPendingEvents());
        }
        return queues;
    }
}
