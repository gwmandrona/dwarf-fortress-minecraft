package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * A companion with a bow or crossbow shoots from a distance, backs away from whoever comes close, and holds its fire while a
 * friend stands in the way. It has arrows of its own, which nobody can pick up.
 */
class ShootGoal extends Goal {
	private static final double FARTHEST = 14;
	private static final double TOO_CLOSE = 5;
	private static final int BOW_TICKS = 30;
	private static final int CROSSBOW_TICKS = 45;
	private static final float BOW_SPEED = 1.6F;
	private static final float CROSSBOW_SPEED = 2.4F;
	/** How far an untrained archer's arrows stray. A skeleton's stray by 6 on hard difficulty and 10 on easy. */
	private static final float STRAY = 8;
	private static final float STRAY_AT_LEGENDARY = 2;

	private final Villager archer;
	private final double speed;
	private int nextShot;
	private int nextStep;

	ShootGoal(Villager archer, double speed) {
		this.archer = archer;
		this.speed = speed;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	static boolean isShooter(LivingEntity entity) {
		return isBow(entity.getMainHandItem());
	}

	static boolean isBow(ItemStack held) {
		return held.is(Items.BOW) || held.is(Items.CROSSBOW);
	}

	@Override
	public boolean canUse() {
		LivingEntity target = archer.getTarget();
		return target != null && target.isAlive() && isShooter(archer);
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void start() {
		nextShot = drawTicks();
		nextStep = 0;
		archer.setAggressive(true);
	}

	@Override
	public void stop() {
		archer.setAggressive(false);
		archer.getNavigation().stop();
	}

	@Override
	public void tick() {
		LivingEntity target = archer.getTarget();
		if (target == null || !(archer.level() instanceof ServerLevel level)) {
			return;
		}
		archer.getLookControl().setLookAt(target, 30, 30);
		boolean clear = archer.getSensing().hasLineOfSight(target) && !isFriendInTheWay(target);
		double distance = archer.distanceTo(target);
		if (--nextStep <= 0) {
			nextStep = 10;
			move(target, distance, clear);
		}
		if (--nextShot <= 0 && clear && distance <= FARTHEST) {
			shoot(level, target);
			nextShot = drawTicks();
		}
	}

	private void move(LivingEntity target, double distance, boolean clear) {
		if (distance < TOO_CLOSE) {
			Vec3 away = DefaultRandomPos.getPosAway(archer, 8, 4, target.position());
			if (away != null) {
				archer.getNavigation().moveTo(away.x, away.y, away.z, speed);
			}
		} else if (!clear || distance > FARTHEST) {
			archer.getNavigation().moveTo(target, speed);
		} else {
			archer.getNavigation().stop();
		}
	}

	private int drawTicks() {
		return archer.getMainHandItem().is(Items.CROSSBOW) ? CROSSBOW_TICKS : BOW_TICKS;
	}

	private boolean isFriendInTheWay(LivingEntity target) {
		Vec3 from = archer.getEyePosition();
		Vec3 to = target.getBoundingBox().getCenter();
		return !archer.level().getEntitiesOfClass(LivingEntity.class, archer.getBoundingBox().expandTowards(to.subtract(from)).inflate(1),
			other -> other != archer && other != target && Companions.isFriend(archer, other)
				&& other.getBoundingBox().inflate(0.4).clip(from, to).isPresent()).isEmpty();
	}

	private void shoot(ServerLevel level, LivingEntity target) {
		ItemStack weapon = archer.getMainHandItem();
		ItemStack ammunition = new ItemStack(Items.ARROW);
		boolean crossbow = weapon.is(Items.CROSSBOW);
		AbstractArrow arrow = ProjectileUtil.getMobArrow(archer, ammunition, 1, weapon);
		arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
		double x = target.getX() - archer.getX();
		double y = target.getY(1.0 / 3) - arrow.getY();
		double z = target.getZ() - archer.getZ();
		float speed = crossbow ? CROSSBOW_SPEED : BOW_SPEED;
		// Aims higher for a slower arrow, which drops more on the way.
		double drop = Math.hypot(x, z) * 0.2 * (BOW_SPEED * BOW_SPEED) / (speed * speed);
		float skill = (float) (Companions.skillsOf(archer).bonus(Skill.ARCHER) / Skill.ARCHER.bonus(SkillLevels.LEGENDARY));
		Projectile.spawnProjectileUsingShoot(arrow, level, ammunition, x, y + drop, z, speed, STRAY + (STRAY_AT_LEGENDARY - STRAY) * skill);
		archer.playSound(crossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT, 1, 0.9F + archer.getRandom().nextFloat() * 0.2F);
	}
}
