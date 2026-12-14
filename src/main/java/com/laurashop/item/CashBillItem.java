package com.laurashop.item;

import com.laurashop.shop.ShopManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class CashBillItem extends Item {
    public CashBillItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity player) {
            if (!player.getAbilities().creativeMode) stack.decrement(1);
            ShopManager.addMoney(player.getServer(), 25);
            world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
            player.sendMessage(Text.literal("💵 Đã nạp +25 Xu vào quỹ chuỗi quán!").formatted(Formatting.GREEN), true);
        }
        return TypedActionResult.success(stack);
    }
}
