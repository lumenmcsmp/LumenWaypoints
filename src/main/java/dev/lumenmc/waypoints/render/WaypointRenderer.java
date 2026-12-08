package dev.lumenmc.waypoints.render;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Format;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3fc;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Draws beam, block outline, floating label and item icon. */
public final class WaypointRenderer {
    private static final double MAX_LABEL_DISTANCE = 40.0;

    private WaypointRenderer() {
    }

    public static ItemStack stackFor(Waypoint w) {
        if (w.item == null) {
            return ItemStack.EMPTY;
        }
        Identifier id = Identifier.tryParse(w.item);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Optional<ItemStack> stack = BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new);
        return stack.orElse(ItemStack.EMPTY);
    }

    /** Where the label sits and how big it is. Pulled towards the camera when far away to stay readable. */
    public record Anchor(Vec3 pos, float scale) {
    }

    public static Anchor anchor(Vec3 eye, Vec3 base) {
        Vec3 toWp = base.add(0, 2.3, 0).subtract(eye);
        double length = toWp.length();
        double shown = Math.min(length, MAX_LABEL_DISTANCE);
        Vec3 pos = length > 0 ? eye.add(toWp.scale(shown / length)) : base;
        float scale = (float) (ModConfig.get().labelScale * Math.max(0.6, shown / 10.0));
        return new Anchor(pos, scale);
    }

    public static void render(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !WaypointStore.get().isLoaded() || mc.gui.hud.isHidden()) {
            return;
        }
        ModConfig config = ModConfig.get();
        String dimension = mc.level.dimension().identifier().toString();
        Camera camera = mc.gameRenderer.mainCamera();
        Vec3 eye = camera.position();

        try (var ignored = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            var all = new java.util.ArrayList<>(WaypointStore.get().waypoints());
            all.addAll(dev.lumenmc.waypoints.remote.RemoteWaypoints.get().visibleAsWaypoints());
            for (Waypoint w : all) {
                if (!w.visible) continue;
                int[] xz = Dimensions.project(w, dimension, config.convertDimensions);
                if (xz == null) continue;

                Vec3 base = new Vec3(xz[0] + 0.5, w.y, xz[1] + 0.5);
                double distance = eye.distanceTo(base);
                if (config.renderDistance > 0 && distance > config.renderDistance) continue;
                if (config.hideNearbyDistance > 0 && distance < config.hideNearbyDistance) continue;

                int argb = 0xFF000000 | w.color;
                if (config.showBlockOutline) {
                    GizmoProperties outline = Gizmos.cuboid(new BlockPos(xz[0], w.y, xz[1]), GizmoStyle.stroke(argb, 2.0f));
                    if (config.outlineThroughBlocks) outline.setAlwaysOnTop();
                }
                if (config.showBeam) {
                    Gizmos.line(base, base.add(0, 320, 0), argb, 3.0f);
                }

                Anchor anchor = anchor(eye, base);
                Vec3 pos = anchor.pos();
                float scale = anchor.scale();

                ItemStack stack = config.showIcon ? stackFor(w) : ItemStack.EMPTY;
                if (config.showLabel) {
                    String text = LabelText.build(w, stack.isEmpty(), distance, xz[0], xz[1], config);
                    submitLabel(context, camera, text, w.color, pos, scale);
                }
                if (!stack.isEmpty() && (config.iconThroughBlocks || !blocked(mc, eye, base))) {
                    submitIcon(context, mc, camera, stack, pos, scale);
                }
            }
        }
    }

    private static boolean blocked(Minecraft mc, Vec3 eye, Vec3 base) {
        var hit = mc.level.clip(new ClipContext(eye, base.add(0, 2.3, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, mc.player));
        return hit.getType() != HitResult.Type.MISS;
    }

    /** Draws the item as a flat sprite (GUI model) facing the camera, just above the label, inside the world pass. */
    private static void submitIcon(LevelRenderContext context, Minecraft mc, Camera camera, ItemStack stack, Vec3 pos, float scale) {
        ItemStackRenderState state = new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, mc.level, null, 0);
        if (state.isEmpty()) return;
        float size = ModConfig.get().iconScale * scale * 0.9f;
        Vec3 rel = pos.subtract(camera.position());
        PoseStack pose = context.poseStack();
        pose.pushPose();
        pose.translate(rel.x, rel.y, rel.z);
        pose.rotate(context.levelState().cameraRenderState.orientation);
        pose.translate(0, size * 0.9f, 0);
        pose.scale(size, size, size * 0.01f);
        state.submit(pose, context.submitNodeCollector(), 0xF000F0, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    /** Draws the label with the vanilla nametag pipeline (background plate, same render phase as player names). */
    private static void submitLabel(LevelRenderContext context, Camera camera, String text, int rgb, Vec3 pos, float scale) {
        ModConfig config = ModConfig.get();
        boolean bold = config.textBoldness != ModConfig.Boldness.NORMAL;
        Component component = Component.literal(text).withStyle(Style.EMPTY.withColor(rgb).withBold(bold));
        float size = scale * 2.5f; // anchor scale already includes the text size setting; nametags are small by default
        Vec3 rel = pos.subtract(camera.position());
        PoseStack pose = context.poseStack();
        boolean extra = config.textBoldness == ModConfig.Boldness.EXTRA;
        Vector3fc left = camera.leftVector();
        double shift = extra ? 0.0125 * size : 0;
        for (int i = 0; i < (extra ? 2 : 1); i++) {
            double dir = i == 0 ? 1 : -1;
            pose.pushPose();
            pose.translate(rel.x + left.x() * shift * dir, rel.y + left.y() * shift * dir, rel.z + left.z() * shift * dir);
            pose.scale(size, size, size);
            // The nametag adds 0.5 to the attachment height; cancel it so the label is centred on the anchor.
            context.submitNodeCollector().submitNameTag(pose, new Vec3(0, -0.5, 0), 0, component,
                    config.labelThroughBlocks, 0xF000F0, context.levelState().cameraRenderState);
            pose.popPose();
        }
    }
}
