package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.HotwireClient;
import dev.moon.hotwire.fabric.ModViews;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.gui.screen.Screen;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hotwire's tools as pages of OneConfig's menu. OneConfig knows its pages by routes, which cannot be added to, so a
 * tool takes the place of the page for adding mods for as long as it was the one asked for: that gives it the menu's
 * header, its way back and its history.
 */
public final class OneConfigTools {
    private static final Logger LOGGER = LoggerFactory.getLogger(OneConfigTools.class);

    enum Tool { FIND, FPS, UPDATES }

    /** What a tool draws and does. Everything runs on the game's thread, which is also the one Compose draws on. */
    interface Page {
        String getTitle();

        /** Begins anew, as the player asked for it. */
        void open(HotwireEngine engine);

        void draw(OneConfigKit kit, HotwireEngine engine, Object composer) throws ReflectiveOperationException;

        /** Follows what goes on, also while something else is shown. */
        void tick(HotwireEngine engine, boolean shown);

        /** Whether the player has to see it as soon as the menu opens again. */
        boolean isDue(HotwireEngine engine);

        /** The same in Hotwire's own menu, for when OneConfig does not show it. */
        void openElsewhere(HotwireEngine engine);
    }

    // Compose tells the parts of a page apart by such numbers.
    private static final int WHOLE = 0x48570020;

    // In ticks: when a page counts as not coming, and when a menu that opened is on its first page.
    private static final int GONE_AFTER = 40;
    private static final int SETTLED_AFTER = 3;

    private static final OneConfigFind FIND = new OneConfigFind();
    private static final OneConfigFps FPS = new OneConfigFps();
    private static final OneConfigUpdates UPDATES = new OneConfigUpdates();
    private static final Map<Tool, Page> PAGES = new EnumMap<>(Map.of(Tool.FIND, FIND, Tool.FPS, FPS, Tool.UPDATES,
            UPDATES));

    private static boolean broken;
    private static @Nullable OneConfigKit kit;
    private static @Nullable Menu menu;
    private static @Nullable Object version;
    private static int versions;

    private static @Nullable Tool asked;
    private static @Nullable Tool coming;
    private static int awaited;
    private static int openFor;

    /** What of OneConfig leads to a page. */
    private record Menu(Object addPage, Object navigation, Method navigate, Method route, MethodHandle open,
            MethodHandle isScreen) {
        static Menu find(OneConfigKit kit, Object composer) throws ReflectiveOperationException {
            Class<?> navigation = kit.find(OneConfigKit.PAGES + "shell.ShellNavigation");
            Class<?> screens = kit.find("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            return new Menu(kit.find(OneConfigKit.PAGES + "navigation.graph.HotwireAddRoute").getField("INSTANCE")
                    .get(null), kit.findNavigation(composer),
                    navigation.getMethod("navigate", Object.class, boolean.class, boolean.class),
                    navigation.getMethod("getCurrentRoute"),
                    lookup.findStatic(screens, "open", MethodType.methodType(void.class, Object.class)),
                    lookup.findStatic(screens, "isOneConfigScreen", MethodType.methodType(boolean.class,
                            Object.class)));
        }
    }

    private OneConfigTools() {
    }

    static OneConfigFind getFind() {
        return FIND;
    }

    static OneConfigFps getFps() {
        return FPS;
    }

    static OneConfigUpdates getUpdates() {
        return UPDATES;
    }

    /** OneConfig's parts, or null where it has changed too much to draw with them. */
    static @Nullable OneConfigKit findKit(Object composer) {
        if (kit != null || broken) {
            return kit;
        }
        try {
            OneConfigKit found = new OneConfigKit(composer.getClass().getClassLoader());
            menu = Menu.find(found, composer);
            UPDATES.find(found);
            version = found.makeState(0);
            kit = found;
        } catch (ReflectiveOperationException | LinkageError e) {
            broken = true;
            LOGGER.warn("[Hotwire] OneConfig's menu has changed, so Hotwire's tools are not in it", e);
        }
        return kit;
    }

    /** Has the page that is shown drawn again. */
    static void redraw() {
        if (kit != null && version != null) {
            versions++;
            kit.set(version, versions);
        }
    }

