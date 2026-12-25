package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.add.HiddenPacks;
import dev.moon.hotwire.fabric.registration.GameTasks;
import dev.moon.hotwire.fabric.registration.HoldWork;
import dev.moon.hotwire.fabric.registration.ModLifecycle;
import dev.moon.hotwire.fabric.registration.ModSounds;
import dev.moon.hotwire.fabric.registration.ModelReloadCheck;

public final class GameParts {
    private static final GameTasks TASKS = new GameTasks();
    private static final ModSounds SOUNDS = new ModSounds();
    private static final HiddenPacks PACKS = new HiddenPacks();
    private static final ModLifecycle LIFECYCLE = new ModLifecycle();
    private static final ModelReloadCheck MODEL_CHECK = new ModelReloadCheck();
    private static final HoldWork HOLD_WORK = new HoldWork();

    private GameParts() {
    }

    public static GameTasks getTasks() {
        return TASKS;
    }

    public static ModSounds getSounds() {
        return SOUNDS;
    }

    public static HiddenPacks getPacks() {
        return PACKS;
    }

    public static ModLifecycle getLifecycle() {
        return LIFECYCLE;
    }

    public static ModelReloadCheck getModelCheck() {
        return MODEL_CHECK;
    }

    public static HoldWork getHoldWork() {
        return HOLD_WORK;
    }
}
