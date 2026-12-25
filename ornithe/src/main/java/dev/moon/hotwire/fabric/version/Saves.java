package dev.moon.hotwire.fabric.version;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.world.WorldData;

/** Where worlds are kept, and the backup of one, which 1.8.9 does not make itself. */
public final class Saves {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);
    private static final Pattern NOT_IN_NAMES = Pattern.compile("[./\"\\\\:*?<>|]");
    private static final String LOCK = "session.lock";

    private Saves() {
    }

    public static Path findFolder() {
        return Minecraft.getInstance().gameDir.toPath().resolve("saves");
    }

    public static Path findBackups() {
        return Minecraft.getInstance().gameDir.toPath().resolve("backups");
    }

    /** The name the player gave the world, or its folder's where that cannot be read. */
    public static String findName(String level) {
        WorldData data = Minecraft.getInstance().getWorldStorageSource().getData(level);
        String name = data == null ? null : data.getName();
        return name == null || name.isBlank() ? level : name;
    }

    /** Puts the world's folder in a zip beside the others, named and laid out as later versions of the game do. */
    public static long backUp(String level) throws IOException {
        Path world = findFolder().resolve(level);
        Path backups = findBackups();
        Files.createDirectories(backups);
        String name = STAMP.format(LocalDateTime.now(ZoneId.systemDefault())) + "_"
                + NOT_IN_NAMES.matcher(level).replaceAll("_");
        Path zip = backups.resolve(name + ".zip");
        for (int at = 1; Files.exists(zip); at++) {
            zip = backups.resolve(name + "_" + at + ".zip");
        }
        try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zip)))) {
            Files.walkFileTree(world, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    if (!file.endsWith(LOCK)) {
                        out.putNextEntry(new ZipEntry(level + "/" + world.relativize(file).toString()
                                .replace('\\', '/')));
                        Files.copy(file, out);
                        out.closeEntry();
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return Files.size(zip);
    }
}
