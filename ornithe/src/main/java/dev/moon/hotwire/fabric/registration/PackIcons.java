package dev.moon.hotwire.fabric.registration;

import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.pack.DirectoryResourcePack;
import net.minecraft.client.resource.pack.ResourcePack;
import net.minecraft.client.resource.pack.ZippedResourcePack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The picture of a resource pack for the game's list of them. The game reads it as it finds the pack; a mod may put that
 * off and read it itself, and leaves the packs without one as it goes off.
 */
public final class PackIcons {
    private static final Logger LOGGER = LoggerFactory.getLogger(PackIcons.class);

    private PackIcons() {
    }

    public static BufferedImage read(File file) {
        BufferedImage own = readOf(file.isDirectory() ? new DirectoryResourcePack(file) : new ZippedResourcePack(file));
        if (own != null) {
            return own;
        }
        BufferedImage common = readOf(Minecraft.getInstance().getResourcePacks().defaultPack);
        return common != null ? common : new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    }

    private static @Nullable BufferedImage readOf(ResourcePack pack) {
        try {
            return pack.getIcon();
        } catch (IOException e) {
            LOGGER.debug("[Hotwire] {} has no picture: {}", pack.getName(), e.toString());
            return null;
        } finally {
            if (pack instanceof Closeable open) {
                close(open);
            }
        }
    }

    private static void close(Closeable pack) {
        try {
            pack.close();
        } catch (IOException e) {
            LOGGER.debug("[Hotwire] a resource pack read for its picture did not close: {}", e.toString());
        }
    }
}
