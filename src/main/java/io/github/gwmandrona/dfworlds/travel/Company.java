package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.husbandry.Animals;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Everyone who comes along when a player sets out: companions who follow, pets that do not sit, animals on a lead, and
 * whatever the player rides.
 *
 * @param mount  null on foot
 * @param dead   those the player raised
 * @param behind names of companions who were told to wait, or are too far away
 */
record Company(LivingEntity mount, List<Villager> companions, List<Mob> animals, List<Mob> dead, List<String> behind) {
	private static final double PETS_WITHIN = 24;

	static Company of(ServerPlayer player) {
		List<Villager> companions = new ArrayList<>();
		List<String> behind = new ArrayList<>();
		for (Companions.Member member : Companions.partyOf(player)) {
			Villager body = member.body();
			if (body != null && !Companions.isWaiting(body) && AdventurerViews.hears(body, player)) {
				companions.add(body);
			} else {
				behind.add(AdventurerViews.nameOf(player, member.figureId()));
			}
		}
		LivingEntity mount = player.getRootVehicle() instanceof LivingEntity ridden && ridden != player ? ridden : null;
		List<Mob> animals = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(PETS_WITHIN),
			mob -> mob.isAlive() && mob != mount && !mob.isPassenger() && (mob.getLeashHolder() == player
				|| Animals.follows(mob, player) || mob instanceof TamableAnimal pet && pet.isOwnedBy(player) && !pet.isOrderedToSit() && !pet.isLeashed()));
		List<Mob> dead = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(PETS_WITHIN),
			mob -> mob.isAlive() && Necromancers.follows(mob, player));
		return new Company(mount, companions, animals, dead, behind);
	}

	/** Such as "Nambi, your mount and 2 animals", or an empty string. */
	String describe() {
		List<String> names = new ArrayList<>(companions.stream().map(c -> c.getName().getString()).toList());
		if (mount != null) {
			names.add("your " + (mount instanceof Mob mob ? Animals.nameOf(mob) : mount.getName().getString()).toLowerCase(Locale.ROOT));
		}
		if (!animals.isEmpty()) {
			names.add(animals.size() == 1 ? animals.getFirst().getName().getString() : animals.size() + " animals");
		}
		if (!dead.isEmpty()) {
			names.add(dead.size() == 1 ? "one of the dead" : dead.size() + " of the dead");
		}
		return join(names);
	}

	static String join(List<String> names) {
		return names.size() < 2 ? String.join("", names)
			: String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
	}

	/** Takes everyone there, the player at the spot itself and the others close by. */
	void moveTo(ServerPlayer player, SurfaceHeight ground, BlockPos spot, float yaw) {
		ServerLevel level = player.level();
		// The player is moved alone, and mounts again. Otherwise the game would not send them the new land first.
		player.stopRiding();
		player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), yaw, 0, true);
		player.resetFallDistance();
		if (mount != null) {
			move(level, mount, spot, yaw);
			player.startRiding(mount, true, true);
		}
		int place = 0;
		for (List<? extends Mob> group : List.of(companions, animals, dead)) {
			for (Mob each : group) {
				double angle = Math.toRadians(yaw + 90) + (place++ + 1) * 0.9;
				BlockPos beside = SafeGround.near(level, ground, spot.getX() + (int) Math.round(Math.cos(angle) * 3),
					spot.getZ() + (int) Math.round(Math.sin(angle) * 3), 2).filter(pos -> Math.abs(pos.getY() - spot.getY()) <= 3).orElse(spot);
				move(level, each, beside, yaw);
				each.getNavigation().stop();
				each.setTarget(null);
			}
		}
	}

	private static void move(ServerLevel level, Entity entity, BlockPos to, float yaw) {
		entity.teleportTo(level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), yaw, 0, false);
		entity.resetFallDistance();
	}
}
