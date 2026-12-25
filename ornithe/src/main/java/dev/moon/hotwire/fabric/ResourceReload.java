package dev.moon.hotwire.fabric;

import dev.moon.hotwire.add.LoaderModList;
import dev.moon.hotwire.concurrent.Steps;
import dev.moon.hotwire.engine.CrashGuard;
import dev.moon.hotwire.fabric.mixin.client.texture.TextureManagerAccessor;
import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.fabric.registration.ModelReloadCheck;
import dev.moon.hotwire.fabric.screen.GuiCanvas;
import dev.moon.hotwire.fabric.screen.HoldFrame;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.redefine.MissedDressings;
import dev.moon.hotwire.redefine.Tripwire;
import dev.moon.hotwire.registration.ClassAges;
import dev.moon.hotwire.report.FreezeDump;
import dev.moon.hotwire.ui.Lang;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.model.block.BakedModel;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.Texture;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.client.resource.language.LanguageManager;
import net.minecraft.client.resource.language.Locale;
import net.minecraft.client.resource.model.ModelManager;
import net.minecraft.client.sound.SoundPool;
import net.minecraft.client.sound.instance.SoundInstance;
import net.minecraft.resource.Identifier;
import net.ornithemc.osl.resource.loader.impl.resource.manager.FallbackResourceManager;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Makes again what of the game's resources a switch changed. 1.8.9 reloads on its game thread, with nothing drawn
 * meanwhile, so a whole reload is left for what only it makes, and the rest is made again piece by piece.
 */