    /** Draws the tool that was asked for in place of the page for adding mods, or says that none was. */
    public static boolean draw(Object composer) {
        HotwireEngine engine = HotwireClient.findEngine();
        OneConfigKit ui = findKit(composer);
        if (ui == null || version == null || engine == null) {
            return false;
        }
        // Read first: it is what has this page drawn again, also once another one was asked for.
        ui.get(version);
        Tool tool = asked;
        if (tool == null) {
            return false;
        }
        coming = null;
        awaited = 0;
        OneConfigKit.run((scope, inner) -> ui.group(inner, WHOLE + tool.ordinal(),
                (any, same) -> PAGES.get(tool).draw(ui, engine, same)), composer, composer);
        return true;
    }

    /** The title of the page for adding mods, which is the one of the tool in its place. */
    public static String findTitle(String usual) {
        Tool tool = asked;
        return tool == null ? usual : PAGES.get(tool).getTitle();
    }

    /** OneConfig goes to a page: the one for adding mods is itself again unless a tool was just asked for. */
    public static void onNavigate(Object route) {
        if (menu != null && route.equals(menu.addPage())) {
            asked = coming;
            coming = null;
            redraw();
        }
    }

    /** Opens a tool from a page of the menu. */
    static void openFromPage(Tool tool, HotwireEngine engine) {
        Menu to = menu;
        if (to == null) {
            PAGES.get(tool).openElsewhere(engine);
            return;
        }
        begin(tool, engine);
        try {
            to.navigate().invoke(to.navigation(), to.addPage(), false, false);
        } catch (InvocationTargetException e) {
            throw OneConfigKit.sneak(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OneConfig's page cannot be opened", e);
        }
    }

    /** Opens the menu on a tool, and says whether it could. */
    @SuppressWarnings("checkstyle:IllegalCatch")
    static boolean open(Tool tool, HotwireEngine engine) {
        Menu to = menu;
        if (to == null) {
            return false;
        }
        begin(tool, engine);
        try {
            to.open().invokeWithArguments(to.addPage());
            return true;
        } catch (Throwable e) {
            LOGGER.warn("[Hotwire] OneConfig's menu did not open", e);
            forget();
            return false;
        }
    }

    private static void begin(Tool tool, HotwireEngine engine) {
        PAGES.get(tool).open(engine);
        asked = tool;
        coming = tool;
        awaited = GONE_AFTER;
        redraw();
    }

    private static void forget() {
        asked = null;
        coming = null;
        awaited = 0;
    }

    @SuppressWarnings("checkstyle:IllegalCatch")
    private static boolean isMenuShown() {
        Screen screen = ModViews.openScreen();
        Menu to = menu;
        if (screen == null || to == null) {
            return false;
        }
        try {
            return (boolean) to.isScreen().invokeWithArguments(screen);
        } catch (Throwable e) {
            LOGGER.debug("[Hotwire] OneConfig does not say whether its menu is open", e);
            return false;
        }
    }

    private static boolean isAddPageShown() {
        Menu to = menu;
        try {
            return to != null && to.addPage().equals(to.route().invoke(to.navigation()));
        } catch (ReflectiveOperationException e) {
            LOGGER.debug("[Hotwire] OneConfig does not say which page is open", e);
            return false;
        }
    }

    /** The game went on by a tick. */
    public static void tick() {
        HotwireEngine engine = kit == null ? null : HotwireClient.findEngine();
        if (engine == null) {
            return;
        }
        boolean open = isMenuShown();
        openFor = open ? openFor + 1 : 0;
        if (awaited > 0 && --awaited == 0 && asked != null) {
            Page page = PAGES.get(asked);
            LOGGER.warn("[Hotwire] OneConfig did not show Hotwire's page {}, so Hotwire's own menu does", asked);
            forget();
            page.openElsewhere(engine);
            return;
        }
        boolean shown = open && asked != null && isAddPageShown();
        for (Tool tool : Tool.values()) {
            PAGES.get(tool).tick(engine, shown && tool == asked);
        }
        if (openFor != SETTLED_AFTER) {
            return;
        }
        for (Tool tool : Tool.values()) {
            if (PAGES.get(tool).isDue(engine)) {
                if (!shown || tool != asked) {
                    open(tool, engine);
                }
                return;
            }
        }
    }

    /** Closes the menu, for the player to try something in the game. */
    static void close(HotwireEngine engine) {
        if (isMenuShown()) {
            engine.goOnWithFpsTest();
        }
    }
}
