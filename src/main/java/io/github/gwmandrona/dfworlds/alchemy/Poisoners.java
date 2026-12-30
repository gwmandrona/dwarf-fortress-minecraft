package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import com.mojang.serialization.Codec;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

/** Some bandits have bought flasks, or robbed an alchemist. They throw them before they come close, and drop what is left. */
final class Poisoners {
	private static final int ONE_IN = 6, CARRIES = 2;
	private static final double NEAREST = 5, FARTHEST = 14;
	private static final int PAUSE = 160;
	/** Works about as long as somebody needs to get out of reach. */
	private static final int SECONDS = 4;

	/** Flasks that somebody has left. Everyone is looked at once, so that nobody gets new ones. */
	private static final AttachmentType<Integer> FLASKS = AttachmentRegistry.createPersistent(Alchemy.id("flasks"), Codec.INT);

	private Poisoners() {}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof PathfinderMob mob) || !CreatureModule.isDfLevel(level) || MobRoles.of(mob) != Role.BANDIT) return;
			if (!mob.hasAttached(FLASKS)) mob.setAttached(FLASKS, Alchemy.isRisky(level) && NamedCreatures.figureId(mob) < 0 && Math.floorMod(mob.getUUID().hashCode(), ONE_IN) == 0 ? CARRIES : 0);
			if (mob.getAttached(FLASKS) > 0) arm(mob, mob.getAttached(FLASKS));
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob mob && mob.getAttachedOrElse(FLASKS, 0) > 0 && mob.level() instanceof ServerLevel level && mob.getKillCredit() instanceof net.minecraft.server.level.ServerPlayer) {
				mob.spawnAtLocation(level, flask(level, mob));
			}
		});
	}

	/** Gives somebody flasks and the wish to throw them. */
	static void arm(PathfinderMob mob, int flasks) {
		mob.setAttached(FLASKS, flasks);
		((MobAccessor) mob).dfworlds$goals().addGoal(1, new Hurl(mob));
	}

	static int flasks(Mob mob) { return mob.getAttachedOrElse(FLASKS, 0); }

	/** The same kind for the same bandit. */
	private static ItemStack flask(ServerLevel level, Mob mob) {
		Rules rules = Alchemy.rules(level);
		int essence = new Random(mob.getUUID().getMostSignificantBits()).nextInt(Rules.ESSENCES);
		return BrewItem.stack(new Vial(new Brew(Form.FLASK, rules.virtue(essence), Optional.empty(), Optional.empty(), 1, Grade.CRUDE, rules.essence(essence).color()), SECONDS, 0), 1);
	}

	private static final class Hurl extends Goal {
		private final PathfinderMob mob;
		private long next;

		private Hurl(PathfinderMob mob) {
			this.mob = mob;
			setFlags(EnumSet.of(Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = mob.getTarget();
			if (target == null || !target.isAlive() || flasks(mob) <= 0 || mob.level().getGameTime() < next || !(mob.level() instanceof ServerLevel level) || !Alchemy.isRisky(level)) return false;
			double far = mob.distanceTo(target);
			return far >= NEAREST && far <= FARTHEST && mob.getSensing().hasLineOfSight(target) && isClear(level, target);
		}

		/** Even bandits look out for their own. */
		private boolean isClear(ServerLevel level, LivingEntity target) {
			List<Mob> close = level.getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(4), other -> other != target && MobRoles.of(other) == Role.BANDIT);
			return close.isEmpty();
		}

		@Override
		public boolean canContinueToUse() { return false; }

		@Override
		public void start() {
			ServerLevel level = (ServerLevel) mob.level();
			LivingEntity target = mob.getTarget();
			next = level.getGameTime() + PAUSE;
			mob.setAttached(FLASKS, flasks(mob) - 1);
			double dx = target.getX() - mob.getX(), dz = target.getZ() - mob.getZ(), far = Math.sqrt(dx * dx + dz * dz);
			mob.getLookControl().setLookAt(target);
			mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			mob.playSound(SoundEvents.WITCH_THROW, 1, 0.8F);
			Projectile.spawnProjectileUsingShoot(ThrownFlask::new, level, flask(level, mob), mob, dx, target.getY() - mob.getEyeY() + 0.5 + far * 0.2, dz, 0.75F, 4);
		}
	}
}
