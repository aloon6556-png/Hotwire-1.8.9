package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.registration.FrameEdge;
import dev.moon.hotwire.fabric.registration.WorldContent;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.registration.GameRegistrations;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.LiteralText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OtherPlayers {
    private static final Logger LOGGER = LoggerFactory.getLogger(OtherPlayers.class);

    private OtherPlayers() {
    }

    public static boolean isShared() {
        IntegratedServer server = Spellings.findServer();
        return server != null && (server.isPublished() || count() > 0);
    }

    public static int count() {
        IntegratedServer server = Spellings.findServer();
        return server == null || server.getPlayerManager() == null ? 0 : Math.max(0, server.getPlayerCount() - 1);
    }

    public static boolean isReachedBy(String mod) {
        return !WorldContent.find(List.of(mod)).isEmpty()
                || GameRegistrations.getJournal().countByKind(mod).containsKey("packet receiver");
    }

    public static void tell(String line) {
        IntegratedServer server = Spellings.findServer();
        if (server != null) {
            FrameEdge.runOnServer(() -> find(server).forEach(player -> player.sendMessage(new LiteralText(line))));
        }
    }

    public static void sendAway(IntegratedServer server, String reason) throws InterruptedException {
        CompletableFuture<Void> sent = new CompletableFuture<>();
        FrameEdge.runOnServer(() -> {
            try {
                find(server).forEach(player -> player.networkHandler.disconnect(reason));
            } finally {
                sent.complete(null);
            }
        });
        try {
            sent.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            LOGGER.warn("[Hotwire] the other players were not told why the world closes: {}", e.toString());
        }
    }

    private static List<ServerPlayerEntity> find(IntegratedServer server) {
        UUID host = Minecraft.getInstance().getSession().getProfile().getId();
        return List.copyOf(server.getPlayerManager().getAll()).stream()
                .filter(player -> !player.getUuid().equals(host)).toList();
    }
}
