package gay.duxo;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The two sickness effects. Each level of the effect removes 1 max health (half a heart),
 * so amplifier N = (N + 1) half hearts lost. Icons: textures/mob_effect/<name>.png
 */
public final class ModEffects {
    public static final Holder<MobEffect> NETHER_SICKNESS = register("nether_sickness", 0xA83232);
    public static final Holder<MobEffect> END_SICKNESS = register("end_sickness", 0x7B4FA8);

    private static Holder<MobEffect> register(String name, int color) {
        Identifier id = FracturedLife.id(name);
        MobEffect effect = new SicknessEffect(color)
                .addAttributeModifier(Attributes.MAX_HEALTH, id, -1.0, AttributeModifier.Operation.ADD_VALUE);
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id, effect);
    }

    /** Forces class loading so the effects register during mod init. */
    public static void init() {}

    private static final class SicknessEffect extends MobEffect {
        SicknessEffect(int color) {
            super(MobEffectCategory.HARMFUL, color);
        }
    }
}