package dev.lumenmc.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.waypoints.command.WaypointCommands;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.render.WaypointRenderer;
import dev.lumenmc.waypoints.share.ChatShare;
import dev.lumenmc.waypoints.share.ShareText;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

public class LumenWaypointsClient implements ClientModInitializer {
    public static final String MOD_ID = "lumenwaypoints";

    private static KeyMapping openKey;
    private static KeyMapping quickAddKey;
    private static KeyMapping flyLookedKey;
    private static boolean openRequested;

    @Override
    public void onInitializeClient() {
        ModConfig.load();
        dev.lumenmc.waypoints.remote.RemoteWaypoints.get().reloadPrefs();
        dev.lumenmc.waypoints.client.ClientNet.init();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lumenwaypoints.open", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
        quickAddKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lumenwaypoints.quick_add", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(),
                        category));
        flyLookedKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenwaypoints.fly_looked",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientTickEvents.END_CLIENT_TICK.register(LumenWaypointsClient::onTick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> WaypointStore.get().load(worldKey(client)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> WaypointStore.get().unload());
        LevelRenderEvents.COLLECT_SUBMITS.register(WaypointRenderer::render);
        ClientCommandRegistrationCallback.EVENT.register(
                (dispatcher, buildContext) -> WaypointCommands.register(dispatcher));

        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
            Minecraft mc = Minecraft.getInstance();
            if (sender != null && mc.player != null && sender.id().equals(mc.player.getUUID())) {
                return;
            }
            ShareText.Found found = ShareText.find(message.getString());
            if (found != null) {
                ChatShare.offer(found);
            }
        });
        // System messages (servers that restyle chat send it this way) get the button on the same line.
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            ShareText.Found found = overlay ? null : ShareText.find(message.getString());
            return found == null ? message : Component.empty().append(message)
                    .append(Component.literal(" ")).append(ChatShare.addButton(found.text()));
        });
    }

    /** Opens the list screen on the next tick (commands run while the chat screen is still closing). */
    public static void requestOpenScreen() {
        openRequested = true;
    }

    private static void onTick(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        if (openRequested) {
            openRequested = false;
            dev.lumenmc.waypoints.gui.UiGate.openList();
        }
        while (openKey.consumeClick()) {
            if (mc.gui.screen() == null) dev.lumenmc.waypoints.gui.UiGate.openList();
        }
        while (flyLookedKey.consumeClick()) {
            if (mc.gui.screen() == null) flyToLooked(mc);
        }
        while (quickAddKey.consumeClick()) {
            if (mc.gui.screen() == null && WaypointStore.get().isLoaded()) {
                Waypoint w = createHere("Waypoint " + (WaypointStore.get().waypoints().size() + 1));
                WaypointStore.get().add(w);
                mc.player.sendSystemMessage(Component.literal("[LumenWaypoints] " + Tr.s("ui.saved", w.name)));
            }
        }
    }

    /** Starts a flight to the waypoint (needs a flight mod such as OpenAutopilot); false if none is installed. */
    public static boolean flyTo(Waypoint w) {
        Minecraft mc = Minecraft.getInstance();
        var fc = dev.lumenmc.waypoints.api.FlightControllers.get();
        if (fc.isEmpty() || mc.player == null) {
            if (mc.player != null) mc.player.sendSystemMessage(Component.literal(Tr.s("ui.no_flight_mod")));
            return false;
        }
        fc.get().flyTo(w.name, w.x, w.z);
        return true;
    }

    /** Flies to the waypoint closest to the crosshair (within 12 degrees), in the current dimension. */
    private static void flyToLooked(Minecraft mc) {
        var look = mc.player.getLookAngle();
        String dim = mc.level.dimension().identifier().toString();
        Waypoint best = null;
        double bestAngle = Math.toRadians(12);
        var candidates = new java.util.ArrayList<>(WaypointStore.get().waypoints());
        candidates.addAll(dev.lumenmc.waypoints.remote.RemoteWaypoints.get().visibleAsWaypoints());
        for (Waypoint w : candidates) {
            if (!w.dimension.equals(dim)) continue;
            double dx = w.x + 0.5 - mc.player.getX(), dy = w.y + 0.5 - mc.player.getEyeY(), dz = w.z + 0.5 - mc.player.getZ();
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1) continue;
            double angle = Math.acos(Math.max(-1, Math.min(1, (dx * look.x + dy * look.y + dz * look.z) / len)));
            if (angle < bestAngle) {
                bestAngle = angle;
                best = w;
            }
        }
        if (best == null) {
            mc.player.sendSystemMessage(Component.literal(Tr.s("ui.no_waypoint_in_sight")));
            return;
        }
        flyTo(best);
    }

    public static Waypoint createHere(String name) {
        Minecraft mc = Minecraft.getInstance();
        String dimension = mc.level != null ? mc.level.dimension().identifier().toString() : Dimensions.OVERWORLD;
        Waypoint w = new Waypoint(name, mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ(), dimension);
        w.color = Waypoint.COLORS[WaypointStore.get().waypoints().size() % Waypoint.COLORS.length];
        return w;
    }

    private static String worldKey(Minecraft mc) {
        String raw;
        if (mc.getSingleplayerServer() != null) {
            raw = "world_" + mc.getSingleplayerServer().getWorldData().getLevelName();
        } else if (mc.getCurrentServer() != null) {
            raw = "server_" + mc.getCurrentServer().ip;
        } else {
            raw = "unknown";
        }
        return sanitize(raw);
    }

    private static String sanitize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
    }
}
