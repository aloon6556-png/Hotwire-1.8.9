package dev.moon.hotwire.fabric.screen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function3;
import org.jspecify.annotations.Nullable;

/**
 * OneConfig's own parts to draw a page with. Its classes and Compose's are asked for by name, all of them at the
 * start, as OneConfig is not always there and can change.
 */
final class OneConfigKit {
    static final String PAGES = "org.polyfrost.oneconfig.internal.ui.";
    private static final String COMPOSE = "androidx.compose.";
    private static final String LAYOUT = COMPOSE + "foundation.layout.";
    private static final String COMPONENTS = "org.polyfrost.design.ui.components.";

    // Bits of the arguments that Kotlin fills in. A card gets its modifier, click, label and content, a text all but
    // its line's height, shift, weight, alignment and the maker of its color.
    private static final int CARD = 0x7FFF & ~0b111;
    private static final int ICON = 0b11_0000;
    private static final int TEXT = 0b100_1111_0000;
    private static final int BUTTON = 0x7FFFF & ~0b10_1011;
    private static final int ICON_BUTTON = 0x7FFFF & ~0b101_0111;
    private static final int CHECKBOX = 0b101_0100;
    private static final int PROGRESS = 0b111_1100;
    private static final int SCROLL = 0b1111_1000;
    private static final int LAZY = 0b11_1110_1000;
    private static final int MOD_ICON = 0b1_0000;
    private static final int LIST_STATE = 0b11;
    private static final int FLOW = 0b11_1000;

    enum Style { Primary, Secondary, Ghost, Danger }

    enum Ink { TEXT, DIM, GOOD, WARN, BAD, ACCENT, TRACK }

    interface Drawing {
        /** Draws into what the scope belongs to: a row, a column or a box. */
        void draw(Object scope, Object composer) throws ReflectiveOperationException;
    }

    /** A line of a page, with a name that no other one on it has. */
    record Block(String key, Drawing drawing) {
    }

    private final ClassLoader loader;
    private final Method startGroup;
    private final Method endGroup;
    private final Method consume;
    private final Method makeState;
    private final Method getState;
    private final Method setState;
    private final Method search;
    private final Method row;
    private final Method column;
    private final Method box;
    private final Method flow;
    private final Method card;
    private final Method icon;
    private final Method text;
    private final Method button;
    private final Method iconButton;
    private final Map<Style, Object> styles = new EnumMap<>(Style.class);
    private final Method checkbox;
    private final Method progress;
    private final Method scroll;
    private final Method lazyColumn;
    private final Method lazyItem;
    private final Method listState;
    private final MethodHandle modIcon;
    private final Method getBridge;
    private final Object bridges;
    private final Object modifier;
    private final Method weight;
    private final Method fillWidth;
    private final Method fillSize;
    private final Method height;
    private final Method heightIn;
    private final Method width;
    private final Method size;
    private final Method padding;
    private final Method paddings;
    private final Method background;
    private final Method spacedBy;
    private final Object arrange;
    private final Object middle;
    private final Object start;
    private final Object end;
    private final Object center;
    private final float gutter;
    private final Object boxedGutter;
    private final Method color;
    private final Method sp;
    private final int ellipsis;
    private final Object localTheme;
    private final Method accent;
    private final Map<Ink, Method> inks = new EnumMap<>(Ink.class);
    private final Method iconShape;
    private final Method squareShape;
    private final Object localShell;
    private final Method navigation;

