package com.example.slavery.entity;

import com.example.slavery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * Раб — NPC со своими потребностями и характером.
 *
 * Показатели:
 *  - сытость (0..100): падает со временем и от работы; при 0 раб получает урон от голода;
 *  - усталость (0..MAX_FATIGUE): растёт от работы; при максимуме раб выдыхается и отдыхает;
 *  - лояльность (0..100): падает от голода, переутомления, плети и ударов хозяина.
 *      <= 15  — раб пытается сбежать (и, сбежав, становится свободным жителем);
 *      <= 3   — раб восстаёт и нападает на хозяина.
 */
public class SlaveEntity extends PathfinderMob {
    public static final int MAX_FATIGUE = 300;

    private UUID ownerUUID;
    private SlaveMode mode = SlaveMode.IDLE;
    private BlockPos workCenter = BlockPos.ZERO;

    private int hunger = 70;
    private int fatigue = 0;
    private int loyalty = 40;
    private boolean exhausted = false;
    private boolean fleeing = false;
    private int fleeTicks = 0;
    private int whipTicks = 0;
    private int lastWorkTick = 0;
    private int workCount = 0;

    private final SimpleContainer inventory = new SimpleContainer(27);

    public SlaveEntity(EntityType<? extends SlaveEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        if (this.getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
            nav.setCanFloat(true);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true));
        this.goalSelector.addGoal(3, new SlaveGoals.EscapeGoal(this));
        this.goalSelector.addGoal(4, new SlaveGoals.WorkGoal(this));
        this.goalSelector.addGoal(5, new SlaveGoals.FollowOwnerGoal(this));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    // ------------------------------------------------------------------ состояние

    public Player getOwner() {
        return ownerUUID == null ? null : this.level().getPlayerByUUID(ownerUUID);
    }

    public boolean isOwner(Entity entity) {
        return ownerUUID != null && entity != null && entity.getUUID().equals(ownerUUID);
    }

    public void setOwner(Player player) {
        this.ownerUUID = player.getUUID();
    }

    public SlaveMode getMode() {
        return mode;
    }

    public BlockPos getWorkCenter() {
        return workCenter;
    }

    public boolean isFleeing() {
        return fleeing;
    }

    public boolean isRebelling() {
        return ownerUUID != null && loyalty <= 3;
    }

