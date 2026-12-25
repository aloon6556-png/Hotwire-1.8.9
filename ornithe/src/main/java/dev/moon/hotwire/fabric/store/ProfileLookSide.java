package dev.moon.hotwire.fabric.store;

import dev.moon.hotwire.config.ProfileLooks;
import dev.moon.hotwire.fabric.version.Spellings;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ProfileLookSide implements ProfileLooks.Side {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProfileLookSide.class);

    @Override
    public ProfileLooks.Look read() {
        Minecraft game = Minecraft.getInstance();
        List<String> packs = game.options == null ? List.of() : List.copyOf(game.options.resourcePacks);
        String shader = null;
        try {
            shader = PackFolders.findShader();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOGGER.debug("[Hotwire] Cera's shader could not be read: {}", e.toString());
        }
        return new ProfileLooks.Look(packs, shader, PackFolders.isShaderPack(shader));
    }

    @Override
    public void apply(ProfileLooks.Look look, boolean packs, boolean shaders) {
        Minecraft game = Minecraft.getInstance();
        Spellings.execute(() -> {
            if (packs && game.options != null && !look.packs().equals(game.options.resourcePacks)) {
                this.putPacks(game, look.packs());
            }
            if (shaders && look.shader() != null) {
                this.putShader(look.shader());
            }
        });
    }

    private void putPacks(Minecraft game, List<String> chosen) {
        PackFolders.choose(chosen);

        // One that is not in the folder now is still what the profile had.
        chosen.stream().filter(id -> !game.options.resourcePacks.contains(id)).forEach(game.options.resourcePacks::add);
        game.options.save();
    }

    private void putShader(String name) {
        try {
            String was = PackFolders.findShader();
            if (was != null && !was.equals(name)) {
                PackFolders.chooseShader(name);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOGGER.warn("[Hotwire] the profile's shader could not be put back", e);
        }
    }
}