    OneConfigKit(ClassLoader loader) throws ReflectiveOperationException {
        this.loader = loader;
        Class<?> composer = this.find(COMPOSE + "runtime.Composer");
        this.startGroup = composer.getMethod("startReplaceGroup", int.class);
        this.endGroup = composer.getMethod("endReplaceGroup");
        this.consume = composer.getMethod("consume", this.find(COMPOSE + "runtime.CompositionLocal"));
        this.makeState = this.findMethod(COMPOSE + "runtime.SnapshotStateKt", "mutableStateOf$default", 4);
        Class<?> state = this.find(COMPOSE + "runtime.MutableState");
        this.getState = state.getMethod("getValue");
        this.setState = state.getMethod("setValue", Object.class);
        this.search = this.find(PAGES + "shell.ShellControllerKt").getMethod("pageSearchQuery", composer, int.class);

        this.row = this.findMethod(LAYOUT + "RowKt", "Row", 7);
        this.column = this.findMethod(LAYOUT + "ColumnKt", "Column", 7);
        this.box = this.findMethod(LAYOUT + "BoxKt", "Box", 7);
        this.flow = this.findMethod(LAYOUT + "FlowLayoutKt", "FlowRow", 10);
        this.card = this.findMethod(COMPONENTS + "CardKt", "Card-rstqcEg", 20);
        this.icon = this.findMethod(COMPONENTS + "IconKt", "Icon-fWhpE4E", 9);
        this.text = this.findMethod(PAGES + "components.TextKt", "Text-6SQ8J_4", 15);
        this.button = this.findMethod(COMPONENTS + "TextButtonKt", "TextButton-ReN1IOk", 23, String.class,
                Function0.class);
        this.iconButton = this.findMethod(COMPONENTS + "TextButtonKt", "TextButton-ReN1IOk", 23, String.class,
                String.class);
        Class<?> looks = this.find(COMPONENTS + "ControlStyle");
        for (Style style : Style.values()) {
            this.styles.put(style, looks.getField(style.name()).get(null));
        }
        this.checkbox = this.findMethod(COMPONENTS + "CheckboxKt", "Checkbox", 10);
        this.progress = this.findMethod(COMPONENTS + "ProgressBarKt", "ProgressBar-vywBR7E", 10);
        Class<?> lazyState = this.find(COMPOSE + "foundation.lazy.LazyListState");
        this.scroll = this.findMethod(COMPONENTS + "ScrollingKt", "ScrollContainer-xlalESI", 12, lazyState);
        this.lazyColumn = this.findMethod(COMPOSE + "foundation.lazy.LazyDslKt", "LazyColumn", 15);
        this.lazyItem = this.find(COMPOSE + "foundation.lazy.LazyListScope").getMethod("item", Object.class,
                Object.class, Function3.class);
        this.listState = this.find(COMPOSE + "foundation.lazy.LazyListStateKt").getMethod("rememberLazyListState",
                int.class, int.class, composer, int.class, int.class);
        Class<?> bridge = this.find(PAGES + "api.HotwireBridge");
        this.bridges = bridge.getField("Companion").get(null);
        this.getBridge = this.bridges.getClass().getMethod("getInstance");
        // Not by getMethod: that looks at every method, and one of them could name a class that is not there.
        this.modIcon = MethodHandles.publicLookup().findStatic(this.find(PAGES + "screens.HotwireKt"), "ModIcon",
                MethodType.methodType(void.class, bridge, String.class, String.class, int.class,
                        this.find("kotlinx.coroutines.CoroutineDispatcher"), composer, int.class, int.class));

        Class<?> modifiers = this.find(COMPOSE + "ui.Modifier");
        this.modifier = modifiers.getField("Companion").get(null);
        this.weight = this.find(LAYOUT + "RowScope").getMethod("weight", modifiers, float.class, boolean.class);
        Class<?> sizes = this.find(LAYOUT + "SizeKt");
        this.fillWidth = sizes.getMethod("fillMaxWidth", modifiers, float.class);
        this.fillSize = sizes.getMethod("fillMaxSize", modifiers, float.class);
        this.height = sizes.getMethod("height-3ABfNKs", modifiers, float.class);
        this.heightIn = sizes.getMethod("heightIn-VpY3zN4", modifiers, float.class, float.class);
        this.width = sizes.getMethod("width-3ABfNKs", modifiers, float.class);
        this.size = sizes.getMethod("size-3ABfNKs", modifiers, float.class);
        Class<?> pads = this.find(LAYOUT + "PaddingKt");
        this.padding = pads.getMethod("padding-VpY3zN4", modifiers, float.class, float.class);
        this.paddings = pads.getMethod("PaddingValues-YgX7TsA", float.class, float.class);
        this.background = this.findMethod(COMPOSE + "foundation.BackgroundKt", "background-bw27NRU", 3);

        Class<?> arrangement = this.find(LAYOUT + "Arrangement");
        this.arrange = arrangement.getField("INSTANCE").get(null);
        this.spacedBy = arrangement.getMethod("spacedBy-0680j_4", float.class);
        Object places = this.find(COMPOSE + "ui.Alignment").getField("Companion").get(null);
        this.middle = places.getClass().getMethod("getCenterVertically").invoke(places);
        this.start = places.getClass().getMethod("getStart").invoke(places);
        this.end = places.getClass().getMethod("getEnd").invoke(places);
        this.center = places.getClass().getMethod("getCenter").invoke(places);
        this.gutter = (float) this.find(PAGES + "shell.ShellKt").getMethod("getPageGutter").invoke(null);
        this.boxedGutter = this.find(COMPOSE + "ui.unit.Dp").getMethod("box-impl", float.class).invoke(null,
                this.gutter);

        this.color = this.find(COMPOSE + "ui.graphics.ColorKt").getMethod("Color", int.class);
        this.sp = this.find(COMPOSE + "ui.unit.TextUnitKt").getMethod("getSp", int.class);
        Object cuts = this.find(COMPOSE + "ui.text.style.TextOverflow").getField("Companion").get(null);
        this.ellipsis = (int) cuts.getClass().getMethod("getEllipsis-gIe3tQ8").invoke(cuts);
        Class<?> providers = this.find("org.polyfrost.design.ui.internal.themes.ProviderKt");
        this.localTheme = providers.getMethod("getLocalTheme").invoke(null);
        this.accent = providers.getMethod("getAccent");
        Class<?> theme = this.find("org.polyfrost.design.ui.internal.themes.UITheme");
        this.iconShape = theme.getMethod("getModIconShape");
        this.squareShape = theme.getMethod("getCheckBoxShape");
        for (Ink ink : Ink.values()) {
            if (ink != Ink.ACCENT) {
                this.inks.put(ink, theme.getMethod(findGetter(ink)));
            }
        }
        this.localShell = this.find(PAGES + "shell.ShellControllerKt").getMethod("getLocalShell").invoke(null);
        this.navigation = this.find(PAGES + "shell.ShellController").getMethod("getNavigation");
    }

