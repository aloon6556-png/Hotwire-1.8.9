package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.api.HotwireApi;
import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.HotwireClient;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.RemovalPlan;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * "Delete" for the picked mods on OneConfig's page for Hotwire, drawn with OneConfig's own button and window. Its
 * classes are asked for by name, as OneConfig is not always there.
 */
public final class OneConfigDelete {
    private static final Logger LOGGER = LoggerFactory.getLogger(OneConfigDelete.class);
    private static final String COMPONENTS = "org.polyfrost.design.ui.components.";
    private static final String NOTIFICATIONS = "org.polyfrost.oneconfig.api.notifications.v1.Notification";
    private static final String BRIDGE = "org.polyfrost.oneconfig.internal.ui.api.HotwireBridge";

    // The window does not scroll.
    private static final int MOST_NAMES = 12;

    // Compose tells the parts of a page apart by such numbers.
    private static final int WHOLE = 0x48570001;
    private static final int BUTTON = 0x48570002;
    private static final int QUESTION = 0x48570003;

    // Bits of the arguments that Kotlin fills in: all but text, click and style, or all but the first five and danger.
    private static final int BUTTON_DEFAULTS = 0x7FFFF & ~0b1011;
    private static final int QUESTION_DEFAULTS = 0b110_1110_0000;

    private static boolean broken;
    private static @Nullable Parts parts;
    private static @Nullable Drawn drawn;

    private OneConfigDelete() {
    }

    private record Parts(Method startGroup, Method endGroup, Method remembered, Method remember, Object empty,
            Method makeState, Method getState, Method setState, Method button, Object danger, Method question,
            Method getId, Class<?> observer) {
        static Parts find(Object mod) throws ReflectiveOperationException {
            ClassLoader loader = mod.getClass().getClassLoader();
            Class<?> composer = Class.forName("androidx.compose.runtime.Composer", true, loader);
            Object companion = composer.getField("Companion").get(null);
            Class<?> state = Class.forName("androidx.compose.runtime.MutableState", true, loader);
            Class<?> style = Class.forName(COMPONENTS + "ControlStyle", true, loader);
            return new Parts(composer.getMethod("startReplaceGroup", int.class), composer.getMethod("endReplaceGroup"),
                    composer.getMethod("rememberedValue"), composer.getMethod("updateRememberedValue", Object.class),
                    companion.getClass().getMethod("getEmpty").invoke(companion),
                    findMethod(loader, "androidx.compose.runtime.SnapshotStateKt", "mutableStateOf$default", 4,
                            Object.class),
                    state.getMethod("getValue"), state.getMethod("setValue", Object.class),
                    findMethod(loader, COMPONENTS + "TextButtonKt", "TextButton-ReN1IOk", 23, String.class,
                            Function0.class), style.getField("Danger").get(null),
                    findMethod(loader, COMPONENTS + "DialogKt", "ConfirmDialog", 15, String.class),
                    mod.getClass().getMethod("getId"),
                    Class.forName("androidx.compose.runtime.RememberObserver", true, loader));
        }

        private static Method findMethod(ClassLoader loader, String type, String name, int count, Class<?>... first)
                throws ReflectiveOperationException {
            return Arrays.stream(Class.forName(type, true, loader).getMethods())
                    .filter(method -> method.getName().equals(name) && method.getParameterCount() == count
                            && Arrays.equals(Arrays.copyOf(method.getParameterTypes(), first.length), first))
                    .findFirst().orElseThrow(() -> new NoSuchMethodException(type + "." + name));
        }
    }

    /** The bar that is being drawn, between its row of buttons and the question over it. */
    private record Drawn(Parts ui, HotwireEngine engine, List<String> ids, Object asked,
            Function1<Object, Object> deselect) {
    }

