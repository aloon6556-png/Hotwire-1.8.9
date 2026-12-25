package dev.moon.hotwire.fabric.version;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.opengl.GL11;

/** Puts back what a frame that threw left as it was, and shows as much of it as was drawn. */
public final class Frames {
    private static final int[] TEXTURE_UNITS = {GLX.GL_TEXTURE1, GLX.GL_TEXTURE0};

    private Frames() {
    }

    public static void resetStaged(Minecraft game) {
        if (GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0) {
            GL11.glEndList();
        }
        BufferBuilder buffer = Tesselator.getInstance().getBuffer();
        try {
            buffer.end();
        } catch (IllegalStateException notBuilding) {
            // The throw was not between a shape's begin and its end.
        }
        buffer.clear();
        buffer.offset(0, 0, 0);
        if (GLX.openGl21) {
            GLX.useProgram(0);
        }
        if (GLX.useVbo()) {
            GLX.bindBuffer(GLX.GL_ARRAY_BUFFER, 0);
        }
        resetVertexArrays();
        resetStacks();
        resetState();
        game.profiler.reset();
    }

    private static void resetVertexArrays() {
        for (int unit : TEXTURE_UNITS) {
            GLX.clientActiveTexture(unit);
            GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        }
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
    }

    private static void resetStacks() {
        for (int left = GL11.glGetInteger(GL11.GL_ATTRIB_STACK_DEPTH); left > 0; left--) {
            GlStateManager.popAttributes();
        }
        for (int unit : TEXTURE_UNITS) {
            GlStateManager.activeTexture(unit);
            resetStack(GL11.GL_TEXTURE, GL11.GL_TEXTURE_STACK_DEPTH);
        }
        resetStack(GL11.GL_PROJECTION, GL11.GL_PROJECTION_STACK_DEPTH);
        resetStack(GL11.GL_MODELVIEW, GL11.GL_MODELVIEW_STACK_DEPTH);
    }

    private static void resetStack(int matrix, int depth) {
        GlStateManager.matrixMode(matrix);
        for (int left = GL11.glGetInteger(depth); left > 1; left--) {
            GlStateManager.popMatrix();
        }
        GlStateManager.loadIdentity();
    }

    // The game passes on only what differs from what it last set, and a popped attribute or a mod's own call may have
    // changed it since: each is set to something else first.
    private static void resetState() {
        GlStateManager.activeTexture(GLX.GL_TEXTURE1);
        GlStateManager.enableTexture();
        GlStateManager.disableTexture();
        GlStateManager.activeTexture(GLX.GL_TEXTURE0);
        GlStateManager.disableTexture();
        GlStateManager.enableTexture();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.disableDepthTest();
        GlStateManager.enableDepthTest();
        GlStateManager.depthFunc(GL11.GL_ALWAYS);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(false);
        GlStateManager.depthMask(true);
        GlStateManager.disableAlphaTest();
        GlStateManager.enableAlphaTest();
        GlStateManager.alphaFunc(GL11.GL_ALWAYS, 0);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        GlStateManager.enableBlend();
        GlStateManager.disableBlend();
        GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableCull();
        GlStateManager.enableCull();
        GlStateManager.cullFace(GL11.GL_FRONT);
        GlStateManager.cullFace(GL11.GL_BACK);
        GlStateManager.enableLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableColorMaterial();
        GlStateManager.disableColorMaterial();
        GlStateManager.enableFog();
        GlStateManager.disableFog();
        GlStateManager.enableColorLogicOp();
        GlStateManager.disableColorLogicOp();
        GlStateManager.enablePolygonOffset();
        GlStateManager.disablePolygonOffset();
        GlStateManager.enableRescaleNormal();
        GlStateManager.disableRescaleNormal();
        GlStateManager.colorMask(false, false, false, false);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.clearColor();
        GlStateManager.color4f(1, 1, 1, 1);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
    }

    /** Shows the frame as far as it was drawn, and reads the window's events, without which it counts as hung. */
    public static void endOnSurface(Minecraft game) {
        RenderTarget drawn = game.getRenderTarget();
        drawn.unbindWrite();
        GlStateManager.pushMatrix();
        try {
            drawn.draw(game.width, game.height);
        } finally {
            GlStateManager.popMatrix();
            game.updateDisplay();
        }
    }
}
