package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
//? if >=26.1 {
/*import net.minecraft.client.renderer.rendertype.RenderTypes;
*///?} else {
import net.minecraft.client.renderer.RenderType;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.to0pa.npc_assembler.client.impl.ScreenOverlays;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The editor's "Choose position" mode: the editor closes and a free camera leaves the player's head, behind a
 * blueprint overlay, with a blue outline on the targeted block. Clicking a block hands it to the callback and
 * reopens the editor. Escape cancels.
 * <p>
 * Everything is client side: the camera is an entity that is never added to the level, and vanilla stops sending
 * the player's position while it isn't the camera, so the server only sees a player standing still.
 */
@ApiStatus.Internal
public final class PositionPicker {
    /** How far blocks can be picked. */
    public static final double REACH = 64.0;
    private static final double FLY_SPEED = 0.5;
    private static final double SPRINT_FLY_SPEED = 1.5;
    private static final int HINT_Y_PERCENT = 9;
    private static final float RED = 0.25F;
    private static final float GREEN = 0.55F;
    private static final float BLUE = 1.0F;

    /** What is being picked: changes the outline and the hint. */
    public enum Mode {
        /** A spot to stand on (walk target, home): outline on the block's top face. */
        WALK("npc_assembler.editor.pick_position_hint"),
        /** A block to act on (World blocks): outline around its whole hitbox. */
        BLOCK("npc_assembler.editor.pick_block_hint");

        final String hint;

        Mode(String hint) {
            this.hint = hint;
        }
    }

    private static Mode mode = Mode.WALK;
    private static CameraType previousCameraType = CameraType.FIRST_PERSON;
    @Nullable
    private static EditorScreen editor;
    @Nullable
    private static Consumer<BlockPos> onPick;
    @Nullable
    private static PickerCamera camera;
    // a new player object means respawn or another world: picking ends
    @Nullable
    private static LocalPlayer owner;

    private PositionPicker() {}

    public static boolean isActive() {
        return editor != null;
    }

    /** Whether the blueprint overlay takes the place of the HUD right now. */
    public static boolean replacesHud() {
        Minecraft mc = Minecraft.getInstance();
        return editor != null && mc.screen == null && !mc.options.hideGui;
    }

    /**
     * Closes the editor and starts picking. onPick gets the clicked block, then the editor reopens.
     */
    static void start(EditorScreen screen, Mode pickMode, Consumer<BlockPos> pick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }

