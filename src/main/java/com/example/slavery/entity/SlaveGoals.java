package com.example.slavery.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/** Цели ИИ раба. */
public final class SlaveGoals {
    private SlaveGoals() {
    }

    /** Работа: ферма / лес / шахта в радиусе 10 блоков от места, где раб получил приказ. */
    public static class WorkGoal extends Goal {
        private static final int RADIUS = 10;
        private static final int HEIGHT = 4;

        private final SlaveEntity slave;
        private final Map<Long, Integer> blacklist = new HashMap<>();
        private BlockPos target;
        private int searchCooldown;
        private int workCooldown;
        private int stuck;

        public WorkGoal(SlaveEntity slave) {
            this.slave = slave;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!slave.getMode().isWork() || !slave.canWork()) {
                return false;
            }
            if (searchCooldown > 0) {
                searchCooldown--;
                return false;
            }
            target = findTarget();
            if (target == null) {
                searchCooldown = 60;
                return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return slave.canWork()
                    && slave.getMode().isWork()
                    && target != null
                    && isValidTarget(target)
                    && stuck < 200;
        }

        @Override
        public void start() {
            stuck = 0;
            workCooldown = 20;
            moveToTarget();
        }

        @Override
        public void stop() {
            if (stuck >= 200 && target != null) {
                // недостижимая цель — забываем о ней на 3 минуты
                blacklist.put(target.asLong(), slave.tickCount + 3600);
            }
            slave.getNavigation().stop();
            target = null;
        }

        @Override
        public void tick() {
            stuck++;
            slave.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);

            double distSq = slave.getEyePosition().distanceToSqr(Vec3.atCenterOf(target));
            if (distSq <= 12.0D) {
                slave.getNavigation().stop();
                if (--workCooldown <= 0) {
                    doWork();
                    workCooldown = slave.isWhipped() ? 15 : 40;
                }
            } else if (slave.getNavigation().isDone() || stuck % 20 == 0) {
                moveToTarget();
            }
        }

        private void moveToTarget() {
            slave.getNavigation().moveTo(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, 1.0D);
        }

        private void doWork() {
            Level level = slave.level();
            BlockState state = level.getBlockState(target);
            slave.swing(InteractionHand.MAIN_HAND);

            if (slave.getMode() == SlaveMode.FARM && state.getBlock() instanceof CropBlock crop) {
                level.destroyBlock(target, true, slave);
                BlockState seedling = crop.getStateForAge(0);
                if (level.getBlockState(target).isAir() && seedling.canSurvive(level, target)) {
                    level.setBlock(target, seedling, 3);
                }
            } else {
                level.destroyBlock(target, true, slave);
            }
            slave.onWorked();
        }

        private BlockPos findTarget() {
            Level level = slave.level();
            BlockPos center = slave.getWorkCenter();
            BlockPos best = null;
            double bestDist = Double.MAX_VALUE;

            for (BlockPos pos : BlockPos.betweenClosed(
                    center.offset(-RADIUS, -HEIGHT, -RADIUS),
                    center.offset(RADIUS, HEIGHT, RADIUS))) {
                if (!level.hasChunkAt(pos) || !isValidTarget(pos)) {
                    continue;
                }
                Integer until = blacklist.get(pos.asLong());
                if (until != null && until > slave.tickCount) {
                    continue;
                }
                double dist = pos.distSqr(slave.blockPosition());
                if (dist < bestDist) {
                    bestDist = dist;
                    best = pos.immutable();
                }
            }
            return best;
        }

        private boolean isValidTarget(BlockPos pos) {
            BlockState state = slave.level().getBlockState(pos);
            return switch (slave.getMode()) {
                case FARM -> state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
                case CHOP -> state.is(BlockTags.LOGS);
                case MINE -> state.is(Tags.Blocks.ORES);
                default -> false;
            };
        }
    }

    /** Следование за хозяином в режиме FOLLOW. */
    public static class FollowOwnerGoal extends Goal {
        private final SlaveEntity slave;
        private Player owner;
        private int timer;

        public FollowOwnerGoal(SlaveEntity slave) {
            this.slave = slave;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (slave.getMode() != SlaveMode.FOLLOW || slave.isFleeing() || slave.isRebelling()) {
                return false;
            }
            owner = slave.getOwner();
            return owner != null
                    && owner.level() == slave.level()
                    && slave.distanceToSqr(owner) > 16.0D;
        }

        @Override
        public boolean canContinueToUse() {
            return slave.getMode() == SlaveMode.FOLLOW
                    && !slave.isFleeing()
                    && owner != null
                    && owner.isAlive()
                    && slave.distanceToSqr(owner) > 9.0D;
        }

        @Override
        public void start() {
            timer = 0;
        }

        @Override
        public void stop() {
            slave.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (slave.distanceToSqr(owner) > 24.0D * 24.0D) {
                slave.moveTo(owner.getX(), owner.getY(), owner.getZ(), slave.getYRot(), slave.getXRot());
                slave.getNavigation().stop();
                return;
            }
            if (--timer <= 0) {
                timer = 10;
                slave.getNavigation().moveTo(owner, 1.1D);
            }
        }
    }

    /** Побег: раб бежит от хозяина. Цель выполняется, пока SlaveEntity.isFleeing(). */
    public static class EscapeGoal extends Goal {
        private final SlaveEntity slave;

        public EscapeGoal(SlaveEntity slave) {
            this.slave = slave;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return slave.isFleeing();
        }

        @Override
        public boolean canContinueToUse() {
            return slave.isFleeing();
        }

        @Override
        public void tick() {
            if (!slave.getNavigation().isDone() && slave.tickCount % 20 != 0) {
                return;
            }
            Player owner = slave.getOwner();
            Vec3 away = owner != null
                    ? DefaultRandomPos.getPosAway(slave, 24, 8, owner.position())
                    : DefaultRandomPos.getPos(slave, 24, 8);
            if (away != null) {
                slave.getNavigation().moveTo(away.x, away.y, away.z, 1.3D);
            }
        }
    }
}