    public boolean isWhipped() {
        return whipTicks > 0;
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public void setHunger(int value) {
        this.hunger = Math.max(0, Math.min(100, value));
    }

    public void setLoyalty(int value) {
        this.loyalty = Math.max(0, Math.min(100, value));
    }

    public void addLoyalty(int delta) {
        setLoyalty(loyalty + delta);
    }

    /** Может ли раб сейчас работать. Работают только днём, сытыми и не вымотанными. */
    public boolean canWork() {
        return ownerUUID != null
                && !exhausted
                && hunger >= 10
                && !fleeing
                && !isRebelling()
                && this.level().isDay();
    }

    /** Вызывается после каждого рабочего действия. */
    public void onWorked() {
        fatigue += isWhipped() ? 2 : 1;
        lastWorkTick = this.tickCount;
        if (fatigue >= MAX_FATIGUE) {
            fatigue = MAX_FATIGUE;
            exhausted = true;
        }
        workCount++;
        if (workCount % 15 == 0 && hunger > 0) {
            hunger--;
        }
    }

    // ------------------------------------------------------------------ тик

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide) {
            serverTick();
        }
    }

    private void serverTick() {
        if (tickCount % 10 == 0 && mode.isWork()) {
            pickUpNearbyItems();
        }
        if (whipTicks > 0) {
            whipTicks--;
        }

        // Голод
        if (tickCount % 1200 == 0 && hunger > 0) {
            hunger--;
        }
        if (hunger == 0 && tickCount % 200 == 0) {
            this.hurt(this.damageSources().starve(), 1.0F);
        }

        // Отдых: днём медленно, ночью быстрее
        if (tickCount % 20 == 0 && tickCount - lastWorkTick > 60 && fatigue > 0) {
            fatigue = Math.max(0, fatigue - (this.level().isDay() ? 1 : 3));
            if (exhausted && fatigue <= MAX_FATIGUE * 3 / 10) {
                exhausted = false;
            }
        }

        if (tickCount % 200 == 0) {
            updateLoyalty();
        }
        if (tickCount % 20 == 0) {
            updateRebellion();
        }

        if (fleeing) {
            fleeTicks++;
            Player owner = getOwner();
            if (fleeTicks > 900 || (owner != null && this.distanceToSqr(owner) > 40.0D * 40.0D)) {
                becomeFree(true);
            }
        }
    }

    private void updateLoyalty() {
        int delta = 0;
        if (hunger < 25) {
            delta -= 3;
        }
        if (exhausted) {
            delta -= 1;
        }
        if (delta == 0 && hunger >= 60 && fatigue < MAX_FATIGUE / 2 && loyalty < 60) {
            delta = 1; // хорошие условия — медленно привыкает
        }
        addLoyalty(delta);
    }

    private void updateRebellion() {
        Player owner = getOwner();
        if (owner == null) {
            if (this.getTarget() instanceof Player) {
                this.setTarget(null);
            }
            return;
        }

        if (loyalty <= 3) {
            fleeing = false;
            if (!owner.isCreative() && !owner.isSpectator()
                    && this.distanceToSqr(owner) < 32.0D * 32.0D
                    && this.getTarget() != owner) {
                this.setTarget(owner);
                owner.displayClientMessage(Component.translatable("msg.slavery.rebel", this.getDisplayName()), false);
            }
        } else if (this.getTarget() == owner && loyalty > 10) {
            this.setTarget(null);
        }

        if (!fleeing && loyalty > 3 && loyalty <= 15 && this.random.nextInt(8) == 0) {
            fleeing = true;
            fleeTicks = 0;
            owner.displayClientMessage(Component.translatable("msg.slavery.fleeing", this.getDisplayName()), false);
        }
        if (fleeing && loyalty >= 30) {
            fleeing = false;
        }
    }

    private void pickUpNearbyItems() {
        for (ItemEntity itemEntity : this.level().getEntitiesOfClass(ItemEntity.class,
                this.getBoundingBox().inflate(2.0D, 1.0D, 2.0D))) {
            if (itemEntity.isRemoved() || itemEntity.hasPickUpDelay()) {
                continue;
            }
            ItemStack rest = inventory.addItem(itemEntity.getItem().copy());
            if (rest.isEmpty()) {
                itemEntity.discard();
            } else {
                itemEntity.setItem(rest);
            }
        }
    }

    // ------------------------------------------------------------------ свобода

    /** Раб становится свободным жителем (освобождён ключом или сбежал). */
    public void becomeFree(boolean escaped) {
        if (this.level().isClientSide) {
            return;
        }
        Player owner = getOwner();
        Villager villager = EntityType.VILLAGER.create(this.level());
        if (villager != null) {
            villager.moveTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), this.getXRot());
            if (this.hasCustomName()) {
                villager.setCustomName(this.getCustomName());
            }
            this.level().addFreshEntity(villager);
        }
        dropInventory();
        if (owner != null) {
            owner.displayClientMessage(Component.translatable(
                    escaped ? "msg.slavery.escaped" : "msg.slavery.freed", this.getDisplayName()), false);
        }
        this.discard();
    }

    private void dropInventory() {
        for (ItemStack stack : inventory.removeAllItems()) {
            if (!stack.isEmpty()) {
                this.spawnAtLocation(stack);
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide) {
            dropInventory();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide && isOwner(source.getEntity())) {
            addLoyalty(-15); // хозяин бьёт раба — тот копит ненависть
        }
        return result;
    }

    // ------------------------------------------------------------------ взаимодействие

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (ownerUUID == null) {
            setOwner(player); // раб без хозяина (из яйца) достаётся первому, кто к нему подошёл
        }
        if (!isOwner(player)) {
            player.displayClientMessage(Component.translatable("msg.slavery.not_owner", this.getDisplayName()), true);
            return InteractionResult.SUCCESS;
        }

        ItemStack stack = player.getItemInHand(hand);

        // Ключ — свобода
        if (stack.is(ModItems.KEY.get())) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            becomeFree(false);
            return InteractionResult.SUCCESS;
        }

        // Кандалы на сбегающего раба — возвращаем под контроль
        if (stack.is(ModItems.SHACKLES.get())) {
            if (fleeing || loyalty <= 15) {
                fleeing = false;
                setLoyalty(Math.max(loyalty, 25));
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                player.displayClientMessage(Component.translatable("msg.slavery.recaptured", this.getDisplayName()), true);
            }
            return InteractionResult.SUCCESS;
        }

        // Плеть
        if (stack.is(ModItems.WHIP.get())) {
            addLoyalty(-8);
            whipTicks = 600;
            this.hurt(this.damageSources().generic(), 1.0F);
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
            stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            player.displayClientMessage(Component.translatable("msg.slavery.whipped", this.getDisplayName()), true);
            return InteractionResult.SUCCESS;
        }

        // Еда
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) {
            if (hunger >= 100) {
                player.displayClientMessage(Component.translatable("msg.slavery.full", this.getDisplayName()), true);
                return InteractionResult.SUCCESS;
            }
            setHunger(hunger + food.nutrition() * 4);
            addLoyalty(2);
            this.heal(food.nutrition() / 2.0F);
            this.playSound(SoundEvents.GENERIC_EAT, 1.0F, 1.0F);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.displayClientMessage(Component.translatable("msg.slavery.fed", this.getDisplayName(), hunger), true);
            return InteractionResult.SUCCESS;
        }

        if (stack.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (player.isShiftKeyDown()) {
                mode = mode.next();
                workCenter = this.blockPosition();
                this.getNavigation().stop();
                player.displayClientMessage(Component.translatable("msg.slavery.mode",
                        this.getDisplayName(), Component.translatable(mode.translationKey())), true);
            } else {
                int given = 0;
                for (ItemStack loot : inventory.removeAllItems()) {
                    if (loot.isEmpty()) {
                        continue;
                    }
                    given += loot.getCount();
                    if (!player.getInventory().add(loot)) {
                        player.drop(loot, false);
                    }
                }
                if (given > 0) {
                    player.displayClientMessage(Component.translatable("msg.slavery.collected", given), true);
                } else {
                    player.displayClientMessage(Component.translatable("msg.slavery.status",
                            this.getDisplayName(),
                            Component.translatable(mode.translationKey()),
                            hunger,
                            fatigue * 100 / MAX_FATIGUE,
                            loyalty), true);
                }
            }
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    // ------------------------------------------------------------------ прочее

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUUID != null) {
            tag.putUUID("Owner", ownerUUID);
        }
        tag.putString("Mode", mode.name());
        tag.putLong("WorkCenter", workCenter.asLong());
        tag.putInt("Hunger", hunger);
        tag.putInt("Fatigue", fatigue);
        tag.putInt("Loyalty", loyalty);
        tag.putBoolean("Exhausted", exhausted);
        tag.putBoolean("Fleeing", fleeing);
        tag.put("SlaveInventory", inventory.createTag(this.registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) {
            ownerUUID = tag.getUUID("Owner");
        }
        mode = SlaveMode.byName(tag.getString("Mode"));
        workCenter = BlockPos.of(tag.getLong("WorkCenter"));
        hunger = tag.getInt("Hunger");
        fatigue = tag.getInt("Fatigue");
        loyalty = tag.getInt("Loyalty");
        exhausted = tag.getBoolean("Exhausted");
        fleeing = tag.getBoolean("Fleeing");
        inventory.fromTag(tag.getList("SlaveInventory", Tag.TAG_COMPOUND), this.registryAccess());
    }
}