        PickerCamera view = new PickerCamera(mc.level, player);
        editor = screen;
        mode = pickMode;
        onPick = pick;
        camera = view;
        owner = player;
        previousCameraType = mc.options.getCameraType();
        mc.setScreen(null);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(view);
        //? if <26.1 {
        mc.gameRenderer.setRenderHand(false); // done by HandRenderMixin on newer versions
        //?}
        drainClicks(mc);
    }

    /**
     * Start of every client tick, before Minecraft handles its key bindings: moves the camera, and a left or
     * right click picks the targeted block.
     */
    public static void tick(Minecraft mc) {
        PickerCamera view = camera;
        if (editor == null || view == null) {
            return;
        }

        if (mc.player != owner || mc.level != view.level() || owner == null || !owner.isAlive()) {
            stop(mc);
            return;
        }

        view.rememberPosition();
        boolean clicked = drainClicks(mc);
        if (mc.screen != null) {
            return; // chat, pause menu... picking resumes when it closes
        }

        move(mc.options, view);
        if (!clicked) {
            return;
        }

        HitResult hit = view.pick(REACH, 1.0F, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            EditorScreen screen = editor;
            Consumer<BlockPos> pick = onPick;
            stop(mc);
            if (pick != null) {
                pick.accept(blockHit.getBlockPos());
            }

            reopen(mc, screen);
        }
    }

    /**
     * Mouse movement while picking. True when it turned the camera, so the player must not turn.
     */
    public static boolean turnCamera(double yRot, double xRot) {
        PickerCamera view = camera;
        if (view == null) {
            return false;
        }

        view.turn(yRot, xRot);
        return true;
    }

    /**
     * Escape while picking: back to the editor without changing anything.
     */
    public static void cancel() {
        Minecraft mc = Minecraft.getInstance();
        EditorScreen screen = editor;
        stop(mc);
        reopen(mc, screen);
    }

    // Creative style flying through everything.
    private static void move(Options options, PickerCamera view) {
        Vec3 input = new Vec3(axis(options.keyLeft.isDown(), options.keyRight.isDown()), 0,
                axis(options.keyUp.isDown(), options.keyDown.isDown()));
        if (input.lengthSqr() > 1) {
            input = input.normalize();
        }

        double speed = options.keySprint.isDown() ? SPRINT_FLY_SPEED : FLY_SPEED;
        Vec3 step = input.yRot(-view.getYRot() * Mth.DEG_TO_RAD)
                .add(0, axis(options.keyJump.isDown(), options.keyShift.isDown()), 0)
                .scale(speed);
        view.fly(step);
    }

    private static int axis(boolean positive, boolean negative) {
        return (positive ? 1 : 0) - (negative ? 1 : 0);
    }

    private static void reopen(Minecraft mc, @Nullable EditorScreen screen) {
        if (screen != null && mc.player != null) {
            mc.setScreen(screen);
            screen.rebuildInspector();
        }
    }

    private static void stop(Minecraft mc) {
        if (camera != null && mc.getCameraEntity() == camera && mc.player != null) {
            mc.setCameraEntity(mc.player);
        }

        editor = null;
        onPick = null;
        camera = null;
        owner = null;
        mc.options.setCameraType(previousCameraType);
        //? if <26.1 {
        mc.gameRenderer.setRenderHand(true);
        //?}
    }

    // Eats the presses that would act on the world, so clicking never breaks, places or uses anything.
    // True if attack or use was pressed.
    private static boolean drainClicks(Minecraft mc) {
        boolean clicked = false;
        while (mc.options.keyAttack.consumeClick()) {
            clicked = true;
        }

        while (mc.options.keyUse.consumeClick()) {
            clicked = true;
        }

        drainIgnoredClicks(mc.options.keyPickItem);
        drainIgnoredClicks(mc.options.keyDrop);
        drainIgnoredClicks(mc.options.keySwapOffhand);
        drainIgnoredClicks(mc.options.keyTogglePerspective);
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        return clicked;
    }

    @SuppressWarnings("StatementWithEmptyBody")
    private static void drainIgnoredClicks(KeyMapping key) {
        while (key.consumeClick()) {
            // discard queued clicks while picking
        }
    }

    /**
     * Replaces the HUD while picking.
     */
    public static void renderOverlay(ImDrawList drawList) {
        ScreenOverlays.render(drawList, ScreenOverlays.POSITION_PICKER);
        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        ImGuiText hint = ImGuiText.of(Component.translatable(mode.hint)).withShadow();
        float y = Math.max(4.0F * unit, displayH * HINT_Y_PERCENT / 100.0F - hint.height() / 2.0F);
        hint.draw(drawList, (displayW - hint.width()) / 2.0F, y);
    }

    /**
     * Called while the level renders: outlines the block the camera looks at with a blue rectangle on its top
     * face, or (Mode.BLOCK) around its whole hitbox.
     */
    public static void renderOutline(PoseStack poseStack, MultiBufferSource buffers, Vec3 cameraPos) {
        Minecraft mc = Minecraft.getInstance();
        PickerCamera view = camera;
        if (view == null || mc.level == null) {
            return;
        }

        //? if >=1.21 {
        //~ if >=26.1 'getTimer' -> 'getDeltaTracker'
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        //?} else {
        /*float partialTick = mc.getFrameTime();
        *///?}
        HitResult hit = view.pick(REACH, partialTick, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockPos pos = blockHit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        VoxelShape shape = state.getShape(mc.level, pos, CollisionContext.of(view));
        if (shape.isEmpty()) {
            shape = Shapes.block();
        }

        //~ if >=26.1 'RenderType.' -> 'RenderTypes.'
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (mode == Mode.BLOCK) {
            double offsetX = pos.getX() - cameraPos.x;
            double offsetY = pos.getY() - cameraPos.y;
            double offsetZ = pos.getZ() - cameraPos.z;
            shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
                float dx = (float) (x2 - x1);
                float dy = (float) (y2 - y1);
                float dz = (float) (z2 - z1);
                float length = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (length > 0) {
                    line(poseStack, lines, (float) (x1 + offsetX), (float) (y1 + offsetY), (float) (z1 + offsetZ),
                            (float) (x2 + offsetX), (float) (y2 + offsetY), (float) (z2 + offsetZ),
                            dx / length, dy / length, dz / length);
                }
            });
            return;
        }

        AABB box = shape.bounds();
        float x1 = (float) (pos.getX() + box.minX - cameraPos.x);
        float x2 = (float) (pos.getX() + box.maxX - cameraPos.x);
        float z1 = (float) (pos.getZ() + box.minZ - cameraPos.z);
        float z2 = (float) (pos.getZ() + box.maxZ - cameraPos.z);
        float y = (float) (pos.getY() + box.maxY + 0.003 - cameraPos.y);
        line(poseStack, lines, x1, y, z1, x2, y, z1, 1, 0, 0);
        line(poseStack, lines, x2, y, z1, x2, y, z2, 0, 0, 1);
        line(poseStack, lines, x2, y, z2, x1, y, z2, -1, 0, 0);
        line(poseStack, lines, x1, y, z2, x1, y, z1, 0, 0, -1);
    }

    private static void line(PoseStack poseStack, VertexConsumer lines, float x1, float y1, float z1, float x2, float y2, float z2,
                             float nx, float ny, float nz) {
        PoseStack.Pose pose = poseStack.last();
        //? if >=26.1 {
        /*float width = Minecraft.getInstance().getWindow().getAppropriateLineWidth();
        lines.addVertex(pose, x1, y1, z1).setColor(RED, GREEN, BLUE, 1.0F).setNormal(pose, nx, ny, nz).setLineWidth(width);
        lines.addVertex(pose, x2, y2, z2).setColor(RED, GREEN, BLUE, 1.0F).setNormal(pose, nx, ny, nz).setLineWidth(width);
        *///?} elif >=1.21 {
        lines.addVertex(pose, x1, y1, z1).setColor(RED, GREEN, BLUE, 1.0F).setNormal(pose, nx, ny, nz);
        lines.addVertex(pose, x2, y2, z2).setColor(RED, GREEN, BLUE, 1.0F).setNormal(pose, nx, ny, nz);
        //?} else {
        /*lines.vertex(pose.pose(), x1, y1, z1).color(RED, GREEN, BLUE, 1.0F).normal(pose.normal(), nx, ny, nz).endVertex();
        lines.vertex(pose.pose(), x2, y2, z2).color(RED, GREEN, BLUE, 1.0F).normal(pose.normal(), nx, ny, nz).endVertex();
        *///?}
    }
}
