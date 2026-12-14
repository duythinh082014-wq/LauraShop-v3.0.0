package com.laurashop.item;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

public class LauraCoffeeCupItem extends Item {
    public LauraCoffeeCupItem(Settings settings) { super(settings); }

    @Override
    public UseAction getUseAction(ItemStack stack) { return UseAction.DRINK; }

    @Override
    public SoundEvent getDrinkSound() { return SoundEvents.ENTITY_GENERIC_DRINK; }

    @Override
    public SoundEvent getEatSound() { return SoundEvents.ENTITY_GENERIC_DRINK; }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return ItemUsage.consumeHeldItem(world, user, hand);
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        ItemStack result = super.finishUsing(stack, world, user);
        if (user instanceof PlayerEntity player && !player.getAbilities().creativeMode) {
            ItemStack emptyCup = new ItemStack(ModItems.GLASS_CUP);
            if (result.isEmpty()) return emptyCup;
            if (!player.getInventory().insertStack(emptyCup)) player.dropItem(emptyCup, false);
        }
        return result;
    }
}