    /** The question whether to delete, while it is open. */
    public static void ask(Object composer) {
        Drawn bar = drawn;
        drawn = null;
        if (bar == null) {
            return;
        }
        try {
            drawQuestion(bar, composer);
        } catch (InvocationTargetException e) {
            throw sneak(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OneConfig's window cannot be drawn", e);
        }
    }

    public static void show(List<?> picked, Function1<Object, Object> deselect, Object composer) {
        drawn = null;
        HotwireEngine engine = HotwireClient.findEngine();
        if (broken || picked.isEmpty() || engine == null) {
            return;
        }
        try {
            if (parts == null) {
                parts = Parts.find(Objects.requireNonNull(picked.getFirst()));
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            broken = true;
            LOGGER.warn("[Hotwire] OneConfig's page for Hotwire has changed, so there is no Delete on it", e);
            return;
        }
        try {
            draw(parts, engine, picked, deselect, composer);
        } catch (InvocationTargetException e) {
            // A page that Compose gives up on, or that fails, has to end the way it does without this button.
            throw sneak(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OneConfig's button cannot be drawn", e);
        }
    }

    private static void draw(Parts ui, HotwireEngine engine, List<?> picked, Function1<Object, Object> deselect,
            Object composer) throws ReflectiveOperationException {
        List<String> ids = new ArrayList<>();
        for (Object mod : picked) {
            ids.add((String) ui.getId().invoke(mod));
        }
        List<String> removable = ids.stream().filter(engine::canRemove).toList();

        ui.startGroup().invoke(composer, WHOLE);
        Object state = ui.remembered().invoke(composer);
        if (state == ui.empty()) {
            state = ui.makeState().invoke(null, null, null, 2, null);
            ui.remember().invoke(composer, state);
        }
        Object asked = state;
        OneConfigTiles.setPicked(asked, ids);
        if (ui.remembered().invoke(composer) == ui.empty()) {
            ui.remember().invoke(composer, makeWatch(ui, asked));
        }
        if (!removable.isEmpty()) {
            ui.startGroup().invoke(composer, BUTTON);
            Function0<Unit> ask = () -> {
                RemovalPlan plan = findPlan(engine, removable);
                if (plan != null) {
                    set(ui, asked, plan);
                }
                return Unit.INSTANCE;
            };
            ui.button().invoke(null, Lang.get("hotwire.delete.count", removable.size()), ask, null, ui.danger(), null,
                    false, false, null, null, null, null, null, false, null, false, null, null, false, 0L, composer, 0,
                    0, BUTTON_DEFAULTS);
            ui.endGroup().invoke(composer);
        }
        ui.endGroup().invoke(composer);
        drawn = new Drawn(ui, engine, ids, asked, deselect);
    }

    /** What Compose tells when the bar goes away: only the bar is drawn again when other mods are picked. */
    private static Object makeWatch(Parts ui, Object bar) {
        return Proxy.newProxyInstance(ui.observer().getClassLoader(), new Class<?>[] {ui.observer()},
                (watch, method, values) -> switch (method.getName()) {
                    case "onForgotten", "onAbandoned" -> {
                        OneConfigTiles.forgetPicked(bar);
                        yield null;
                    }
                    case "equals" -> watch == values[0];
                    case "hashCode" -> System.identityHashCode(watch);
                    case "toString" -> "Hotwire's watch of the picked mods";
                    default -> null;
                });
    }

    private static void drawQuestion(Drawn bar, Object composer) throws ReflectiveOperationException {
        Parts ui = bar.ui();
        ui.startGroup().invoke(composer, QUESTION);
        if (ui.getState().invoke(bar.asked()) instanceof RemovalPlan plan) {
            Function0<Unit> close = () -> {
                set(ui, bar.asked(), null);
                return Unit.INSTANCE;
            };
            Function0<Unit> delete = () -> {
                set(ui, bar.asked(), null);
                bar.deselect().invoke(new HashSet<>(bar.ids()));
                bar.engine().removeMods(plan.asked(), OneConfigDelete::tell);
                return Unit.INSTANCE;
            };
            ui.question().invoke(null, findTitle(bar.engine(), plan), describe(bar.engine(), plan), findConfirm(plan),
                    delete, close, null, null, null, true, null, false, composer, 0, 0, QUESTION_DEFAULTS);
        }
        ui.endGroup().invoke(composer);
    }

    private static @Nullable RemovalPlan findPlan(HotwireEngine engine, List<String> ids) {
        if (HotwireApi.getInstance().getProgress().running()) {
            tell(Lang.get("hotwire.screen.still_switching"), true);
            return null;
        }
        RemovalPlan plan = engine.planRemoval(ids);
        if (!plan.refusal().isEmpty()) {
            tell(plan.refusal(), true);
            return null;
        }
        return plan.asked().isEmpty() ? null : plan;
    }

    private static String findTitle(HotwireEngine engine, RemovalPlan plan) {
        return plan.asked().size() == 1 ? Lang.get("hotwire.delete.title", engine.nameOfMod(plan.asked().getFirst()))
                : Lang.get("hotwire.delete.title_many", plan.asked().size());
    }

    private static String findConfirm(RemovalPlan plan) {
        int count = plan.findAll().size();
        return count == 1 ? Lang.get("hotwire.row.delete") : Lang.get("hotwire.delete.confirm_many", count);
    }

    private static String describe(HotwireEngine engine, RemovalPlan plan) {
        int count = plan.findAll().size();
        List<String> said = new ArrayList<>();
        if (plan.asked().size() > 1) {
            // A search hides picked mods but keeps them picked.
            said.add(joinNames(engine, plan.asked()));
        }
        said.add(Lang.get(count == 1 ? "hotwire.delete.body" : "hotwire.remove.body_many",
                Lang.get(System.getProperty("os.name", "").startsWith("Windows") ? "hotwire.delete.bin"
                        : "hotwire.delete.trash")) + ".");
        if (!plan.needing().isEmpty()) {
            said.add(Lang.get(plan.asked().size() == 1 ? "hotwire.remove.needing" : "hotwire.remove.needing_many")
                    + " " + joinNames(engine, plan.needing()));
        }
        if (!plan.atClose().isEmpty()) {
            said.add(count == 1 ? Lang.get("hotwire.remove.later") : Lang.get("hotwire.remove.later_some",
                    joinNames(engine, plan.findAll().stream().filter(plan.atClose()::contains).toList())));
        }
        return String.join("\n\n", said);
    }

    private static String joinNames(HotwireEngine engine, List<String> ids) {
        String names = ids.stream().limit(MOST_NAMES).map(engine::nameOfMod).collect(Collectors.joining(", "));
        return ids.size() <= MOST_NAMES ? names : Lang.get("hotwire.delete.and_more", names, ids.size() - MOST_NAMES);
    }

    private static void set(Parts ui, Object state, @Nullable Object value) {
        try {
            ui.setState().invoke(state, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Compose's state cannot be set", e);
        }
    }

    // The page lists the mods anew only when it is told to.
    private static void tell(String text, boolean bad) {
        LOGGER.info("[Hotwire] told the player: {}", text);
        try {
            Object companion = Class.forName(BRIDGE).getField("Companion").get(null);
            companion.getClass().getMethod("invalidate").invoke(companion);
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("[Hotwire] OneConfig's page could not be told to list the mods anew", e);
        }
        try {
            // Not by getMethod: that looks at every method, and one of them names a class OneClient does not have.
            MethodHandles.publicLookup().findStatic(Class.forName(NOTIFICATIONS + "s"), bad ? "error" : "success",
                    MethodType.methodType(Class.forName(NOTIFICATIONS), String.class, String.class))
                    .invokeWithArguments("Hotwire", text);
        } catch (Throwable e) {
            LOGGER.warn("[Hotwire] OneConfig could not show a message", e);
            HotwireEngine engine = HotwireClient.findEngine();
            if (engine != null) {
                engine.showMessage(text, bad);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneak(Throwable thrown) throws T {
        throw (T) thrown;
    }
}
