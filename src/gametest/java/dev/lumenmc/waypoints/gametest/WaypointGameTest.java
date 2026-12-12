package dev.lumenmc.waypoints.gametest;

import dev.lumenmc.waypoints.LumenWaypointsClient;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.ui.dialog.ItemPicker;
import dev.lumenmc.ui.dialog.ConfirmDialog;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.config.ConfigScreen;
import dev.lumenmc.waypoints.gui.OptionsScreen;
import dev.lumenmc.waypoints.gui.WaypointEditScreen;
import dev.lumenmc.waypoints.gui.WaypointListScreen;
import dev.lumenmc.waypoints.share.ChatShare;
import dev.lumenmc.waypoints.share.ShareText;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

public class WaypointGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(40);

            context.runOnClient(mc -> {
                Waypoint a = LumenWaypointsClient.createHere("Home base");
                a.x += 8;
                a.z += 20;
                a.color = 0x55FF55;
                a.icon = "★";
                WaypointStore.get().add(a);
                Waypoint b = LumenWaypointsClient.createHere("Mine");
                b.x -= 30;
                b.z += 5;
                b.color = 0xFF5555;
                WaypointStore.get().add(b);
            });
            context.waitTicks(10);
            context.takeScreenshot("1-world-with-waypoints");

            // Item icons in the world, then through-blocks switches.
            context.runOnClient(mc -> {
                Waypoint c = LumenWaypointsClient.createHere("Diamond stash");
                c.x += 3;
                c.z += 12;
                c.color = 0x55FFFF;
                c.item = "minecraft:diamond";
                WaypointStore.get().add(c);
                Waypoint d = LumenWaypointsClient.createHere("Furnace");
                d.x -= 6;
                d.z += 14;
                d.color = 0xFFAA00;
                d.item = "minecraft:furnace";
                WaypointStore.get().add(d);
            });
            context.waitTicks(10);
            context.takeScreenshot("1b-item-icons");

            context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 6f));
            context.waitTicks(3);
            context.takeScreenshot("1a-yaw-shifted");
            context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() - 6f));
            context.waitTicks(3);
            for (var level : ModConfig.Boldness.values()) {
                context.runOnClient(mc -> ModConfig.get().textBoldness = level);
                context.waitTicks(3);
                context.takeScreenshot("1b-" + level.name().toLowerCase());
            }
            context.runOnClient(mc -> {
                ModConfig.get().textBoldness = ModConfig.Boldness.NORMAL;
                ModConfig.get().showDistance = false;
                ModConfig.get().iconScale = 2.0f;
            });
            context.waitTicks(3);
            context.takeScreenshot("1b-nodist-bigicon");
            context.runOnClient(mc -> {
                ModConfig.get().showDistance = true;
                ModConfig.get().iconScale = 1.0f;
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
            context.waitTicks(3);
            context.takeScreenshot("1b-f1-hidden");
            context.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
            context.waitTicks(3);
            context.runOnClient(mc -> {
                ModConfig.get().showCoordsInLabel = true;
                ModConfig.get().hideNearbyDistance = 15;
            });
            context.waitTicks(5);
            context.takeScreenshot("1c-options-applied");
            context.runOnClient(mc -> {
                ModConfig.get().showCoordsInLabel = false;
                ModConfig.get().hideNearbyDistance = 0;
            });

            context.runOnClient(mc -> mc.setScreenAndShow(OptionsScreen.create(null)));
            context.waitForScreen(ConfigScreen.class);
            context.takeScreenshot("1d-options");
            context.runOnClient(mc -> mc.setScreenAndShow(new ItemPicker(null, id -> { })));
            context.waitForScreen(ItemPicker.class);
            context.takeScreenshot("1e-item-picker");
            context.runOnClient(mc -> mc.setScreenAndShow(null));
            context.waitTicks(3);

            // Chat share: simulate receiving a token and see the clickable offer.
            context.runOnClient(mc -> {
                Waypoint shared = new Waypoint("Shared spot", 100, 70, 100, "minecraft:overworld");
                ChatShare.offer(ShareText.find(ShareText.encode(shared)));
            });
            context.waitTicks(5);
            context.takeScreenshot("2-chat-offer");

            // A waypoint in another dimension must not show up here.
            context.runOnClient(mc -> {
                Waypoint far = new Waypoint("Elsewhere in the End", 5, 70, 5, "minecraft:the_end");
                WaypointStore.get().add(far);
            });
            context.runOnClient(mc -> {
                var folder = WaypointStore.get().addFolder("Mining", "minecraft:overworld");
                var ws = WaypointStore.get().waypoints();
                for (Waypoint w : ws) {
                    if (w.name.equals("Mine") || w.name.equals("Furnace")) w.folderId = folder.id;
                    if (w.name.equals("Furnace")) w.visible = false;
                }
                WaypointStore.get().save();
            });
            context.runOnClient(mc -> mc.setScreenAndShow(WaypointListScreen.create()));
            context.waitForScreen(ListScreen.class);
            context.takeScreenshot("3-list");
            // Folder manager.
            context.runOnClient(mc -> mc.setScreenAndShow(dev.lumenmc.waypoints.gui.FolderManagerScreen.create(mc.gui.screen())));
            context.waitForScreen(ListScreen.class);
            context.takeScreenshot("3d-folder-manager");
            context.runOnClient(mc -> mc.setScreenAndShow(WaypointListScreen.create()));
            context.waitForScreen(ListScreen.class);
            context.runOnClient(mc -> mc.setScreenAndShow(new ConfirmDialog(mc.gui.screen(),
                    net.minecraft.network.chat.Component.literal("Confirm"),
                    net.minecraft.network.chat.Component.literal("Delete \"Home base\"?"),
                    net.minecraft.network.chat.Component.literal("Delete"), true, () -> {})));
            context.waitForScreen(ConfirmDialog.class);
            context.takeScreenshot("3b-confirm");

            context.runOnClient(mc -> mc.setScreenAndShow(new WaypointEditScreen(mc.gui.screen(),
                    LumenWaypointsClient.createHere("New"), true)));
            context.waitForScreen(WaypointEditScreen.class);
            context.takeScreenshot("4-edit");

            context.runOnClient(mc -> mc.setScreenAndShow(null));
            context.waitTicks(5);

            // The clickable "[+ Add]" runs this command.
            context.runOnClient(mc -> mc.getConnection().sendCommand("lumenui waypoints addshared "
                    + ShareText.encode(new Waypoint("Shared spot", 100, 70, 100, "minecraft:overworld"))));
            context.waitTicks(5);
            if (WaypointStore.get().waypoints().size() != 6) {
                throw new AssertionError("addshared failed, have " + WaypointStore.get().waypoints().size());
            }
            // Sharing again must not duplicate.
            context.runOnClient(mc -> mc.getConnection().sendCommand("lumenui waypoints addshared "
                    + ShareText.encode(new Waypoint("Shared spot", 100, 70, 100, "minecraft:overworld"))));
            context.waitTicks(5);
            if (WaypointStore.get().waypoints().size() != 6) {
                throw new AssertionError("duplicate added");
            }
            context.runOnClient(mc -> mc.getConnection().sendCommand("lumenui waypoints add Cmd spot"));
            context.waitTicks(5);
            if (WaypointStore.get().findByName("Cmd spot").isEmpty()) {
                throw new AssertionError("add command failed");
            }
            context.runOnClient(mc -> mc.getConnection().sendCommand("lumenui waypoints addat 120 64 -300 Far away"));
            context.waitTicks(5);
            var far = WaypointStore.get().findByName("Far away");
            if (far.isEmpty() || far.get().x != 120 || far.get().y != 64 || far.get().z != -300) {
                throw new AssertionError("addat command failed");
            }
            context.runOnClient(mc -> mc.setScreenAndShow(WaypointListScreen.create()));
            context.waitForScreen(ListScreen.class);
            context.takeScreenshot("3c-list-final");
            context.runOnClient(mc -> mc.setScreenAndShow(null));
            context.waitTicks(3);
            context.runOnClient(mc -> mc.getConnection().sendCommand("lumenui waypoints export"));
            context.waitTicks(5);
            context.runOnClient(mc -> mc.getConnection().sendCommand("lumenui waypoints remove Cmd spot"));
            context.waitTicks(5);
            if (WaypointStore.get().findByName("Cmd spot").isPresent()) {
                throw new AssertionError("remove command failed");
            }
            context.takeScreenshot("5-final");
        }
    }

    private static void click(net.minecraft.client.Minecraft mc, double x, double y) {
        var ev = new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(
                com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
        mc.gui.screen().mouseClicked(ev, false);
        mc.gui.screen().mouseReleased(ev);
    }
}
