package dev.moon.hotwire.fabric.version;

import net.minecraft.client.gui.screen.Screen;

/** One line on the game's plain background, as later versions show while a world closes. */
public final class MessageScreen extends Screen {
    private static final int TITLE_TOP = 70;

    private final String title;

    public MessageScreen(String title) {
        this.title = title;
    }

    // The escape key would leave the game with no menu and no world under it.
    @Override
    protected void keyPressed(char chr, int key) {
    }

    @Override
    public boolean shouldPauseGame() {
        return false;
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.drawBackgroundTexture(0);
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, TITLE_TOP, 0xFFFFFF);
        super.render(mouseX, mouseY, tickDelta);
    }
}
