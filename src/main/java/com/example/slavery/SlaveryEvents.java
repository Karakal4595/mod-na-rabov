package com.example.slavery;

import com.example.slavery.entity.SlaveEntity;
import com.example.slavery.registry.ModEntities;
import com.example.slavery.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Захват в рабство. Обрабатывается событием, а не Item#interactLivingEntity,
 * потому что житель перехватывает ПКМ (окно торговли) раньше предмета.
 */
@Mod.EventBusSubscriber(modid = SlaveryMod.MODID)
public class SlaveryEvents {

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(ModItems.SHACKLES.get())) {
            return;
        }
        Entity target = event.getTarget();
        if (!(target instanceof Villager || target instanceof AbstractIllager || target instanceof WanderingTrader)) {
            return;
        }

        // Не даём жителю открыть торговлю
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        Player player = event.getEntity();
        Level level = player.level();
        if (level.isClientSide) {
            return;
        }

        LivingEntity victim = (LivingEntity) target;
        if (victim.isBaby()) {
            player.displayClientMessage(Component.translatable("msg.slavery.too_young"), true);
            return;
        }
        if (victim.getHealth() > victim.getMaxHealth() * 0.6F) {
            player.displayClientMessage(Component.translatable("msg.slavery.too_strong", victim.getDisplayName()), true);
            return;
        }

        SlaveEntity slave = ModEntities.SLAVE.get().create(level);
        if (slave == null) {
            return;
        }
        slave.moveTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), victim.getXRot());
        if (victim.hasCustomName()) {
            slave.setCustomName(victim.getCustomName());
        }
        slave.setOwner(player);
        slave.setLoyalty(40);
        slave.setHunger(60);
        level.addFreshEntity(slave);
        victim.discard();

        level.playSound(null, slave.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        player.displayClientMessage(Component.translatable("msg.slavery.enslaved", slave.getDisplayName()), true);
    }
}
