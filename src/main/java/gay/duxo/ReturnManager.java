package gay.duxo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ReturnManager {
    private static final int EMERGE_TICKS = 134;
    private static final double DEPTH = 2.5;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> REVEALED = new HashSet<>();
    private static final Map<UUID, Emerge> EMERGING = new HashMap<>();
    private static ServerPlayer joining;

    private static final class Emerge {
        final ServerLevel level;
        final double x, y, z;
        int tick;

        Emerge(ServerLevel level, double x, double y, double z) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private ReturnManager() {}

    public static void register() {
        loadRevealed();

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer p && EMERGING.containsKey(p.getUUID())));

        ServerTickEvents.END_SERVER_TICK.register(ReturnManager::tick);
    }

    private static final Set<String> NOTED = new HashSet<>();

    public static void noteUnlisted(String hidden, String to) {
        if (NOTED.add(hidden + ">" + to)) {
            FracturedLife.LOGGER.info("[Fractured Life] unlisting {} for {}", hidden, to);
        }
    }

    public static void setJoining(ServerPlayer player) {
        joining = player;
    }

    public static ServerPlayer getJoining() {
        return joining;
    }

    public static boolean isHidden(ServerPlayer p) {
        return isListed(p) && !REVEALED.contains(nameOf(p));
    }

    public static int countHidden(Collection<ServerPlayer> players) {
        int n = 0;
        for (ServerPlayer p : players) {
            if (isHidden(p)) n++;
        }
        return n;
    }

    public static void logJoin(ServerPlayer p) {
        FracturedLife.LOGGER.info("[Fractured Life] {} joined: listed={}, revealed={}, hidden={}, returnPlayers={}",
                p.getName().getString(), isListed(p), REVEALED.contains(nameOf(p)), isHidden(p),
                FracturedConfig.get().returnPlayers);
    }

    public static void onChainEnd(ServerPlayer dead, ServerLevel level) {
        MinecraftServer srv = level.getServer();
        ServerPlayer target = pickTarget(srv);
        if (target == null) return;

        Inventory deadInv = dead.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < deadInv.getContainerSize(); i++) items.add(deadInv.getItem(i).copy());
        deadInv.clearContent();

        double x = dead.getX(), y = dead.getY(), z = dead.getZ();
        UUID id = target.getUUID();
        EMERGING.put(id, new Emerge(level, x, y, z));

        REVEALED.add(nameOf(target));
        saveRevealed();
        run(srv, level, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f", id, x, y - DEPTH, z));

        showInTab(srv, target);

        run(srv, level, String.format(Locale.ROOT,
                "playsound minecraft:entity.warden.emerge hostile @a[x=%.2f,y=%.2f,z=%.2f,distance=..64] %.2f %.2f %.2f 3 1",
                x, y, z, x, y, z));

        Inventory inv = target.getInventory();
        for (int i = 0; i < items.size() && i < inv.getContainerSize(); i++) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty()) continue;
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, stack);
            } else if (!inv.add(stack)) {
                Block.popResource(level, BlockPos.containing(x, y, z), stack);
            }
        }
    }

    private static void showInTab(MinecraftServer srv, ServerPlayer p) {
        var listed = new ClientboundPlayerInfoUpdatePacket(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED, p);
        for (ServerPlayer other : srv.getPlayerList().getPlayers()) {
            other.connection.send(listed);
        }
        srv.getPlayerList().broadcastSystemMessage(
                Component.translatable("multiplayer.player.joined", p.getDisplayName())
                        .withStyle(ChatFormatting.YELLOW), false);
    }

    private static void tick(MinecraftServer srv) {
        var it = EMERGING.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Emerge e = entry.getValue();
            ServerPlayer p = srv.getPlayerList().getPlayer(entry.getKey());
            if (p == null) {
                it.remove();
                continue;
            }

            e.tick++;
            double progress = Math.min(1.0, (double) e.tick / EMERGE_TICKS);
            double y = e.y - DEPTH * (1.0 - progress);
            run(srv, e.level, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f", p.getUUID(), e.x, y, e.z));

            if (e.tick % 2 == 0) {
                BlockState below = e.level.getBlockState(BlockPos.containing(e.x, e.y - 0.5, e.z));
                if (below.isAir()) below = Blocks.DEEPSLATE.defaultBlockState();
                e.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below),
                        e.x, e.y + 0.1, e.z, 6, 0.5, 0.1, 0.5, 0.05);
            }
            if (e.tick >= EMERGE_TICKS) it.remove();
        }
    }

    private static void run(MinecraftServer srv, ServerLevel level, String command) {
        CommandSourceStack source = srv.createCommandSourceStack()
                .withLevel(level)
                .withSuppressedOutput();
        srv.getCommands().performPrefixedCommand(source, command);
    }

    private static String nameOf(ServerPlayer p) {
        return p.getName().getString().toLowerCase(Locale.ROOT);
    }

    private static boolean isListed(ServerPlayer p) {
        String name = nameOf(p);
        for (String n : FracturedConfig.get().returnPlayers) {
            if (n.trim().toLowerCase(Locale.ROOT).equals(name)) return true;
        }
        return false;
    }

    private static ServerPlayer pickTarget(MinecraftServer srv) {
        for (String n : FracturedConfig.get().returnPlayers) {
            ServerPlayer p = srv.getPlayerList().getPlayerByName(n.trim());
            if (p != null && isHidden(p) && !EMERGING.containsKey(p.getUUID())) return p;
        }
        return null;
    }

    private static Path revealedFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracturedlastlife-revealed.json");
    }

    private static void loadRevealed() {
        REVEALED.clear();
        Path path = revealedFile();
        if (!Files.exists(path)) return;
        try (Reader reader = Files.newBufferedReader(path)) {
            String[] names = GSON.fromJson(reader, String[].class);
            if (names != null) for (String n : names) REVEALED.add(n.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            FracturedLife.LOGGER.error("Could not read {}", path, e);
        }
    }

    private static void saveRevealed() {
        try (Writer writer = Files.newBufferedWriter(revealedFile())) {
            GSON.toJson(new ArrayList<>(REVEALED), writer);
        } catch (IOException e) {
            FracturedLife.LOGGER.error("Could not write revealed players", e);
        }
    }
}