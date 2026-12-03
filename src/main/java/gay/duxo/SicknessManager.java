package gay.duxo;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SicknessManager {
    private enum Sickness {
        NETHER(ModEffects.NETHER_SICKNESS, "message.fracturedlastlife.nether_sickness"),
        END(ModEffects.END_SICKNESS, "message.fracturedlastlife.end_sickness");

        final Holder<MobEffect> effect;
        final String messageKey;

        Sickness(Holder<MobEffect> effect, String messageKey) {
            this.effect = effect;
            this.messageKey = messageKey;
        }
    }

    private static final class State {
        boolean initialised;
        Sickness current;
        int ticks;
        int points; // half hearts lost in the current dimension
        boolean penalisedThisVisit;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private SicknessManager() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(SicknessManager::tick);

        // Dying and respawning gives every heart back.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!alive) {
                for (Sickness s : Sickness.values()) newPlayer.removeEffect(s.effect);
                STATES.remove(newPlayer.getUUID());
                newPlayer.setHealth(newPlayer.getMaxHealth());
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                STATES.remove(handler.getPlayer().getUUID()));
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
            tickPlayer(server, player);
        }
    }

    private static Sickness sicknessOf(ServerPlayer player) {
        var dim = player.level().dimension();
        if (dim.equals(Level.NETHER)) return Sickness.NETHER;
        if (dim.equals(Level.END)) return Sickness.END;
        return null;
    }

    private static void tickPlayer(MinecraftServer server, ServerPlayer player) {
        if (!player.isAlive()) return;

        Sickness now = sicknessOf(player);
        State st = STATES.computeIfAbsent(player.getUUID(), k -> new State());

        if (!st.initialised) {
            // First time we see this player (joined / server started): pick up any saved effect.
            st.initialised = true;
            st.current = now;
            st.ticks = 0;
            MobEffectInstance existing = now == null ? null : player.getEffect(now.effect);
            st.points = existing == null ? 0 : existing.getAmplifier() + 1;
            st.penalisedThisVisit = st.points > 0;
            removeOthers(player, now);
        } else if (st.current != now) {
            // Changed dimension: leaving a sick dimension removes its effect, entering starts fresh.
            st.current = now;
            st.ticks = 0;
            st.points = 0;
            st.penalisedThisVisit = false;
            removeOthers(player, now);
        }

        if (now == null || player.isCreative() || player.isSpectator()) return;
        // Adopt effect levels that came from outside the timer (e.g. /effect give).
        MobEffectInstance given = player.getEffect(now.effect);
        if (given != null && given.getAmplifier() + 1 > st.points) {
            st.points = given.getAmplifier() + 1;
            st.penalisedThisVisit = true;
        }

        // If something (e.g. milk) cleared the effect, put it back.
        if (st.points > 0 && server.getTickCount() % 20 == 0 && !player.hasEffect(now.effect)) {
            applyEffect(player, now, st.points);
        }

        FracturedConfig cfg = FracturedConfig.get();
        if (!cfg.repeatPenalty && st.penalisedThisVisit) return;

        // Before the first penalty wait the full delay; after that wait the shorter interval.
        int delaySeconds = st.points == 0
                ? (now == Sickness.NETHER ? cfg.netherSicknessSeconds : cfg.endSicknessSeconds)
                : cfg.penaltyIntervalSeconds;
        if (++st.ticks < delaySeconds * 20L) return;

        st.ticks = 0;
        st.penalisedThisVisit = true;
        st.points += cfg.halfHeartsPerPenalty;

        double baseHealth = player.getAttributeBaseValue(Attributes.MAX_HEALTH);
        if (st.points >= baseHealth) {
            // 0 hearts left: die. Respawn handler restores everything.
            st.points = 0;
            player.removeEffect(now.effect);
            Level level = player.level();
            if (level instanceof ServerLevel serverLevel) {
                player.kill(serverLevel);
            }
            return;
        }

        applyEffect(player, now, st.points);
    }

    private static void applyEffect(ServerPlayer player, Sickness sickness, int points) {
        // Remove first so the new level always replaces the old one cleanly.
        player.removeEffect(sickness.effect);
        player.addEffect(new MobEffectInstance(
                sickness.effect, MobEffectInstance.INFINITE_DURATION, points - 1, false, false, true));
        float max = player.getMaxHealth();
        if (player.getHealth() > max) player.setHealth(max);
    }

    private static void removeOthers(ServerPlayer player, Sickness keep) {
        for (Sickness s : Sickness.values()) {
            if (s != keep) player.removeEffect(s.effect);
        }
    }
}