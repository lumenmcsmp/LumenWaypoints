package dev.lumenmc.waypoints.command;

import dev.lumenmc.waypoints.Tr;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lumenmc.waypoints.LumenWaypointsClient;
import dev.lumenmc.waypoints.api.FlightController;
import dev.lumenmc.waypoints.api.FlightControllers;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.share.ChatShare;
import dev.lumenmc.waypoints.share.ShareText;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/** /lumenwaypoints (alias /wp): open | add | remove | share | export | import. */
public final class WaypointCommands {
    private WaypointCommands() {
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        var root = ClientCommands.literal("lumenwaypoints")
                .executes(ctx -> {
                    LumenWaypointsClient.requestOpenScreen();
                    return 1;
                })
                .then(ClientCommands.literal("open").executes(ctx -> {
                    LumenWaypointsClient.requestOpenScreen();
                    return 1;
                }))
                .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                            Waypoint w = LumenWaypointsClient.createHere(StringArgumentType.getString(ctx, "name"));
                            WaypointStore.get().add(w);
                            ctx.getSource().sendFeedback(Component.literal(Tr.s("ui.saved", w.name)));
                            return 1;
                        })))
                .then(ClientCommands.literal("addat")
                        .then(ClientCommands.argument("x", IntegerArgumentType.integer())
                                .then(ClientCommands.argument("y", IntegerArgumentType.integer())
                                        .then(ClientCommands.argument("z", IntegerArgumentType.integer())
                                                .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                                                    Waypoint w = LumenWaypointsClient.createHere(StringArgumentType.getString(ctx, "name"));
                                                    w.x = IntegerArgumentType.getInteger(ctx, "x");
                                                    w.y = IntegerArgumentType.getInteger(ctx, "y");
                                                    w.z = IntegerArgumentType.getInteger(ctx, "z");
                                                    WaypointStore.get().add(w);
                                                    ctx.getSource().sendFeedback(Component.literal(Tr.s("ui.saved", w.name)
                                                            + " at " + w.x + ", " + w.y + ", " + w.z));
                                                    return 1;
                                                }))))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                            Optional<Waypoint> w = WaypointStore.get().findByName(StringArgumentType.getString(ctx, "name"));
                            if (w.isEmpty()) {
                                ctx.getSource().sendError(Component.literal(Tr.s("ui.no_waypoint_with_that_name")));
                                return 0;
                            }
                            WaypointStore.get().remove(w.get());
                            ctx.getSource().sendFeedback(Component.literal(Tr.s("ui.removed", w.get().name)));
                            return 1;
                        })))
                .then(ClientCommands.literal("share")
                        .then(ClientCommands.argument("name", StringArgumentType.string())
                                .executes(ctx -> share(ctx.getSource(), StringArgumentType.getString(ctx, "name"), null))
                                .then(ClientCommands.argument("player", StringArgumentType.word())
                                        .executes(ctx -> share(ctx.getSource(), StringArgumentType.getString(ctx, "name"),
                                                StringArgumentType.getString(ctx, "player"))))))
                .then(ClientCommands.literal("fly")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                            Optional<Waypoint> w = WaypointStore.get().findByName(StringArgumentType.getString(ctx, "name"));
                            if (w.isEmpty()) {
                                ctx.getSource().sendError(Component.literal(Tr.s("ui.no_waypoint_with_that_name")));
                                return 0;
                            }
                            return LumenWaypointsClient.flyTo(w.get()) ? 1 : 0;
                        })))
                .then(ClientCommands.literal("stop").executes(ctx -> {
                    FlightControllers.get().ifPresent(FlightController::stop);
                    return 1;
                }))
                .then(ClientCommands.literal("export").executes(ctx -> export(ctx.getSource())))
                .then(ClientCommands.literal("import")
                        .then(ClientCommands.argument("file", StringArgumentType.greedyString()).executes(
                                ctx -> importFile(ctx.getSource(), StringArgumentType.getString(ctx, "file")))))
                // Internal: targets of the [Accept]/[Reject] chat buttons for waypoints other players share with you.
                .then(ClientCommands.literal("sharedaccept")
                        .then(ClientCommands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            boolean ok = dev.lumenmc.waypoints.client.ClientNet.accept(StringArgumentType.getString(ctx, "id"));
                            ctx.getSource().sendFeedback(Component.literal(ok ? Tr.s("ui.share_accepted") : Tr.s("ui.share_gone")));
                            return ok ? 1 : 0;
                        })))
                .then(ClientCommands.literal("sharedreject")
                        .then(ClientCommands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            dev.lumenmc.waypoints.client.ClientNet.reject(StringArgumentType.getString(ctx, "id"));
                            return 1;
                        })))
                .then(ClientCommands.literal("addshared")
                        .then(ClientCommands.argument("token", StringArgumentType.greedyString()).executes(ctx -> {
                            Waypoint w = ShareText.decode(StringArgumentType.getString(ctx, "token"));
                            if (w == null) {
                                ctx.getSource().sendError(Component.literal(Tr.s("ui.invalid_waypoint")));
                                return 0;
                            }
                            boolean added = WaypointStore.get().addIfMissing(w);
                            ctx.getSource().sendFeedback(Component.literal(added ? Tr.s("ui.saved", w.name) : Tr.s("ui.already_saved")));
                            return 1;
                        })));
        dispatcher.register(root);
        dispatcher.register(ClientCommands.literal("wp").redirect(dispatcher.getRoot().getChild("lumenwaypoints")));
        // Old name, so shared-waypoint chat links from OpenWaypoints users still work.
        dispatcher.register(ClientCommands.literal("openwaypoints").redirect(dispatcher.getRoot().getChild("lumenwaypoints")));
    }

    private static int share(FabricClientCommandSource source, String name, String player) {
        Optional<Waypoint> w = WaypointStore.get().findByName(name);
        if (w.isEmpty()) {
            source.sendError(Component.literal(Tr.s("ui.no_waypoint_with_that_name")));
            return 0;
        }
        ChatShare.send(w.get(), player);
        return 1;
    }

    private static int export(FabricClientCommandSource source) {
        String file = "lumenwaypoints-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json";
        Path target = exportDir().resolve(file);
        try {
            WaypointStore.get().export(WaypointStore.get().waypoints(), target);
            source.sendFeedback(Component.literal(Tr.s("ui.exported_cmd", target)));
            return 1;
        } catch (IOException e) {
            source.sendError(Component.literal(Tr.s("ui.export_failed", e.getMessage())));
            return 0;
        }
    }

    private static int importFile(FabricClientCommandSource source, String name) {
        Path[] candidates = {exportDir().resolve(name), importDir().resolve(name), Path.of(name)};
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                try {
                    int n = WaypointStore.get().importFrom(p);
                    source.sendFeedback(Component.literal(Tr.s("ui.imported_cmd", n)));
                    return 1;
                } catch (IOException | RuntimeException e) {
                    source.sendError(Component.literal(Tr.s("ui.import_failed", e.getMessage())));
                    return 0;
                }
            }
        }
        source.sendError(Component.literal(Tr.s("ui.file_not_found", exportDir(), importDir())));
        return 0;
    }

    public static Path exportDir() {
        return ModConfig.dir().resolve("exports");
    }

    public static Path importDir() {
        return ModConfig.dir().resolve("import");
    }
}
