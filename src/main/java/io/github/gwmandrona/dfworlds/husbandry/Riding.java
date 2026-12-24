package io.github.gwmandrona.dfworlds.husbandry;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Steering an animal that Minecraft has no saddle for. Runs on the server and in the rider's game. */
public final class Riding {
	private static final float SIDEWAYS = 0.5F;
	private static final float BACKWARDS = 0.25F;
	private static final float ON_LAND = 0.5F;
	/** How deep a mount that cannot dive goes. */
	private static final double DEEP = 0.5;
	private static final double RISE = 0.04;

	private Riding() {
	}

	/** True for an animal that does what its rider wants. */
	public static boolean carries(LivingEntity mount) {
		return mount instanceof Mob && Animals.paceOf(mount) > 0;
	}

	private static boolean dives(LivingEntity mount) {
		return mount instanceof Axolotl && mount.isInWater();
	}

	public static Vec3 input(LivingEntity mount, Player rider) {
		float forward = rider.zza <= 0 ? rider.zza * BACKWARDS : rider.zza;
		float sideways = rider.xxa * SIDEWAYS;
		if (!dives(mount)) {
			return new Vec3(sideways, 0, forward);
		}
		double pitch = Math.toRadians(rider.getXRot());
		return new Vec3(sideways, -Math.sin(pitch) * forward, Math.cos(pitch) * forward);
	}

	public static float speed(LivingEntity mount) {
		float pace = Animals.paceOf(mount);
		return mount instanceof Axolotl && !mount.isInWater() ? pace * ON_LAND : pace;
	}

	public static void turn(LivingEntity mount, Player rider) {
		mount.setYRot(rider.getYRot() % 360);
		mount.setXRot(rider.getXRot() * 0.5F % 360);
		mount.yRotO = mount.yBodyRot = mount.yHeadRot = mount.getYRot();
		if (mount instanceof Spider spider) {
			// Otherwise only the server knows that it is at a wall, and the rider's game does the moving.
			spider.setClimbing(spider.horizontalCollision);
		}
		if (!dives(mount) && mount.isInWater() && mount.getFluidHeight(FluidTags.WATER) > DEEP) {
			mount.setDeltaMovement(mount.getDeltaMovement().add(0, RISE, 0));
		}
	}
}
