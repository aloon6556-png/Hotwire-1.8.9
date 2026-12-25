package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.ui.widgets.Canvas;
import dev.moon.hotwire.ui.widgets.Colors;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Part;
import dev.moon.hotwire.ui.widgets.Shapes;
import dev.moon.hotwire.ui.widgets.Starfield;
import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.resource.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

// 1.8.9: the quads are gathered with their corners already placed, as from 1.21.6 on, and drawn together once anything
// else is drawn. The game's own matrix is only touched around words.
public final class GuiCanvas implements Canvas {
    private static final long MAKING_BUDGET_NANOS = 1_000_000;

    private static final int MOST_WIDTHS = 4096;
    private static final Map<String, Integer> WIDTHS = new HashMap<>();
    private static volatile boolean remeasure;
    private static boolean unicode;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int QUADS = 7;
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

    // Kept from frame to frame, so that a frame makes no garbage of its own.
    private static float[] spots = new float[4096];
    private static int[] inks = new int[2048];
    private int corners;
    private int drawn;

    private final TextRenderer font;
    private final int guiWide;
    private final int guiTall;
    private final int guiScale;
    private final int shownTall;

    private final Deque<float[]> poses = new ArrayDeque<>();
    // x' = pose[0] * x + pose[2] * y + pose[4], y' = pose[1] * x + pose[3] * y + pose[5]
    private float[] pose = {1, 0, 0, 1, 0, 0};

    private final Deque<int[]> clips = new ArrayDeque<>();
    private long making;

    public GuiCanvas(TextRenderer font) {
        Minecraft game = Minecraft.getInstance();
        Window window = new Window(game);
        this.font = font;
        this.guiWide = window.getWidth();
        this.guiTall = window.getHeight();
        this.guiScale = Math.max(1, window.getScale());
        this.shownTall = game.height;
    }

    // The words' widths are measured again: the font or the language may be another after a reload.
    public static void onReloaded() {
        remeasure = true;
    }

