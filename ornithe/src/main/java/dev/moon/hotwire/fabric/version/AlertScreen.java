package dev.moon.hotwire.fabric.version;

import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.resource.language.I18n;

/** A message with one button, which 1.8.9 has no screen for. */
public final class AlertScreen extends Screen {
    private static final int TITLE_TOP = 70;
    private static final int TEXT_TOP = 90;
    private static final int BUTTON_WIDTH = 200;

    private final Runnable done;
    private final String title;
    private final String text;
    private List<String> lines = List.of();

    public AlertScreen(Runnable done, String title, String text) {
        this.done = done;
        this.title = title;
        this.text = text;
    }

    @Override
    public void init() {
        this.lines = this.textRenderer.split(this.text, this.width - 50);
        int below = TEXT_TOP + this.lines.size() * this.textRenderer.fontHeight + 20;
        int top = Math.min(Math.max(this.height / 6 + 96, below), this.height - 24);
        this.buttons.clear();
        this.buttons.add(new ButtonWidget(0, (this.width - BUTTON_WIDTH) / 2, top, I18n.translate("gui.done")));
    }

    @Override
    protected void keyPressed(char chr, int key) {
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        this.done.run();
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, TITLE_TOP, 0xFFFFFF);
        int y = TEXT_TOP;
        for (String line : this.lines) {
            this.drawCenteredString(this.textRenderer, line, this.width / 2, y, 0xFFFFFF);
            y += this.textRenderer.fontHeight;
        }
        super.render(mouseX, mouseY, tickDelta);
    }
}