    Class<?> find(String type) throws ClassNotFoundException {
        return Class.forName(type, true, this.loader);
    }

    Method findMethod(String type, String name, int count, Class<?>... first) throws ReflectiveOperationException {
        return Arrays.stream(this.find(type).getMethods())
                .filter(method -> method.getName().equals(name) && method.getParameterCount() == count
                        && Arrays.equals(Arrays.copyOf(method.getParameterTypes(), first.length), first))
                .findFirst().orElseThrow(() -> new NoSuchMethodException(type + "." + name));
    }

    private static String findGetter(Ink ink) {
        return switch (ink) {
            case TEXT -> "getTextColor-0d7_KjU";
            case DIM -> "getTextColorSecondary-0d7_KjU";
            case GOOD -> "getSuccess-0d7_KjU";
            case WARN -> "getWarning-0d7_KjU";
            case BAD -> "getError-0d7_KjU";
            case TRACK -> "getControlTrackColor-0d7_KjU";
            case ACCENT -> throw new IllegalArgumentException("not one of the theme's");
        };
    }

    /** Runs what draws. A page that Compose gives up on, or that fails, ends the way one of OneConfig's own does. */
    static void run(Drawing drawing, Object scope, Object composer) {
        try {
            drawing.draw(scope, composer);
        } catch (InvocationTargetException e) {
            throw sneak(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OneConfig's parts cannot be drawn", e);
        }
    }

    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneak(Throwable thrown) throws T {
        throw (T) thrown;
    }

    private static Function3<Object, Object, Integer, Unit> content(Drawing drawing) {
        return (scope, composer, changed) -> {
            run(drawing, scope, composer);
            return Unit.INSTANCE;
        };
    }

    private static Function0<Unit> click(Runnable work) {
        return () -> {
            work.run();
            return Unit.INSTANCE;
        };
    }

    /** What is drawn in a group can come, go and change without Compose taking it for what was there before. */
    void group(Object composer, int key, Drawing drawing) throws ReflectiveOperationException {
        this.startGroup.invoke(composer, key);
        drawing.draw(composer, composer);
        this.endGroup.invoke(composer);
    }

    Object makeState(Object value) throws ReflectiveOperationException {
        return this.makeState.invoke(null, value, null, 2, null);
    }

    Object get(Object state) {
        try {
            return this.getState.invoke(state);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Compose's state cannot be read", e);
        }
    }

    void set(Object state, Object value) {
        try {
            this.setState.invoke(state, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Compose's state cannot be set", e);
        }
    }

    String getSearch(Object composer) throws ReflectiveOperationException {
        return (String) this.search.invoke(null, composer, 0);
    }

    Object findNavigation(Object composer) throws ReflectiveOperationException {
        return this.navigation.invoke(this.consume.invoke(composer, this.localShell));
    }

    @Nullable Object findBridge() throws ReflectiveOperationException {
        return this.getBridge.invoke(this.bridges);
    }

    Object getBridges() {
        return this.bridges;
    }

    private Object findTheme(Object composer) throws ReflectiveOperationException {
        return this.consume.invoke(composer, this.localTheme);
    }

    private Object findColor(Object composer, Ink ink) throws ReflectiveOperationException {
        Method getter = this.inks.get(ink);
        return getter == null ? this.accent.invoke(null) : getter.invoke(this.findTheme(composer));
    }

    Object plain() {
        return this.modifier;
    }

    /** As wide as the page, up to its margins. */
    Object acrossPage() throws ReflectiveOperationException {
        return this.padding.invoke(null, this.wide(this.modifier), this.gutter, 0F);
    }

    Object wide(Object from) throws ReflectiveOperationException {
        return this.fillWidth.invoke(null, from, 1F);
    }

    Object high(Object from, float height) throws ReflectiveOperationException {
        return this.height.invoke(null, from, height);
    }

    Object atLeast(Object from, float height) throws ReflectiveOperationException {
        return this.heightIn.invoke(null, from, height, Float.NaN);
    }

    Object narrow(Object from, float width) throws ReflectiveOperationException {
        return this.width.invoke(null, from, width);
    }

    Object padded(Object from, float across, float down) throws ReflectiveOperationException {
        return this.padding.invoke(null, from, across, down);
    }

    /** As much of a row as the others leave. */
    Object share(Object row) throws ReflectiveOperationException {
        return this.weight.invoke(row, this.modifier, 1F, true);
    }

    void row(Object composer, Object modifier, float gap, Drawing inside) throws ReflectiveOperationException {
        this.row.invoke(null, modifier, this.spacedBy.invoke(this.arrange, gap), this.middle, content(inside), composer,
                0, 0);
    }

    void column(Object composer, Object modifier, float gap, Drawing inside) throws ReflectiveOperationException {
        this.column.invoke(null, modifier, this.spacedBy.invoke(this.arrange, gap), this.start, content(inside),
                composer, 0, 0);
    }

    void columnToEnd(Object composer, Object modifier, float gap, Drawing inside)
            throws ReflectiveOperationException {
        this.column.invoke(null, modifier, this.spacedBy.invoke(this.arrange, gap), this.end, content(inside),
                composer, 0, 0);
    }

    /** A row that goes on below where it is full. */
    void flow(Object composer, Object modifier, float gap, Drawing inside) throws ReflectiveOperationException {
        Object space = this.spacedBy.invoke(this.arrange, gap);
        this.flow.invoke(null, modifier, space, space, null, 0, 0, content(inside), composer, 0, FLOW);
    }

    void card(Object composer, Object modifier, @Nullable Runnable click, @Nullable String label, Drawing inside)
            throws ReflectiveOperationException {
        this.card.invoke(null, modifier, click == null ? null : click(click), label, null, false, null, false, null,
                null, null, null, null, null, null, null, content(inside), composer, 0, 0, CARD);
    }

    /** An icon in a square of the color that marks it. */
    void sign(Object composer, String name, int back, int front, float side, float inner)
            throws ReflectiveOperationException {
        Object square = this.background.invoke(null, this.size.invoke(null, this.modifier, side),
                this.color.invoke(null, back), this.iconShape.invoke(this.findTheme(composer)));
        this.box.invoke(null, square, this.center, false, content((box, within) -> this.icon.invoke(null, name, null,
                this.size.invoke(null, this.modifier, inner), this.color.invoke(null, front), null, false, within, 0,
                ICON)), composer, 0, 0);
    }

    /** A colored square, small ones of which stand for the mods of a search. */
    void square(Object composer, Ink ink, float side, float filled) throws ReflectiveOperationException {
        Object whole = this.size.invoke(null, this.modifier, side);
        Object lit = this.background.invoke(null, this.size.invoke(null, this.modifier, side * filled),
                this.findColor(composer, ink), this.squareShape.invoke(this.findTheme(composer)));
        this.box.invoke(null, whole, this.center, false, content((box, within) ->
                this.box.invoke(null, lit, this.center, false, content((none, nothing) -> { }), within, 0, 0)),
                composer, 0, 0);
    }

    void space(Object composer, Object modifier) throws ReflectiveOperationException {
        this.box.invoke(null, modifier, this.center, false, content((none, nothing) -> { }), composer, 0, 0);
    }

    /** The icon that OneConfig's page shows for a mod. */
    void modIcon(Object composer, String id, @Nullable String version, int side) throws ReflectiveOperationException {
        Object bridge = this.findBridge();
        if (bridge == null) {
            return;
        }
        try {
            this.modIcon.invokeWithArguments(bridge, id, version, side, null, composer, 0, MOD_ICON);
        } catch (ReflectiveOperationException e) {
            throw e;
        } catch (Throwable e) {
            throw sneak(e);
        }
    }

    /** A text of one line, cut off where it does not fit. */
    void line(Object composer, String text, Ink ink, int size) throws ReflectiveOperationException {
        this.text.invoke(null, text, this.modifier, this.findColor(composer, ink), this.sp.invoke(null, size), null,
                0F, null, 0, 1, this.ellipsis, null, composer, 0, 0, TEXT);
    }

    /** A text that goes on in the next line. */
    void words(Object composer, String text, Ink ink, int size) throws ReflectiveOperationException {
        this.text.invoke(null, text, this.modifier, this.findColor(composer, ink), this.sp.invoke(null, size), null,
                0F, null, 0, Integer.MAX_VALUE, this.ellipsis, null, composer, 0, 0, TEXT);
    }

    void button(Object composer, String text, @Nullable String icon, Style style, boolean active, Runnable click)
            throws ReflectiveOperationException {
        Object look = this.styles.get(style);
        if (icon == null) {
            this.button.invoke(null, text, click(click), null, look, null, active, false, null, null, null, null, null,
                    false, null, false, null, null, false, 0L, composer, 0, 0, BUTTON);
        } else {
            this.iconButton.invoke(null, text, icon, click(click), null, look, null, active, false, null, null, null,
                    null, false, null, false, null, null, false, 0L, composer, 0, 0, ICON_BUTTON);
        }
    }

    void checkbox(Object composer, boolean checked, boolean active, String label, Runnable change)
            throws ReflectiveOperationException {
        Function1<Boolean, Unit> changed = now -> {
            change.run();
            return Unit.INSTANCE;
        };
        this.checkbox.invoke(null, checked, changed, null, active, null, label, false, composer, 0, CHECKBOX);
    }

    /** How far something is, or without a part, that it goes on. */
    void progress(Object composer, @Nullable Float part) throws ReflectiveOperationException {
        this.progress.invoke(null, part, this.wide(this.modifier), null, 0L, 0L, 0F, null, composer, 0, PROGRESS);
    }

    /** A whole page, which scrolls and draws only the lines that are in sight. */
    void page(Object composer, float gap, List<Block> blocks) throws ReflectiveOperationException {
        Object state = this.listState.invoke(null, 0, 0, composer, 0, LIST_STATE);
        Function1<Object, Unit> lines = list -> {
            for (Block block : blocks) {
                run((scope, same) -> this.lazyItem.invoke(list, block.key(), null, content(block.drawing())), list,
                        list);
            }
            return Unit.INSTANCE;
        };
        Object filled = this.fillSize.invoke(null, this.modifier, 1F);
        this.scroll.invoke(null, state, filled, this.boxedGutter, false, false, null, false, false,
                content((box, inner) -> this.lazyColumn.invoke(null, filled, state,
                        this.paddings.invoke(null, this.gutter, 0F), false, this.spacedBy.invoke(this.arrange, gap),
                        null, null, false, null, null, lines, inner, 0, 0, LAZY)), composer, 0, SCROLL);
    }
}
