package gay.duxo;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import java.util.List;

public class ContractItem extends Item {
    public ContractItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Already signed: do nothing.
        if (Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) {
            return InteractionResult.PASS;
        }

        if (level instanceof ServerLevel serverLevel) {
            // Event 35 = totem of undying pop (particles, sound and the on-screen animation).
            serverLevel.broadcastEntityEvent(player, (byte) 35);

            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            stack.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Signed by " + player.getName().getString())
                            .withStyle(ChatFormatting.GRAY)
                            .withStyle(style -> style.withItalic(false))
            )));
        }
        return InteractionResult.SUCCESS;
    }
}