    private void flush() {
        int count = this.corners;
        if (count == 0) {
            return;
        }
        this.corners = 0;
        GlStateManager.disableTexture();
        this.blend();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuffer();
        buffer.begin(QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < count; i++) {
            int argb = inks[i];
            buffer.vertex(spots[i * 2], spots[i * 2 + 1], 0)
                    .color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).nextVertex();
        }
        tesselator.end();
        this.unblend();
        GlStateManager.enableTexture();
    }

    private void blend() {
        GlStateManager.enableBlend();
        GlStateManager.disableAlphaTest();
        GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    private void unblend() {
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlphaTest();
        GlStateManager.color4f(1, 1, 1, 1);
    }

    public void expectQuads(int count) {
        int corners = (count + count / 8) * 4;
        if (corners > inks.length) {
            this.makeRoom(corners);
        }
    }

    private void makeRoom(int corners) {
        int room = Math.max(corners, inks.length * 2);
        inks = Arrays.copyOf(inks, room);
        spots = Arrays.copyOf(spots, room * 2);
    }

    public int finish() {
        this.flush();
        if (!this.clips.isEmpty()) {
            this.clips.clear();
            this.scissor();
        }
        GlStateManager.disableBlend();
        return this.drawn;
    }

    private void corner(float x, float y, int argb) {
        float[] at = this.pose;
        this.cornerOnScreen(at[0] * x + at[2] * y + at[4], at[1] * x + at[3] * y + at[5], argb);
    }

    private void cornerOnScreen(float x, float y, int argb) {
        int i = this.corners;
        if (i >= inks.length) {
            this.makeRoom(i + 4);
        }
        spots[i * 2] = x;
        spots[i * 2 + 1] = y;
        inks[i] = argb;
        this.corners = i + 1;
    }

    @Override
    public void fillQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int argb1,
            int argb2, int argb3, int argb4) {
        if (((argb1 | argb2 | argb3 | argb4) >>> 24) == 0) {
            return;
        }
        this.corner(x1, y1, argb1);
        this.corner(x2, y2, argb2);
        this.corner(x3, y3, argb3);
        this.corner(x4, y4, argb4);
        this.drawn++;
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        this.fill((float) Math.min(x0, x1), (float) Math.min(y0, y1), (float) Math.max(x0, x1),
                (float) Math.max(y0, y1), argb);
    }

    @Override
    public void fill(float x0, float y0, float x1, float y1, int argb) {
        this.fillQuad(x0, y0, x0, y1, x1, y1, x1, y0, argb, argb, argb, argb);
    }

    @Override
    public void fillAcross(int x0, int y0, int x1, int y1, int leftArgb, int rightArgb) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        this.fillAcross((float) x0, (float) y0, (float) x1, (float) y1, leftArgb, rightArgb);
    }

    @Override
    public void fillAcross(float x0, float y0, float x1, float y1, int leftArgb, int rightArgb) {
        this.fillQuad(x0, y0, x0, y1, x1, y1, x1, y0, leftArgb, leftArgb, rightArgb, rightArgb);
    }

    @Override
    public void drawText(String text, int x, int y, int argb) {
        this.drawText(text, x, y, argb, true);
    }

    @Override
    public void drawTextFlat(String text, int x, int y, int argb) {
        this.drawText(text, x, y, argb, false);
    }

    @Override
    public void drawText(String text, float x, float y, int argb) {
        this.drawText(text, x, y, argb, true);
    }

    @Override
    public void drawTextFlat(String text, float x, float y, int argb) {
        this.drawText(text, x, y, argb, false);
    }

    private void drawText(String text, float x, float y, int argb, boolean shadow) {
        // Below 4 the game takes the ink for one without an alpha and draws it whole.
        if (argb >>> 24 < 4 || text.isEmpty()) {
            return;
        }
        this.flush();
        GlStateManager.enableBlend();
        GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.pushMatrix();
        float[] at = this.pose;
        if (at[1] == 0 && at[2] == 0) {
            GlStateManager.translatef(at[0] * x + at[4], at[3] * y + at[5], 0);
            GlStateManager.scalef(at[0], at[3], 1);
        } else {
            MATRIX.clear();
            MATRIX.put(new float[] {at[0], at[1], 0, 0, at[2], at[3], 0, 0, 0, 0, 1, 0, at[4], at[5], 0, 1});
            MATRIX.flip();
            GlStateManager.multMatrix(MATRIX);
            GlStateManager.translatef(x, y, 0);
        }
        this.font.draw(text, 0, 0, argb, shadow);
        GlStateManager.popMatrix();
        GlStateManager.color4f(1, 1, 1, 1);
    }

    private void forgetIfReloaded() {
        boolean now = this.font.getUnicode();
        if (remeasure || now != unicode) {
            remeasure = false;
            unicode = now;
            WIDTHS.clear();
            Part.remeasureAll();
        }
    }

    @Override
    public int measureText(String text) {
        this.forgetIfReloaded();
        Integer known = WIDTHS.get(text);
        if (known != null) {
            return known;
        }
        if (WIDTHS.size() >= MOST_WIDTHS) {
            WIDTHS.clear();
        }
        int width = this.font.getWidth(text);
        WIDTHS.put(text, width);
        return width;
    }

    @Override
    public String clip(String text, int width) {
        if (this.measureText(text) <= width) {
            return text;
        }
        return this.font.trim(text, Math.max(0, width));
    }

    private void drawTexture(Identifier texture, float x, float y, float width, float height, float u0, float v0,
            float u1, float v1, int argb) {
        this.flush();
        Minecraft.getInstance().getTextureManager().bind(texture);
        this.blend();
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuffer();
        buffer.begin(QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        this.corner(buffer, x, y, u0, v0, argb);
        this.corner(buffer, x, y + height, u0, v1, argb);
        this.corner(buffer, x + width, y + height, u1, v1, argb);
        this.corner(buffer, x + width, y, u1, v0, argb);
        tesselator.end();
        this.unblend();
    }

    private void corner(BufferBuilder buffer, float x, float y, float u, float v, int argb) {
        float[] at = this.pose;
        buffer.vertex(at[0] * x + at[2] * y + at[4], at[1] * x + at[3] * y + at[5], 0).texture(u, v)
                .color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).nextVertex();
    }

    private static final Map<String, Identifier> ICONS = new HashMap<>();

    @Override
    public void drawIcon(String name, int x, int y, int side, int argb) {
        if (argb >>> 24 == 0) {
            return;
        }
        Identifier texture = ICONS.computeIfAbsent(name, icon -> new Identifier("hotwire",
                "textures/icon/" + icon + ".png"));
        this.drawTexture(texture, x, y, side, side, 0, 0, 1, 1, argb);
    }

    private static final Identifier BUTTON_FILE = new Identifier("hotwire",
            "textures/gui/sprites/widget/button.png");
    private static final int BUTTON_WIDE = 200;
    private static final int BUTTON_TALL = 20;
    private static final int BUTTON_EDGE = 3;
    private static int slicedWide = -1;
    private static int slicedTall = -1;
    private static List<int[]> columnSlices = List.of();
    private static List<int[]> rowSlices = List.of();

    @Override
    public void drawButtonTexture(int x, int y, int width, int height, float alpha) {
        if (alpha <= 0 || width <= 0 || height <= 0) {
            return;
        }
        if (width != slicedWide) {
            columnSlices = Shapes.nineSlices(width, BUTTON_WIDE, BUTTON_EDGE, BUTTON_WIDE);
            slicedWide = width;
        }
        if (height != slicedTall) {
            rowSlices = Shapes.nineSlices(height, BUTTON_TALL, BUTTON_EDGE, BUTTON_TALL);
            slicedTall = height;
        }
        this.flush();
        Minecraft.getInstance().getTextureManager().bind(BUTTON_FILE);
        this.blend();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuffer();
        buffer.begin(QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        List<int[]> columns = columnSlices;
        int[] under = this.tintEdge(x, y, columns, alpha);
        for (int[] row : rowSlices) {
            float top = y + row[0];
            float bottom = top + row[1];
            int[] above = under;
            under = this.tintEdge(x, bottom, columns, alpha);
            float v0 = row[2] / (float) BUTTON_TALL;
            float v1 = (row[2] + row[1]) / (float) BUTTON_TALL;
            for (int i = 0; i < columns.size(); i++) {
                int[] column = columns.get(i);
                float left = x + column[0];
                float right = left + column[1];
                float u0 = column[2] / (float) BUTTON_WIDE;
                float u1 = (column[2] + column[1]) / (float) BUTTON_WIDE;
                this.corner(buffer, left, top, u0, v0, above[i]);
                this.corner(buffer, left, bottom, u0, v1, under[i]);
                this.corner(buffer, right, bottom, u1, v1, under[i + 1]);
                this.corner(buffer, right, top, u1, v0, above[i + 1]);
            }
        }
        tesselator.end();
        this.unblend();
    }

    @Override
    public void drawStars(int x0, int y0, int x1, int y1, float alpha) {
        float[] at = this.pose;
        float left = at[0] * x0 + at[4];
        float top = at[3] * y0 + at[5];
        float right = at[0] * x1 + at[4];
        float bottom = at[3] * y1 + at[5];
        Starfield.paint(Math.min(left, right), Math.min(top, bottom), Math.max(left, right), Math.max(top, bottom),
                this.guiScale, alpha, this::star);
    }

    private void star(float x0, float y0, float x1, float y1, int argb) {
        this.cornerOnScreen(x0, y0, argb);
        this.cornerOnScreen(x0, y1, argb);
        this.cornerOnScreen(x1, y1, argb);
        this.cornerOnScreen(x1, y0, argb);
        this.drawn++;
    }

    private int[] tintEdge(float x, float y, List<int[]> columns, float alpha) {
        int[] tints = new int[columns.size() + 1];
        tints[0] = this.tintAt(x, y, alpha);
        for (int i = 0; i < columns.size(); i++) {
            tints[i + 1] = this.tintAt(x + columns.get(i)[0] + columns.get(i)[1], y, alpha);
        }
        return tints;
    }

    private int tintAt(float x, float y, float alpha) {
        float u = (this.pose[0] * x + this.pose[4]) / this.guiWide;
        float v = (this.pose[3] * y + this.pose[5]) / this.guiTall;
        return Colors.fade(Palette.tintAt(u, v), alpha);
    }

    private static final float FACE = 8 / 64f;
    private static final float HAT = 40 / 64f;

    @Override
    public boolean drawFace(UUID player, int x, int y, int side) {
        ClientPlayNetworkHandler connection = Spellings.findConnection();
        PlayerInfo info = connection == null ? null : connection.getOnlinePlayer(player);
        if (info == null) {
            return false;
        }
        Identifier skin = info.getSkinTexture();
        this.drawTexture(skin, x, y, side, side, FACE, FACE, FACE * 2, FACE * 2, WHITE);
        this.drawTexture(skin, x, y, side, side, HAT, FACE, HAT + FACE, FACE * 2, WHITE);
        return true;
    }

    @Override
    public boolean drawImage(Canvas.Image image, int x, int y, int width, int height, float alpha) {
        if (alpha <= 0) {
            return false;
        }
        double scale = this.guiScale;
        long began = System.nanoTime();
        boolean mayMake = this.making < MAKING_BUDGET_NANOS;
        @Nullable Identifier texture = switch (image) {
            case ModIcons.Icon icon -> icon.findTexture((int) Math.round(width * scale), scale, mayMake);
            case Picture picture -> picture.findTexture((int) Math.round(width * scale),
                    (int) Math.round(height * scale), mayMake);
            default -> null;
        };
        this.making += System.nanoTime() - began;
        if (texture == null) {
            return false;
        }
        int tint = (Math.round(Math.min(1, alpha) * 255) << 24) | 0xFFFFFF;
        this.drawTexture(texture, x, y, width, height, 0, 0, 1, 1, tint);
        return true;
    }

    // A clip is kept in the window's own pixels, from its top left corner: left, top, right, bottom.
    @Override
    public void pushClip(int x0, int y0, int x1, int y1) {
        this.flush();
        float[] at = this.pose;
        int left = Math.round((at[0] * x0 + at[4]) * this.guiScale);
        int top = Math.round((at[3] * y0 + at[5]) * this.guiScale);
        int right = Math.round((at[0] * x1 + at[4]) * this.guiScale);
        int bottom = Math.round((at[3] * y1 + at[5]) * this.guiScale);
        int[] outer = this.clips.peekLast();
        if (outer == null) {
            outer = new int[] {0, 0, Minecraft.getInstance().width, this.shownTall};
        }
        left = Math.clamp(left, outer[0], outer[2]);
        top = Math.clamp(top, outer[1], outer[3]);
        this.clips.addLast(new int[] {left, top, Math.clamp(right, left, outer[2]),
                Math.clamp(bottom, top, outer[3])});
        this.scissor();
    }

    @Override
    public void popClip() {
        this.flush();
        this.clips.pollLast();
        this.scissor();
    }

    private void scissor() {
        int[] clip = this.clips.peekLast();
        if (clip == null) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            return;
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(clip[0], this.shownTall - clip[3], clip[2] - clip[0], clip[3] - clip[1]);
    }

    private void pushPose() {
        this.poses.addLast(this.pose);
        this.pose = this.pose.clone();
    }

    private void translate(float dx, float dy) {
        float[] at = this.pose;
        at[4] += at[0] * dx + at[2] * dy;
        at[5] += at[1] * dx + at[3] * dy;
    }

    @Override
    public void pushScale(float scale, float centerX, float centerY) {
        this.pushScale(scale, scale, centerX, centerY);
    }

    @Override
    public void pushScale(float scaleX, float scaleY, float centerX, float centerY) {
        this.pushPose();
        this.translate(centerX, centerY);
        this.pose[0] *= scaleX;
        this.pose[1] *= scaleX;
        this.pose[2] *= scaleY;
        this.pose[3] *= scaleY;
        this.translate(-centerX, -centerY);
    }

    @Override
    public void pushTurn(float radians, float centerX, float centerY) {
        this.pushPose();
        this.translate(centerX, centerY);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        float[] at = this.pose;
        float right = at[0] * cos + at[2] * sin;
        float down = at[1] * cos + at[3] * sin;
        at[2] = at[2] * cos - at[0] * sin;
        at[3] = at[3] * cos - at[1] * sin;
        at[0] = right;
        at[1] = down;
        this.translate(-centerX, -centerY);
    }

    @Override
    public void pushShift(float dx, float dy) {
        this.pushPose();
        this.translate(dx, dy);
    }

    @Override
    public void popShift() {
        this.popScale();
    }

    @Override
    public int getRight() {
        return (int) Math.floor((this.guiWide - this.pose[4]) / this.pose[0]);
    }

    @Override
    public int getBottom() {
        return (int) Math.floor((this.guiTall - this.pose[5]) / this.pose[3]);
    }

    @Override
    public float getGuiScale() {
        return this.guiScale;
    }

    @Override
    public void popScale() {
        float[] before = this.poses.pollLast();
        if (before != null) {
            this.pose = before;
        }
    }
}
