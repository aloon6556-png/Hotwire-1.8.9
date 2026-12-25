package dev.moon.hotwire.fabric;

import dev.moon.hotwire.config.Hotkeys;
import dev.moon.hotwire.config.HotwireSettings;
import dev.moon.hotwire.engine.EngineApi;
import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.screen.HotwireScreen;
import dev.moon.hotwire.fabric.version.Keys;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OpenKey {
    private static final Logger LOGGER = LoggerFactory.getLogger(OpenKey.class);
    private static @Nullable KeyBinding key;

    private static volatile boolean openedSincePress;

    private static @Nullable KeyBinding storeKey;
    private static @Nullable Class<?> homeScreen;
    private static Runnable open = () -> { };
    private static Runnable openStore = () -> { };

    private static @Nullable Runnable waiting;

    private static @Nullable KeyBinding devKey;
    private static @Nullable KeyBinding devReloadKey;
    private static @Nullable KeyBinding devBackKey;
    private static @Nullable KeyBinding devFlipKey;
    private static @Nullable DevKeys devKeys;

    record DevKeys(Runnable open, Runnable reload, Runnable back, Runnable flip) {
    }

    private OpenKey() {
    }

    public static boolean isOpenKey(int keyCode) {
        KeyBinding bound = key;
        return bound != null && !isUnbound(bound) && bound.getKeyCode() == Keys.toOld(keyCode);
    }

    private static boolean isUnbound(KeyBinding binding) {
        return binding.getKeyCode() == Keyboard.KEY_NONE;
    }

    private static String nameKeyOf(KeyBinding binding) {
        return nameKey(binding.getKeyCode());
    }

    static String nameKey(int keyCode) {
        return GameOptions.getKeyName(keyCode);
    }

    static List<String> findUsesOf(int keyCode) {
        return findOn(keyCode, null);
    }

    private static List<String> findOthersOn(KeyBinding made) {
        return findOn(made.getKeyCode(), made);
    }

    @SuppressWarnings("ReferenceEquality")
    private static List<String> findOn(int keyCode, @Nullable KeyBinding except) {
        List<String> others = new ArrayList<>();
        for (KeyBinding other : Minecraft.getInstance().options.keyBindings) {
            if (other != except && !isUnbound(other) && other.getKeyCode() == keyCode) {
                others.add(I18n.translate(other.getName()));
            }
        }
        return others;
    }

    /** A key was pressed in a world with no screen open, and it may be one the player gave to a mod or a profile. */
    public static void pressHotkey(int keyCode) {
        HotwireEngine engine = HotwireClient.findEngine();
        if (engine == null || keyCode == Keyboard.KEY_NONE || Spellings.findWorld() == null
                || ModViews.openScreen() != null) {
            return;
        }
        Hotkeys.Target target = engine.getHotkeys().findFor(new Hotkeys.Press(Keys.toModern(keyCode),
                Keys.findModifiers(Screen.isShiftDown(), Screen.isControlDown(), Screen.isAltDown())));
        if (target != null) {
            ModViews.runSoon(() -> engine.pressHotkey(target));
        }
    }

    static void register(Runnable opener, Runnable storeOpener, @Nullable DevKeys dev) {
        int unbound = Keys.UNKNOWN;
        Map<String, Integer> defaults = new LinkedHashMap<>();
        defaults.put("key.hotwire.open", Keys.H);
        defaults.put("key.hotwire.store", unbound);
        if (dev != null) {
            defaults.put("key.hotwire.developer", Keys.F8);
            defaults.put("key.hotwire.dev_reload", unbound);
            defaults.put("key.hotwire.dev_back", unbound);
            defaults.put("key.hotwire.dev_flip", unbound);
        }
        List<KeyBinding> made = ModViews.registerKeys(defaults);
        if (dev != null) {
            devKey = made.get(2);
            devReloadKey = made.get(3);
            devBackKey = made.get(4);
            devFlipKey = made.get(5);
        }
        devKeys = dev;
        open = opener;
        openStore = storeOpener;
        key = made.get(0);
        storeKey = made.get(1);
    }

    static void tellConflicts(HotwireSettings settings) {
        KeyBinding made = key;
        if (made == null || settings.isKeyCardShown() || !settings.isKeyAlertOn()) {
            return;
        }
        List<String> others = findOthersOn(made);
        if (others.isEmpty()) {
            return;
        }
        settings.markKeyCardShown();
        String keyName = nameKeyOf(made);
        LOGGER.info("[Hotwire] {} opens Hotwire and {} too; said in a card", keyName, others);
        Notices.show(Notice.ofAsk(Lang.get("hotwire.key.taken", keyName),
                appendWayIn(Lang.get("hotwire.key.taken_by", keyName, joinPlainly(others)))).makeResting(10));
    }

    static void tellIfBlocked(HotwireSettings settings) {
        KeyBinding made = key;
        Screen shown = ModViews.openScreen();
        if (made == null || !settings.isKeyAlertOn() || shown == null || shown instanceof HotwireScreen) {
            return;
        }
        String keyName = nameKeyOf(made);
        String mod = Owners.findModOf(shown.getClass());
        String name = mod == null ? shown.getClass().getSimpleName() : findName(mod);
        LOGGER.info("[Hotwire] {} opens {}'s {} over Hotwire; said in a card", keyName, name,
                shown.getClass().getName());
        Notices.show(Notice.ofAsk(Lang.get("hotwire.key.taken", keyName),
                appendWayIn(Lang.get("hotwire.key.blocked_by", name, keyName))).makeResting(10));
    }

    private static String appendWayIn(String words) {
        String mod = EngineApi.findKeyCardsPlace();
        return mod == null ? words
                : words + (words.endsWith("。") ? "" : " ") + Lang.get("hotwire.key.also_from", findName(mod));
    }

    private static String findName(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(container -> container.getMetadata().getName())
                .orElse(mod);
    }

    private static String joinPlainly(List<String> names) {
        if (names.size() == 1) {
            return names.getFirst();
        }
        return String.join(", ", names.subList(0, names.size() - 1)) + " " + Lang.get("hotwire.key.and") + " "
                + names.getLast();
    }

    public static void pressAtScreen(Predicate<KeyBinding> pressed) {
        KeyBinding made = key;
        KeyBinding store = storeKey;
        Screen shown = ModViews.openScreen();
        if (made == null || store == null || Spellings.findWorld() != null || !(shown instanceof TitleScreen)) {
            return;
        }
        Runnable opening = pressed.test(store) ? openStore : pressed.test(made) ? HotwireClient::openFromScreen : null;
        if (opening != null) {
            waiting = opening;
            ModViews.runSoon(() -> onTyped(false));
        }
    }

    /** 1.8.9: OneClient's start screen is no TitleScreen, and hands on only the keys it has no use for itself. */
    public static void pressAtHome(Predicate<KeyBinding> pressed) {
        KeyBinding made = key;
        KeyBinding store = storeKey;
        Screen shown = ModViews.openScreen();
        if (made == null || store == null || Spellings.findWorld() != null || shown == null
                || shown instanceof TitleScreen || shown.getClass() != homeScreen) {
            return;
        }
        Runnable opening = pressed.test(store) ? openStore : pressed.test(made) ? HotwireClient::openFromScreen : null;
        if (opening != null) {
            ModViews.runSoon(opening);
        }
    }

    public static void pressInWorld(Predicate<KeyBinding> pressed) {
        KeyBinding made = key;
        KeyBinding store = storeKey;
        if (made == null || Spellings.findWorld() == null || ModViews.openScreen() != null) {
            return;
        }
        boolean opening = pressed.test(made);
        if (!opening && (store == null || !pressed.test(store))) {
            return;
        }
        openedSincePress = false;
        ModViews.runSoon(() -> ModViews.runSoon(() -> {
            if (ModViews.openScreen() == null) {
                onPressed();
            }
            if (opening && !openedSincePress && !(ModViews.openScreen() instanceof HotwireScreen)) {
                tellNotOpened(made);
            }
        }));
    }

    private static void tellNotOpened(KeyBinding made) {
        HotwireEngine engine = HotwireClient.findEngine();
        if (engine == null || !engine.getSettings().isKeyAlertOn()) {
            return;
        }
        List<String> others = findOthersOn(made);
        String keyName = nameKeyOf(made);
        LOGGER.info("[Hotwire] {} was pressed and Hotwire did not open; on the same key: {}", keyName, others);
        Notices.show(Notice.ofAsk(Lang.get("hotwire.key.taken", keyName), appendWayIn(others.isEmpty()
                ? Lang.get("hotwire.key.not_opened", keyName)
                : Lang.get("hotwire.key.not_opened_by", keyName, joinPlainly(others)))).makeResting(10));
    }

    public static boolean isWaiting() {
        return waiting != null;
    }

    public static void onTyped(boolean used) {
        Runnable opening = waiting;
        waiting = null;
        if (opening != null && !used) {
            opening.run();
        }
    }

    static void noteHome() {
        if (homeScreen == null) {
            Screen shown = ModViews.openScreen();
            homeScreen = shown == null ? null : shown.getClass();
        }
    }

    public static void onPressed() {
        KeyBinding made = key;
        if (made != null && made.consumeClick()) {
            openedSincePress = true;
            open.run();
        }
        KeyBinding store = storeKey;
        if (store != null && store.consumeClick()) {
            openStore.run();
        }
        DevKeys dev = devKeys;
        if (dev != null) {
            runIfPressed(devKey, dev.open());
            runIfPressed(devReloadKey, dev.reload());
            runIfPressed(devBackKey, dev.back());
            runIfPressed(devFlipKey, dev.flip());
        }
    }

    public static String describeFlipKey() {
        KeyBinding flip = devFlipKey;
        return flip == null || isUnbound(flip) ? "" : nameKeyOf(flip);
    }

    public static void setFlipKey(int code) {
        KeyBinding flip = devFlipKey;
        if (flip == null) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        Spellings.execute(() -> {
            ModViews.setKey(flip, code);
            KeyBinding.resetMapping();
            game.options.save();
        });
    }

    private static void runIfPressed(@Nullable KeyBinding mapping, Runnable action) {
        if (mapping != null && mapping.consumeClick()) {
            action.run();
        }
    }
}
