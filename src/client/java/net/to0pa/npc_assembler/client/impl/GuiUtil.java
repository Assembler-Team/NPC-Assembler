package net.to0pa.npc_assembler.client.impl;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.opengl.GL11;

@ApiStatus.Internal
public final class GuiUtil {
    private GuiUtil() {}

    // A color everything drawn with the mod's textures is multiplied by, e.g. the gray of a palette block a narrator
    // can't use (see withTint). Code that sets the shader color for a moment goes back to it (resetShaderColor).
    private static float tintR = 1.0F;
    private static float tintG = 1.0F;
    private static float tintB = 1.0F;
    private static float tintA = 1.0F;

    public static void withTint(GuiGraphics graphics, float red, float green, float blue, float alpha, Runnable draw) {
        float prevR = tintR;
        float prevG = tintG;
        float prevB = tintB;
        float prevA = tintA;
        graphics.flush();
        tintR = red;
        tintG = green;
        tintB = blue;
        tintA = alpha;
        RenderSystem.setShaderColor(red, green, blue, alpha);
        try {
            draw.run();
        } finally {
            graphics.flush();
            tintR = prevR;
            tintG = prevG;
            tintB = prevB;
            tintA = prevA;
            RenderSystem.setShaderColor(prevR, prevG, prevB, prevA);
        }
    }

    public static void resetShaderColor() {
        RenderSystem.setShaderColor(tintR, tintG, tintB, tintA);
    }

    // a shader color for a moment, times the tint
    public static void shaderColor(float red, float green, float blue, float alpha) {
        RenderSystem.setShaderColor(red * tintR, green * tintG, blue * tintB, alpha * tintA);
    }

    // Depth the shadows are drawn at. Anything drawn in front of it hides them.
    private static float shadowFloor = -99.5F;

    // Forgets the depth of everything drawn so far, so what comes next can't be hidden behind it.
    public static void clearDepth() {
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    public static void setShadowFloorHere(GuiGraphics graphics, float delta) {
        shadowFloor = graphics.pose().last().pose().m32() + delta;
    }

    public static void setShadowFloor(float z) {
        shadowFloor = z;
    }

    // Draws draw twice: as a theme-colored shadow offset by uiShadowOffset, then normally. Textures only.
    public static void withShadow(GuiGraphics graphics, Runnable draw) {
        Theme theme = Theme.get();
        int offset = theme.uiShadowOffset;
        int color = theme.uiShadow;
        if (offset != 0 && (color >>> 24) != 0) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(offset, offset, shadowFloor - graphics.pose().last().pose().m32());
            // blending on, or the shadow's alpha is ignored and it comes out fully black
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            // all shadows sit at the same depth. With "less" the second one drawn on a spot fails
            // the depth test, so overlapping shadows don't get darker
            RenderSystem.depthFunc(GL11.GL_LESS);
            RenderSystem.setShaderColor(((color >> 16) & 0xFF) / 255F,
                    ((color >> 8) & 0xFF) / 255F, (color & 0xFF) / 255F, ((color >>> 24) / 255F) * tintA);
            draw.run();
            graphics.flush();
            resetShaderColor();
            RenderSystem.disableBlend();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            graphics.pose().popPose();
        }
        draw.run();
    }

    public static void slicedShadowed(GuiGraphics graphics, ResourceLocation tex, int x, int y, int w, int h) {
        withShadow(graphics, () -> sliced(graphics, tex, x, y, w, h));
    }

