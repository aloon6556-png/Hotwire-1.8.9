package dev.moon.hotwire.classfile;

public final class GameNames {
    public static final String HOTWIRE = "hotwire";

    public static final String MINECRAFT = "minecraft";

    /** The thread the game draws on, which newer games call "Render thread". */
    public static final String DRAW_THREAD = "Client thread";

    private GameNames() {
    }

    public static boolean isGame(String binaryName) {
        return binaryName.startsWith("net.minecraft.") || binaryName.startsWith("com.mojang.");
    }

    public static boolean isGameInternal(String internalName) {
        return internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/");
    }

    /** Whether the name is one the game was given for mods to be built on: Fabric's or, on 1.8.9, Ornithe's. */
    public static boolean isIntermediary(String internalName) {
        return internalName.startsWith("net/minecraft/class_") || internalName.startsWith("net/minecraft/unmapped/C_");
    }

    public static boolean isMinecraft(String binaryName) {
        return binaryName.startsWith("net.minecraft.");
    }

    public static boolean isMinecraftInternal(String internalName) {
        return internalName.startsWith("net/minecraft/");
    }
}
