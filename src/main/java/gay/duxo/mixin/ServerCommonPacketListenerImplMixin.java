package gay.duxo.mixin;

import gay.duxo.ReturnManager;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin {
    @Shadow @Final protected MinecraftServer server;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"))
    private void fracturedlife$unlistHidden(Packet<?> packet, ChannelFutureListener listener, CallbackInfo ci) {
        if (!(packet instanceof ClientboundPlayerInfoUpdatePacket info)) return;
        if (!info.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED)) return;

        List<ClientboundPlayerInfoUpdatePacket.Entry> entries = info.entries();
        List<ClientboundPlayerInfoUpdatePacket.Entry> out = null;

        for (int i = 0; i < entries.size(); i++) {
            ClientboundPlayerInfoUpdatePacket.Entry e = entries.get(i);
            if (!e.listed()) continue;

            ServerPlayer p = server.getPlayerList().getPlayer(e.profileId());
            if (p == null || !ReturnManager.isHidden(p)) continue;

            if (out == null) out = new ArrayList<>(entries);
            out.set(i, new ClientboundPlayerInfoUpdatePacket.Entry(e.profileId(), e.profile(), false,
                    e.latency(), e.gameMode(), e.displayName(), e.showHat(), e.listOrder(), e.chatSession()));

            String to = ((ServerCommonPacketListenerImpl) (Object) this).getOwner().name();
            ReturnManager.noteUnlisted(p.getName().getString(), to);
        }

        if (out != null) {
            ((ClientboundPlayerInfoUpdatePacketAccessor) (Object) info).fracturedlife$setEntries(List.copyOf(out));
        }
    }
}