    // Nine-slice draw of a GUI texture over (x, y, w, h), like vanilla buttons (cut from the .png.mcmeta, see Slice).
    public static void sliced(GuiGraphics graphics, ResourceLocation tex, int x, int y, int w, int h) {
        Slice slice = Slice.of(tex);
        int dx = x - slice.padLeft;
        int dy = y - slice.padTop;
        int dw = w + slice.padLeft + slice.padRight;
        int dh = h + slice.padTop + slice.padBottom;
        if (dw <= 0 || dh <= 0) {
            return;
        }
        // if the area is smaller than the frame, crop the corners instead of squashing them
        int left = slice.left;
        int right = slice.right;
        if (left + right > dw) {
            left = left * dw / Math.max(1, left + right);
            right = dw - left;
        }
        int top = slice.top;
        int bottom = slice.bottom;
        if (top + bottom > dh) {
            top = top * dh / Math.max(1, top + bottom);
            bottom = dh - top;
        }
        int tw = slice.width;
        int th = slice.height;
        int cw = dw - left - right;
        int ch = dh - top - bottom;
        int srcCw = tw - slice.left - slice.right;
        int srcCh = th - slice.top - slice.bottom;
        // a fixed top-left area (such as a portrait frame) keeps its size when the texture is drawn taller:
        // those columns repeat the plain rows below the area instead of the middle band
        int fw = 0;
        if (slice.fixedWidth > 0 && slice.fixedHeight > 0 && slice.fixedWidth <= left && left == slice.left && top == slice.top && dh > th) {
            int ft = slice.fixedHeight;
            int fb = Math.min(slice.bottom, th - ft - 1);
            if (fb >= 0) {
                fw = slice.fixedWidth;
                graphics.blit(tex, dx, dy, fw, ft, 0, 0, fw, ft, tw, th);
                fill(graphics, tex, slice.stretch, dx, dy + ft, fw, dh - ft - fb, 0, ft, fw, th - ft - fb, tw, th);
                graphics.blit(tex, dx, dy + dh - fb, fw, fb, 0, th - fb, fw, fb, tw, th);
            }
        }
        graphics.blit(tex, dx + fw, dy, left - fw, top, fw, 0, left - fw, top, tw, th);
        graphics.blit(tex, dx + dw - right, dy, right, top, tw - right, 0, right, top, tw, th);
        graphics.blit(tex, dx + fw, dy + dh - bottom, left - fw, bottom, fw, th - bottom, left - fw, bottom, tw, th);
        graphics.blit(tex, dx + dw - right, dy + dh - bottom, right, bottom, tw - right, th - bottom, right, bottom, tw, th);
        fill(graphics, tex, slice.stretch, dx + left, dy, cw, top, slice.left, 0, srcCw, top, tw, th);
        fill(graphics, tex, slice.stretch, dx + left, dy + dh - bottom, cw, bottom, slice.left, th - bottom, srcCw, bottom, tw, th);
        fill(graphics, tex, slice.stretch, dx + fw, dy + top, left - fw, ch, fw, slice.top, left - fw, srcCh, tw, th);
        fill(graphics, tex, slice.stretch, dx + dw - right, dy + top, right, ch, tw - right, slice.top, right, srcCh, tw, th);
        fill(graphics, tex, slice.stretch, dx + left, dy + top, cw, ch, slice.left, slice.top, srcCw, srcCh, tw, th);
    }

    private static void fill(GuiGraphics graphics, ResourceLocation tex, boolean stretch, int x, int y, int w, int h,
                             int u, int v, int uw, int vh, int tw, int th) {
        if (w <= 0 || h <= 0 || uw <= 0 || vh <= 0) {
            return;
        }
        if (stretch) {
            graphics.blit(tex, x, y, w, h, u, v, uw, vh, tw, th);
            return;
        }
        for (int oy = 0; oy < h; oy += vh) {
            int ph = Math.min(vh, h - oy);
            for (int ox = 0; ox < w; ox += uw) {
                int pw = Math.min(uw, w - ox);
                graphics.blit(tex, x + ox, y + oy, pw, ph, u, v, pw, ph, tw, th);
            }
        }
    }

    public static void box(GuiGraphics graphics, int x, int y, int w, int h, int fill, int outline) {
        graphics.fill(x, y, x + w, y + h, outline);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    // Scales the alpha of a text color. Kept at 5 or more because the font draws colors with an
    // alpha under 4 fully opaque.
    public static int withAlpha(int argb, float alpha) {
        int scaledAlpha = (int) (((argb >>> 24) & 0xFF) * Mth.clamp(alpha, 0, 1));
        return (Math.max(scaledAlpha, 5) << 24) | (argb & 0xFFFFFF);
    }

}
