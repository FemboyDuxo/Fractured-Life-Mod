package gay.duxo.client.mixin;

import gay.duxo.FracturedLife;
import gay.duxo.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swaps the normal red hearts for the Nether / End hearts while the matching sickness is active. */
@Mixin(targets = "net.minecraft.client.gui.Hud$HeartType")
public abstract class HeartTypeMixin {

    @Inject(method = "getSprite", at = @At("RETURN"), cancellable = true)
    private void fracturedlife$sicknessHearts(boolean isHardcore, boolean isHalf, boolean isBlink,
                                              CallbackInfoReturnable<Identifier> cir) {
        Identifier original = cir.getReturnValue();
        if (isHardcore || original == null || !"minecraft".equals(original.getNamespace())) return;

        String suffix = switch (original.getPath()) {
            case "hud/heart/full" -> "full";
            case "hud/heart/full_blinking" -> "full_blinking";
            case "hud/heart/half" -> "half";
            case "hud/heart/half_blinking" -> "half_blinking";
            default -> null; // containers, poison, wither, frozen, absorption: leave alone
        };
        if (suffix == null) return;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        if (player.hasEffect(ModEffects.NETHER_SICKNESS)) {
            cir.setReturnValue(FracturedLife.id("hud/heart/nether_" + suffix));
        } else if (player.hasEffect(ModEffects.END_SICKNESS)) {
            cir.setReturnValue(FracturedLife.id("hud/heart/end_" + suffix));
        }
    }
}