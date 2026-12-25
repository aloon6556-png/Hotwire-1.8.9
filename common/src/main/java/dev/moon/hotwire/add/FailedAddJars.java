package dev.moon.hotwire.add;

import dev.moon.hotwire.jar.ModJarException;
import dev.moon.hotwire.update.UpdateDiffer;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FailedAddJars {
    private static final Logger LOGGER = LoggerFactory.getLogger(FailedAddJars.class);
    private static final Set<String> CLASSES = ConcurrentHashMap.newKeySet();

    private static final AtomicLong CHANGES = new AtomicLong();

    private FailedAddJars() {
    }

    public static void add(Path jar, Function<String, @Nullable Class<?>> loaded) {
        try {
            // A jar may bring a class of a library again that the game has loaded from its own copy, and that one is
            // still there: without it, no mod that changes it could be added until the game is started again.
            Map<String, Boolean> places = new HashMap<>();
            UpdateDiffer.readEntries(jar, entry -> entry.endsWith(".class")).keySet().stream()
                    .map(entry -> entry.substring(0, entry.length() - ".class".length()))
                    .filter(name -> !isFromElsewhere(loaded.apply(name), jar, places)).forEach(CLASSES::add);
            CHANGES.incrementAndGet();
            LOGGER.info("[Hotwire] {} stays on the class path; its classes are hidden from the plugins asked again",
                    jar.getFileName());
        } catch (ModJarException e) {
            LOGGER.warn("[Hotwire] {} stays on the class path and could not be read, so its classes stay in sight",
                    jar.getFileName(), e);
        }
    }

    private static boolean isFromElsewhere(@Nullable Class<?> loaded, Path jar, Map<String, Boolean> places) {
        if (loaded == null) {
            return false;
        }
        CodeSource source = loaded.getProtectionDomain().getCodeSource();
        URL place = source == null ? null : source.getLocation();
        return place == null || places.computeIfAbsent(place.toString(), any -> {
            try {
                return !Files.isSameFile(Path.of(place.toURI()), jar);
            } catch (IOException | URISyntaxException | IllegalArgumentException | FileSystemNotFoundException e) {
                return !place.toString().contains(String.valueOf(jar.getFileName()));
            }
        });
    }

    public static void remove(Path jar) {
        try {
            UpdateDiffer.readEntries(jar, entry -> entry.endsWith(".class")).keySet().stream()
                    .map(entry -> entry.substring(0, entry.length() - ".class".length())).forEach(CLASSES::remove);
            CHANGES.incrementAndGet();
        } catch (ModJarException e) {
            LOGGER.warn("[Hotwire] {} could not be read, so its classes stay hidden", jar.getFileName(), e);
        }
    }

    public static long getVersion() {
        return CHANGES.get();
    }

    public static boolean isHiding(String internal) {
        return !CLASSES.isEmpty() && CLASSES.contains(internal);
    }

    public static byte @Nullable [] removeHiddenInterfaces(byte @Nullable [] bytes) {
        if (bytes == null || bytes.length == 0 || CLASSES.isEmpty()) {
            return bytes;
        }
        ClassReader reader = new ClassReader(bytes);
        if (Arrays.stream(reader.getInterfaces()).noneMatch(CLASSES::contains)) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String name, @Nullable String signature,
                    @Nullable String superName, String @Nullable [] interfaces) {
                String[] own = Arrays.stream(Objects.requireNonNull(interfaces)).filter(face -> !CLASSES.contains(face))
                        .toArray(String[]::new);

                boolean named = signature != null && Arrays.stream(interfaces)
                        .anyMatch(face -> CLASSES.contains(face) && signature.contains("L" + face + ";"));
                super.visit(version, access, name, named ? null : signature, superName, own);
            }
        }, 0);
        return writer.toByteArray();
    }
}
