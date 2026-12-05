package gay.duxo;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChainManager {
    private static final double[] RING_HEIGHTS = {1.0, 1.0};
    private static final double[] RING_SCALE = {1.0, 1.0};
    private static final double[] RING_TILT_DEG = {30.0, -30.0};
    private static final double RING_PHASE = 0.0;
    private static final double START_RADIUS = 1.5;
    private static final double END_RADIUS = 0.45;
    private static final double SPIN_START = 0.08;
    private static final double SPIN_EXTRA = 0.12;

    private static final String ALL_TAG = "fl_chain";
    private static final int STEP = 2;
    private static final float HALF_PI = (float) (Math.PI / 2);
    private static final Identifier FREEZE_ID = FracturedLife.id("chained");

    private static final Map<UUID, Integer> CHAINED = new HashMap<>();
    private static final Set<UUID> FINISHING = new HashSet<>();
    private static final Map<UUID, List<UUID>> PIECES = new HashMap<>();
    private static final Map<UUID, Anchor> ANCHORS = new HashMap<>();
    private static MinecraftServer server;

    private record Anchor(ServerLevel level, double x, double y, double z) {}

    private ChainManager() {}

    public static boolean isChained(ServerPlayer player) {
        return CHAINED.containsKey(player.getUUID());
    }

    public static boolean tryStart(ServerPlayer player) {
        if (FINISHING.contains(player.getUUID())) return false;
        FracturedConfig cfg = FracturedConfig.get();
        var team = player.getTeam();
        boolean onLastLife = team != null && team.getName().equals(cfg.lastLifeTeam);
        boolean signed = player.entityTags().contains(cfg.contractTag);
        if (!onLastLife || !signed) return false;
        CHAINED.putIfAbsent(player.getUUID(), cfg.chainSeconds * 20);
        return true;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            run(s, "kill @e[type=minecraft:item_display,tag=" + ALL_TAG + "]");
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            run(s, "kill @e[type=minecraft:item_display,tag=" + ALL_TAG + "]");
            PIECES.clear();
            server = null;
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player && tryStart(player)) {
                player.setHealth(player.getMaxHealth());
                player.clearFire();
                return false;
            }
            return true;
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player && isChained(player)));

        ServerTickEvents.END_SERVER_TICK.register(ChainManager::tick);

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            CHAINED.remove(newPlayer.getUUID());
            ANCHORS.remove(newPlayer.getUUID());
            removeChains(newPlayer.getUUID());
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, s) ->
                removeChains(handler.getPlayer().getUUID()));
    }

    private static void tick(MinecraftServer s) {
        int total = FracturedConfig.get().chainSeconds * 20;
        for (ServerPlayer player : new ArrayList<>(s.getPlayerList().getPlayers())) {
            UUID id = player.getUUID();
            Integer left = CHAINED.get(id);
            if (left == null || !player.isAlive()) continue;

            Level level = player.level();
            if (!(level instanceof ServerLevel serverLevel)) continue;

            if (left <= 0) {
                CHAINED.remove(id);
                ANCHORS.remove(id);
                unfreeze(player);
                removeChains(id);
                ReturnManager.onChainEnd(player, serverLevel);
                FINISHING.add(id);
                try {
                    player.kill(serverLevel);
                } finally {
                    FINISHING.remove(id);
                }
                continue;
            }

            int elapsed = Math.max(0, Math.min(total, total - left));
            List<UUID> pieces = PIECES.get(id);
            if (pieces == null) {
                ANCHORS.putIfAbsent(id, new Anchor(serverLevel, player.getX(), player.getY(), player.getZ()));
                freeze(player);
                spawnChains(s, serverLevel, player, elapsed, total);
            } else {
                holdInPlace(s, player);
                follow(s, id, pieces);
                if (elapsed % STEP == 0) {
                    animate(s, pieces, Math.min(total, elapsed + STEP), total);
                }
            }
            CHAINED.put(id, left - 1);
        }
    }

    private static void freeze(ServerPlayer player) {
        setModifier(player, Attributes.MOVEMENT_SPEED, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.JUMP_STRENGTH, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.GRAVITY, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.KNOCKBACK_RESISTANCE, 1.0, AttributeModifier.Operation.ADD_VALUE);
        setModifier(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1.0, AttributeModifier.Operation.ADD_VALUE);
        player.stopRiding();
    }

    private static void unfreeze(ServerPlayer player) {
        clearModifier(player, Attributes.MOVEMENT_SPEED);
        clearModifier(player, Attributes.JUMP_STRENGTH);
        clearModifier(player, Attributes.GRAVITY);
        clearModifier(player, Attributes.KNOCKBACK_RESISTANCE);
        clearModifier(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE);
    }

    private static void setModifier(ServerPlayer player, Holder<Attribute> attribute, double amount,
                                    AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(FREEZE_ID);
        instance.addTransientModifier(new AttributeModifier(FREEZE_ID, amount, operation));
    }

    private static void clearModifier(ServerPlayer player, Holder<Attribute> attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(FREEZE_ID);
    }

    private static void holdInPlace(MinecraftServer s, ServerPlayer player) {
        Anchor a = ANCHORS.get(player.getUUID());
        if (a == null) return;
        double dx = player.getX() - a.x();
        double dy = player.getY() - a.y();
        double dz = player.getZ() - a.z();
        if (player.level() == a.level() && dx * dx + dy * dy + dz * dz < 0.0004) return;

        CommandSourceStack src = s.createCommandSourceStack().withLevel(a.level()).withSuppressedOutput();
        run(s, src, String.format(Locale.ROOT, "tp %s %.4f %.4f %.4f", player.getUUID(), a.x(), a.y(), a.z()));
    }

    private static String tag(UUID id) {
        return "fl_chain_" + id;
    }

    private static void spawnChains(MinecraftServer s, ServerLevel level, ServerPlayer player, int elapsed, int total) {
        CommandSourceStack src = s.createCommandSourceStack()
                .withLevel(level)
                .withPosition(player.position())
                .withSuppressedOutput();
        String tag = tag(player.getUUID());

        List<UUID> pieces = new ArrayList<>();
        for (int ring = 0; ring < RING_HEIGHTS.length; ring++) {
            for (int side = 0; side < 4; side++) {
                for (int slot = 0; slot < 2; slot++) {
                    UUID pieceId = UUID.randomUUID();
                    pieces.add(pieceId);
                    run(s, src, summon(tag, pieceId, transform(elapsed, total, side, slot, ring)));
                }
            }
        }
        PIECES.put(player.getUUID(), pieces);
    }

    private static void follow(MinecraftServer s, UUID playerId, List<UUID> pieces) {
        CommandSourceStack src = s.createCommandSourceStack().withSuppressedOutput();
        for (UUID piece : pieces) {
            run(s, src, "execute as " + piece + " at " + playerId + " run tp @s ~ ~ ~");
        }
    }

    private static void animate(MinecraftServer s, List<UUID> pieces, int targetElapsed, int total) {
        CommandSourceStack src = s.createCommandSourceStack().withSuppressedOutput();
        int i = 0;
        for (int ring = 0; ring < RING_HEIGHTS.length; ring++) {
            for (int side = 0; side < 4; side++) {
                for (int slot = 0; slot < 2; slot++) {
                    if (i >= pieces.size()) return;
                    run(s, src, "data merge entity " + pieces.get(i++) + " {transformation:"
                            + transform(targetElapsed, total, side, slot, ring)
                            + ",start_interpolation:0,interpolation_duration:" + STEP + "}");
                }
            }
        }
    }

    private static void removeChains(UUID playerId) {
        PIECES.remove(playerId);
        if (server != null) {
            run(server, "kill @e[type=minecraft:item_display,tag=" + tag(playerId) + "]");
        }
    }

    private static String transform(int elapsed, int total, int side, int slot, int ring) {
        double progress = total <= 0 ? 1.0 : (double) elapsed / total;
        double radius = (START_RADIUS + (END_RADIUS - START_RADIUS) * progress) * RING_SCALE[ring];

        float angle = (float) (SPIN_START * elapsed + SPIN_EXTRA * elapsed * progress * 0.5
                + ring * RING_PHASE);
        float tilt = (float) Math.toRadians(RING_TILT_DEG[ring]);
        Quaternionf frame = new Quaternionf().rotateZ(tilt).rotateY(angle);

        double nx = Math.round(Math.cos(side * Math.PI / 2));
        double nz = Math.round(Math.sin(side * Math.PI / 2));
        double tx = -nz;
        double tz = nx;

        double along = (slot == 0 ? -0.5 : 0.5) * radius;
        Vector3f pos = new Vector3f(
                (float) (nx * radius + tx * along),
                0.0f,
                (float) (nz * radius + tz * along));
        pos.rotate(frame);
        pos.add(0.0f, (float) RING_HEIGHTS[ring], 0.0f);

        Quaternionf rot = new Quaternionf(frame);
        if (side % 2 == 0) rot.rotateX(HALF_PI); else rot.rotateZ(HALF_PI);

        double length = radius;
        return "{translation:[" + f(pos.x) + "," + f(pos.y) + "," + f(pos.z) + "],"
                + "left_rotation:[" + f(rot.x) + "," + f(rot.y) + "," + f(rot.z) + "," + f(rot.w) + "],"
                + "scale:[1.0f," + f(length) + ",1.0f],"
                + "right_rotation:[0.0f,0.0f,0.0f,1.0f]}";
    }

    private static String summon(String tag, UUID id, String transformation) {
        long msb = id.getMostSignificantBits();
        long lsb = id.getLeastSignificantBits();
        String uuidNbt = "[I;" + (int) (msb >> 32) + "," + (int) msb + "," + (int) (lsb >> 32) + "," + (int) lsb + "]";
        return "summon minecraft:item_display ~ ~ ~ {"
                + "UUID:" + uuidNbt + ","
                + "Tags:[\"" + ALL_TAG + "\",\"" + tag + "\"],"
                + "item:{id:\"minecraft:stick\",count:1,components:{\"minecraft:item_model\":\"fracturedlastlife:gold_chain\"}},"
                + "item_display:\"none\",teleport_duration:2,interpolation_duration:" + STEP + ","
                + "brightness:{sky:15,block:15},"
                + "transformation:" + transformation + "}";
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.4f", v) + "f";
    }

    private static void run(MinecraftServer s, String command) {
        run(s, s.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void run(MinecraftServer s, CommandSourceStack source, String command) {
        s.getCommands().performPrefixedCommand(source, command);
    }
}