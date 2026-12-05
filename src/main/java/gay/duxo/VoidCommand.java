package gay.duxo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class VoidCommand {
    private static final ResourceKey<Level> VOID = ResourceKey.create(Registries.DIMENSION, FracturedLife.id("fractured_void"));
    private static final String VOID_ID = FracturedLife.id("fractured_void").toString();

    private static final double VOID_X = 0.5, VOID_Y = 1.0, VOID_Z = 0.5;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, Saved> SAVED = new HashMap<>();

    private static final class Saved {
        String dimension;
        double x, y, z;
        float yaw, pitch;
    }

    private VoidCommand() {}

    public static void register() {
        load();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("void")
                        .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
                        .then(Commands.literal("tp").then(playerArg(1, true)))
                        .then(Commands.literal("return").then(playerArg(1, false)))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> playerArg(int index, boolean tp) {
        var arg = Commands.argument(argName(index), EntityArgument.players());
        arg.executes(ctx -> {
            Set<ServerPlayer> players = collect(ctx, index);
            return tp ? sendToVoid(ctx.getSource(), players) : sendBack(ctx.getSource(), players);
        });
        if (index < 4) arg.then(playerArg(index + 1, tp));
        return arg;
    }

    private static String argName(int index) {
        return index == 1 ? "player" : "player" + index;
    }

    private static Set<ServerPlayer> collect(CommandContext<CommandSourceStack> ctx, int count)
            throws CommandSyntaxException {
        Set<ServerPlayer> out = new LinkedHashSet<>();
        for (int i = 1; i <= count; i++) {
            out.addAll(EntityArgument.getPlayers(ctx, argName(i)));
        }
        return out;
    }

    private static int sendToVoid(CommandSourceStack source, Collection<ServerPlayer> players) {
        MinecraftServer server = source.getServer();
        if (server.getLevel(VOID) == null) {
            source.sendFailure(Component.literal("The void dimension isn't loaded. Check that its data files are in the mod."));
            return 0;
        }

        int moved = 0;
        for (ServerPlayer p : players) {
            if (!p.level().dimension().equals(VOID)) {
                Saved s = new Saved();
                s.dimension = dimensionId(p.level().dimension());
                s.x = p.getX();
                s.y = p.getY();
                s.z = p.getZ();
                s.yaw = p.getYRot();
                s.pitch = p.getXRot();
                SAVED.put(p.getUUID().toString(), s);
            }
            run(server, String.format(Locale.ROOT, "execute in %s run tp %s %.2f %.2f %.2f",
                    VOID_ID, p.getUUID(), VOID_X, VOID_Y, VOID_Z));
            moved++;
        }
        save();

        int n = moved;
        source.sendSuccess(() -> Component.literal("Sent " + n + " player(s) to the void."), true);
        return moved;
    }

    private static int sendBack(CommandSourceStack source, Collection<ServerPlayer> players) {
        MinecraftServer server = source.getServer();

        int returned = 0;
        for (ServerPlayer p : players) {
            Saved s = SAVED.remove(p.getUUID().toString());
            if (s == null) {
                source.sendFailure(Component.literal(p.getName().getString() + " has no saved position."));
                continue;
            }
            run(server, String.format(Locale.ROOT, "execute in %s run tp %s %.4f %.4f %.4f %.2f %.2f",
                    s.dimension, p.getUUID(), s.x, s.y, s.z, s.yaw, s.pitch));
            returned++;
        }
        save();

        if (returned > 0) {
            int n = returned;
            source.sendSuccess(() -> Component.literal("Returned " + n + " player(s)."), true);
        }
        return returned;
    }

    private static String dimensionId(ResourceKey<Level> key) {
        String s = key.toString();
        int slash = s.indexOf(" / ");
        int end = s.lastIndexOf(']');
        return (slash >= 0 && end > slash) ? s.substring(slash + 3, end) : s;
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracturedlastlife-void-returns.json");
    }

    private static void load() {
        SAVED.clear();
        Path path = file();
        if (!Files.exists(path)) return;
        try (Reader reader = Files.newBufferedReader(path)) {
            Type type = new TypeToken<Map<String, Saved>>() {}.getType();
            Map<String, Saved> loaded = GSON.fromJson(reader, type);
            if (loaded != null) SAVED.putAll(loaded);
        } catch (Exception e) {
            FracturedLife.LOGGER.error("Could not read {}", path, e);
        }
    }

    private static void save() {
        try (Writer writer = Files.newBufferedWriter(file())) {
            GSON.toJson(SAVED, writer);
        } catch (IOException e) {
            FracturedLife.LOGGER.error("Could not write void return spots", e);
        }
    }
}