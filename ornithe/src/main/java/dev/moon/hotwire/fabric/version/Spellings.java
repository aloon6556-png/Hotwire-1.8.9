package dev.moon.hotwire.fabric.version;

import dev.moon.hotwire.fabric.mixin.client.texture.TextureManagerAccessor;
import dev.moon.hotwire.fabric.registration.FrameEdge;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.sound.instance.AbstractSoundInstance;
import net.minecraft.client.sound.instance.SimpleSoundInstance;
import net.minecraft.client.sound.instance.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.resource.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import net.ornithemc.osl.keybinds.api.KeyBindingEvents;
import net.ornithemc.osl.keybinds.impl.KeybindRegistryImpl;
import org.jspecify.annotations.Nullable;

/** What 1.8.9 calls the things Hotwire asks of the game. */
public final class Spellings {
    public static final String MINECRAFT_CLASS = "net/minecraft/client/Minecraft";
    public static final String OPTIONS_CLASS = nameOf(GameOptions.class);
    public static final String PACKET_LISTENER_CLASS = nameOf(ClientPlayNetworkHandler.class);

    // Fabric knows the game's members by their intermediary names, which the shipped mods run under; a development
    // run has them mapped, so each is asked for by the one and answered with whatever the running game uses.
    public static final Set<String> LOAD_FINISHED_METHODS = findMethods("net/minecraft/client/Minecraft", "()V",
            "m_81815981");
    public static final Set<String> GAME_LOOP_METHODS = findMethods("net/minecraft/client/Minecraft", "()V",
            "m_64667605");
    public static final Set<String> OPTIONS_LOAD_METHODS = findMethods("net/minecraft/unmapped/C_76792751", "()V",
            "m_70449379");
    public static final Set<String> JOIN_METHODS = findJoinMethods();
    public static final Set<String> SCREEN_SETUP_METHODS = findSetupMethods();
    public static final Set<String> SERVER_LOOP_METHODS = Set.of("run");

    private Spellings() {
    }

    private static String nameOf(Class<?> type) {
        return type.getName().replace('.', '/');
    }

    private static Set<String> findMethods(String owner, String desc, String name) {
        MappingResolver names = FabricLoader.getInstance().getMappingResolver();
        return Set.of(names.mapMethodName("intermediary", owner.replace('/', '.'), name, desc));
    }

    private static Set<String> findJoinMethods() {
        for (var method : ClientPlayNetworkHandler.class.getMethods()) {
            if (method.getParameterCount() == 1 && method.getParameterTypes()[0]
                    == net.minecraft.network.packet.s2c.play.LoginS2CPacket.class) {
                return Set.of(method.getName());
            }
        }
        return Set.of();
    }

    private static Set<String> findSetupMethods() {
        Set<String> found = new HashSet<>(findMethods("net/minecraft/unmapped/C_85740840", "()V", "m_41805697"));
        found.addAll(findMethods("net/minecraft/unmapped/C_85740840",
                "(Lnet/minecraft/client/Minecraft;II)V", "m_55923303"));
        return Set.copyOf(found);
    }

    public static void execute(Runnable work) {
        FrameEdge.execute(work);
    }

    public static void runSoon(Runnable task) {
        FrameEdge.runSoon(task);
    }

    public static void playInterfaceSound(Identifier sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.of(sound, pitch));
    }

    public static void playInterfaceSound(Identifier sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(new InterfaceSound(sound, pitch, volume));
    }

    /** A sound of no place that is as loud as asked; the game's own is always a quarter. */
    private static final class InterfaceSound extends AbstractSoundInstance {
        private InterfaceSound(Identifier sound, float pitch, float volume) {
            super(sound);
            this.pitch = pitch;
            this.volume = volume;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }
    }

    @SuppressWarnings("ConstantConditions")
    public static @Nullable Screen openScreen() {
        Minecraft game = Minecraft.getInstance();
        return game == null ? null : game.screen;
    }

    public static void resize(Screen screen) {
        screen.resize(Minecraft.getInstance(), screen.width, screen.height);
    }

    public static void open(Screen screen) {
        Minecraft game = Minecraft.getInstance();
        Window window = new Window(game);
        screen.init(game, window.getWidth(), window.getHeight());
    }

    public static void show(@Nullable Screen screen) {
        Minecraft game = Minecraft.getInstance();
        game.openScreen(screen);
        if (screen == null && game.screen == null && findWorld() != null) {
            game.lockMouse();
        }
    }

    public static void tellPlayer(Text text) {
        getChat().addMessage(text);
    }

    public static ClickEvent makeCommandClick(String command) {
        return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
    }

    public static boolean isShippedUnderOtherNames() {
        return true;
    }

    public static List<KeyBinding> registerKeys(String category, Map<String, Integer> defaults) {
        List<KeyBinding> made = new ArrayList<>();
        for (Map.Entry<String, Integer> key : defaults.entrySet()) {
            made.add(new KeyBinding(key.getKey(), Keys.toOld(key.getValue()), category));
        }
        // Without this they work but are in no list: not saved, not in the Controls menu, and their category crashes it.
        KeyBindingEvents.REGISTER_KEYBINDS.register(registry -> made.forEach(registry::register));
        return made;
    }

    public static void setKey(KeyBinding mapping, int code) {
        mapping.setKeyCode(Keys.toOld(code));
    }

    public static void addKeyCategory(KeyBinding binding) {
        Set<String> known = KeybindRegistryImpl.getCategories();
        if (known != null) {
            known.add(binding.getCategory());
        }
    }

    public static ChatGui getChat() {
        return Minecraft.getInstance().gui.getChat();
    }

    public static void setRendererLevel(Minecraft game, @Nullable ClientWorld level) {
        game.worldRenderer.setWorld(level);
    }

    public static void markAllChanged(Minecraft game) {
        game.worldRenderer.reload();
    }

    /** Deletes the texture and forgets its id, which 1.8.9's own close leaves in its list. */
    public static void releaseTexture(Identifier id) {
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        textures.close(id);
        if ((Object) textures instanceof TextureManagerAccessor accessor) {
            accessor.hotwire$getTextures().remove(id);
        }
    }

    public static void leaveWorld(Minecraft client) {
        ClientWorld level = findWorld();
        if (level != null) {
            level.disconnect();
        }
        client.setWorld(null);
        client.openScreen(new TitleScreen());
    }

    private static volatile @Nullable ClientWorld opened;

    public static void noteWorld(@Nullable ClientWorld world) {
        opened = world;
    }

    /** The world that is open. OneClient's menu lends the game one of its own while it draws, and that is not it. */
    public static @Nullable ClientWorld findWorld() {
        Minecraft game = Minecraft.getInstance();
        return game == null || game.world == null ? null : opened;
    }

    public static @Nullable LocalClientPlayerEntity findPlayer() {
        return findWorld() == null ? null : Minecraft.getInstance().player;
    }

    public static @Nullable ClientPlayNetworkHandler findConnection() {
        LocalClientPlayerEntity player = findPlayer();
        return player == null ? null : player.networkHandler;
    }

    /** The server of the world that is open. 1.8.9 starts out with one of no world, which never runs. */
    public static @Nullable IntegratedServer findServer() {
        Minecraft game = Minecraft.getInstance();
        IntegratedServer server = game == null ? null : game.getServer();
        return server != null && server.hasGameDirectory() ? server : null;
    }

    public static boolean hasStopped(MinecraftServer server) {
        return server.hasStopped();
    }
}
