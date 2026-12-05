package gay.duxo.mixin;

import gay.duxo.ReturnManager;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {

    @Inject(method = "placeNewPlayer", at = @At("HEAD"))
    private void fracturedlife$rememberJoiner(Connection connection, ServerPlayer player,
                                              CommonListenerCookie cookie, CallbackInfo ci) {
        ReturnManager.setJoining(player);
        ReturnManager.logJoin(player);
    }

    @Inject(method = "placeNewPlayer", at = @At("RETURN"))
    private void fracturedlife$joinFinished(Connection connection, ServerPlayer player,
                                            CommonListenerCookie cookie, CallbackInfo ci) {
        ReturnManager.setJoining(null);
    }

    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void fracturedlife$hideJoinMessage(Component message, boolean overlay, CallbackInfo ci) {
        ServerPlayer joining = ReturnManager.getJoining();
        if (joining != null && ReturnManager.isHidden(joining)) {
            ci.cancel();
        }
    }

    @Inject(method = "getPlayerCount", at = @At("RETURN"), cancellable = true)
    private void fracturedlife$playerCount(CallbackInfoReturnable<Integer> cir) {
        PlayerList self = (PlayerList) (Object) this;
        cir.setReturnValue(Math.max(0, cir.getReturnValue() - ReturnManager.countHidden(self.getPlayers())));
    }
}