public final class ResourceReload {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResourceReload.class);
    static final Duration WAIT = Duration.ofMinutes(2);

    // Counts the switches, so that a whole reload one of them asked for is not taken for the next one's.
    private static volatile int era;
    private static volatile int reloadedIn = -1;

    private static volatile List<Throwable> failedTwice = List.of();
    private static volatile @Nullable Throwable firstFailure;

    private static volatile boolean making;

    private static volatile boolean leavingReload;
    private static volatile @Nullable Runnable waitingReload;

    private static volatile List<String> comingOn = List.of();

    private static volatile List<String> awaitingAssets = List.of();

    private static final AtomicInteger DUE = new AtomicInteger();
    private static final List<Runnable> AFTER = new CopyOnWriteArrayList<>();

    private static final List<Class<?>> SHORT_LIVED = List.of(Screen.class, Particle.class, SoundInstance.class);

    // What a reload makes anew each time. The renderers of entities are not among them: 1.8.9 makes them once.
    private static final List<Class<?>> RELOADED = List.of(FallbackResourceManager.class, SoundPool.class,
            BakedModel.class, TextureAtlasSprite.class);
    private static final List<Class<?>> RESOURCES = List.of(Texture.class, ModelManager.class);
    private static final List<Class<?>> LANGUAGE = List.of(LanguageManager.class, Locale.class);

    private ResourceReload() {
    }

    static @Nullable String describePaused(Collection<String> newlyBuilt, Collection<String> reloadFor) {
        return !reloadFor.isEmpty() || hasAny(findLoaded(newlyBuilt), RELOADED)
                ? Lang.get("hotwire.progress.reloading_models") : null;
    }

    static void closeWorldRenderer(Collection<String> newlyBuilt) {
        if (WorldRendererReset.holdsAny(findLoaded(newlyBuilt))) {
            GameHold.onGameAndWait(WorldRendererReset::close);
        }
    }

    static void rebuildRenderers(Collection<String> newlyBuilt, Collection<String> rebuilt,
            Collection<String> reloadFor) {
        List<Class<?>> types = findLoaded(newlyBuilt);
        boolean reload = !reloadFor.isEmpty() || hasAny(types, RELOADED);
        boolean screens = hasAny(types, List.of(Screen.class));
        boolean particles = hasAny(types, List.of(Particle.class));
        boolean sounds = hasAny(types, List.of(SoundInstance.class));
        boolean language = hasAny(findLoaded(rebuilt), LANGUAGE);
        boolean world = WorldRendererReset.isClosed() || WorldRendererReset.holdsAny(types);
        boolean unit = rebuilt.contains(GlStateManager.class.getName().replace('.', '/'));
        if (!screens && !particles && !sounds && !language && !reload && !world && !unit) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        try {
            GameHold.onGameBeforeNextFrame(() -> Steps.runEach(() -> {
                if (unit) {
                    GlStateManager.activeTexture(GLX.GL_TEXTURE0);
                }
            }, () -> {
                if (world) {
                    WorldRendererReset.run();
                    HoldFrame.drawIfDue();
                }
            }, () -> {
                if (reload && reloadedIn != era) {
                    reloadWhole(reloadFor.isEmpty() ? "the switch changed how what a reload makes is built"
                            : "the switch needs what a reload makes: " + reloadFor, era);
                }
            }, () -> {
                if (particles) {
                    game.particleManager.setWorld(Spellings.findWorld());
                }
            }, () -> {
                if (sounds) {
                    game.getSoundManager().stop();
                }
            }, () -> {
                if (language) {
                    game.getLanguageManager().reload(game.getResourceManager());
                }
            }, () -> {
                if (screens) {
                    ModViews.reopenScreen();
                }
            }), game).get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
            List<String> made = new ArrayList<>();
            if (world) {
                made.add("the world's renderer");
            }
            if (screens) {
                made.add("screens");
            }
            if (particles) {
                made.add("particles");
            }
            if (sounds) {
                made.add("sounds");
            }
            if (language) {
                made.add("language tables");
            }
            if (reload) {
                made.add("resources");
            }
            LOGGER.info("[Hotwire] the switch changed how {} are built; they were made again before the next frame",
                    String.join(", ", made));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            LOGGER.warn("[Hotwire] part of what the switch makes again could not be; F3+T makes the resources", e);
        }
    }

    /** Before the first frame after the hold: the renderers a mod had out are made once, at the start of the game. */
    static void reloadForRenderers(String why) {
        refreshAfterHold(why, AssetNeeds.NOTHING.withWhole(), () -> { });
    }

    /**
     * Counts from the moment it is asked for, so whoever waits for a reload waits for this one.
     *
     * @param listeners runs those a whole reload would have run, if it was none
     */
    public static void refreshAfterHold(String why, AssetNeeds needs, Runnable listeners) {
        int asked = era;
        DUE.incrementAndGet();
        GameParts.getHoldWork().runNextAtFrameEdge(() -> {
            try {
                if (reloadedIn != asked) {
                    refresh(why, needs, asked);
                }
                if (reloadedIn != asked) {
                    listeners.run();
                }
            } finally {
                if (DUE.decrementAndGet() == 0) {
                    runAfter();
                }
            }
        });
    }

    private static void runAfter() {
        List<Runnable> waiting = List.copyOf(AFTER);
        AFTER.removeAll(waiting);
        waiting.forEach(Runnable::run);
    }

    /** Runs once no reload is due: at once if none is. */
    public static void runAfterReload(Runnable then) {
        if (DUE.get() == 0) {
            then.run();
            return;
        }
        AFTER.add(then);
        // The last one may have run between the look and the entry.
        if (DUE.get() == 0 && AFTER.remove(then)) {
            then.run();
        }
    }

    public static boolean isBusy() {
        return DUE.get() > 0;
    }

    /** Makes the given parts again, on the game thread, from the packs of the mods as they are listed now. */
    public static void refresh(String why, AssetNeeds needs) {
        refresh(why, needs, era);
    }

    private static void refresh(String why, AssetNeeds needs, int asked) {
        dropMissing();
        if (needs.whole()) {
            reloadWhole(why, asked);
            return;
        }
        long began = System.nanoTime();
        GameParts.getPacks().repack();
        if (needs.isNothing()) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        Steps.runEach(() -> {
            if (needs.words()) {
                game.getLanguageManager().reload(game.getResourceManager());
                PackWords.forget();
                ModViews.renewWords();
            }
        }, () -> {
            if (needs.sounds()) {
                game.getSoundManager().reload(game.getResourceManager());
            }
        }, () -> loadTexturesAgain(game, needs.textures()));
        LOGGER.info("[Hotwire] {}: {} were made again in {} ms", why, needs.describe(),
                (System.nanoTime() - began) / 1_000_000);
    }

    // Those the game holds already; the others are read when they are first drawn.
    private static void loadTexturesAgain(Minecraft game, Collection<String> files) {
        Map<Identifier, Texture> held = findTextures(game);
        for (String file : files) {
            int slash = file.indexOf('/');
            Identifier id = new Identifier(file.substring(0, slash), file.substring(slash + 1));
            Texture texture = held.get(id);
            if (texture != null) {
                game.getTextureManager().register(id, texture);
            }
        }
    }

    // The game puts its missing texture in the place of one it could not read, and never asks for that one again.
    @SuppressWarnings("ReferenceEquality")
    private static void dropMissing() {
        findTextures(Minecraft.getInstance()).values().removeIf(texture -> texture == TextureUtil.MISSING_TEXTURE);
    }

    private static Map<Identifier, Texture> findTextures(Minecraft game) {
        return (Object) game.getTextureManager() instanceof TextureManagerAccessor textures
                ? textures.hotwire$getTextures() : new HashMap<>();
    }

    /** The game's own whole reload. It stands still for it, as it does for F3+T. */
    private static void reloadWhole(String why, int asked) {
        Minecraft game = Minecraft.getInstance();
        waitingReload = null;

        // The mods that come on make their part in this reload, so their code runs in it.
        Tripwire.release(comingOn);
        comingOn.forEach(LoaderModList::show);

        LOGGER.info("[Hotwire] {}; the game reloads its resources", why);
        long began = System.nanoTime();
        firstFailure = null;
        PackChoices.note(game.options);
        try {
            game.reloadResources();
        } catch (RuntimeException | LinkageError e) {
            Throwable first = firstFailure;
            failedTwice = first == null ? List.of(e) : List.of(first, e);
            LOGGER.error("[Hotwire] the resource reload failed again without the player's packs", e);
        } finally {
            reloadedIn = asked;
            PackChoices.putBack(game.options);
        }
        ModViews.renewWords();
        LOGGER.info("[Hotwire] the resources were reloaded in {} ms", (System.nanoTime() - began) / 1_000_000);
    }

    /** Around the game's own reload, whoever asked for it. */
    public static void runReload(Runnable reload) {
        MissedDressings.onReloadBegun();
        ClassAges.onReloadBegun();
        making = true;
        try {
            GameParts.getPacks().bringUpToDate();
            reload.run();
        } finally {
            making = false;
            ClassAges.onReloadEnded();
            PackWords.forget();
            GuiCanvas.onReloaded();
        }
    }

    static boolean isMakingHere() {
        return making && Minecraft.getInstance().isOnSameThread();
    }

    /** The game answers the first throw of a reload with one more, without the packs the player chose. */
    public static void onFailed(Throwable thrown) {
        firstFailure = thrown;
    }

    public static List<Throwable> takeFailedTwice() {
        List<Throwable> failed = failedTwice;
        failedTwice = List.of();
        return failed;
    }

    public static void leaveReloadToNext(boolean leaves) {
        leavingReload = leaves;
    }

    public static void runWaitingReload() {
        Runnable waiting = waitingReload;
        waitingReload = null;
        if (waiting != null) {
            runBeforeFrame(waiting);
        }
    }

    public static void forgetPausedReload() {
        FreezeDump.onSwitchEnded();
        era++;
        GameParts.getModelCheck().forgetPause();
    }

    static void onComingOn(List<String> mods) {
        comingOn = List.copyOf(mods);
    }

    static void onGoingOff(List<String> mods) {
        GameParts.getModelCheck().noteAtPause(mods);
    }

    static void restoreTrimmed(Collection<String> mods) {
        AssetNeeds needs = GameParts.getPacks().findNeeds(mods);
        if (!needs.isNothing()) {
            refreshAfterHold(mods + " come back on with their assets", needs, () -> { });
        }
    }

    public static void awaitIdle() {
        if (isBusy() && !Minecraft.getInstance().isOnSameThread() && !GameHold.isUnbudgeted()) {
            GameHold.onGameAndWait(() -> { });
        }
    }

    static void reloadResources(Collection<String> newlyBuilt, Collection<String> mods, boolean off) {
        ModelReloadCheck owners = GameParts.getModelCheck();
        if (off) {
            owners.rememberAtPause(mods);
        }
        boolean modelsAtOn = !off && owners.bakeAtOn(mods);
        int asked = era;
        if (reloadedIn == asked) {
            return;
        }
        List<Class<?>> resources = findLoaded(newlyBuilt).stream()
                .filter(type -> hasAny(List.of(type), RESOURCES)).toList();
        boolean models = off ? owners.hasModelsOf(mods) : modelsAtOn;
        boolean whole = models || !resources.isEmpty();
        AssetNeeds needs = off ? GameParts.getPacks().findNeeds(mods) : AssetNeeds.NOTHING;
        if (whole) {
            needs = needs.withWhole();
        }
        if (needs.isNothing()) {
            return;
        }
        String why = !resources.isEmpty() ? "the switch changed how "
                + resources.stream().map(Class::getSimpleName).toList() + " are built"
                : models ? off ? "the game's baked models held " + mods + "'s" : mods + " bake their models in again"
                : mods + " leave with their assets";
        AssetNeeds left = needs;
        Runnable refresh = () -> refresh(why, left, asked);
        if (off && leavingReload) {
            waitingReload = refresh;
            LOGGER.info("[Hotwire] the off's resource reload is left to the switch that follows it");
            return;
        }
        runBeforeFrame(refresh);
    }

    private static void runBeforeFrame(Runnable work) {
        try {
            GameHold.onGameBeforeNextFrame(work, Minecraft.getInstance()).get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            LOGGER.warn("[Hotwire] the resources could not be made again; F3+T makes them", e.getCause());
        } catch (TimeoutException e) {
            LOGGER.warn("[Hotwire] the resources were not made again in {} s; F3+T makes them", WAIT.toSeconds(), e);
        }
    }

    static boolean isRebuiltWhilePaused(Class<?> type) {
        return hasAny(List.of(type), SHORT_LIVED) || hasAny(List.of(type), RELOADED);
    }

    private static List<Class<?>> findLoaded(Collection<String> names) {
        ClassLoader game = ResourceReload.class.getClassLoader();
        List<Class<?>> types = new ArrayList<>();
        for (String name : names) {
            try {
                types.add(Class.forName(name.replace('/', '.'), false, game));
            } catch (ClassNotFoundException | LinkageError e) {
                // Not one the game has, so none of its objects are of it.
            }
        }
        return types;
    }

    private static boolean hasAny(List<Class<?>> types, List<Class<?>> roots) {
        return types.stream().anyMatch(type -> roots.stream().anyMatch(root -> root.isAssignableFrom(type)));
    }

    public static void awaitAssets(List<String> mods) {
        awaitingAssets = List.copyOf(mods);
        CrashGuard.awaitAssets(awaitingAssets);
    }

    @SuppressWarnings("ReferenceEquality")
    public static void endAssetWait() {
        List<String> ending = awaitingAssets;
        forgetPausedReload();
        runAfterReload(() -> {
            if (awaitingAssets == ending) {
                awaitingAssets = List.of();
            }
            CrashGuard.onWaitEnded(ending, awaitingAssets);
        });
    }
}
