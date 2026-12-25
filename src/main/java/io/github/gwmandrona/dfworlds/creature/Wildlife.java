package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.husbandry.Animals;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.wilds.Game;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;

/** Wild animals keep away from people, and savage regions turn on those who cut down too much. */
public final class Wildlife {
	private static final float FLEE_DISTANCE = 8;
	/** The same where they are hunted a lot. */
	private static final float WARY_DISTANCE = 16;
	/** Animals this close to a site when they first load are its livestock. */
	private static final double LIVESTOCK_RANGE = 48;

	private record Saved(double level, long updatedAt) {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.DOUBLE.fieldOf("level").forGetter(Saved::level),
			Codec.LONG.fieldOf("updated_at").forGetter(Saved::updatedAt)).apply(instance, Saved::new));
	}

	/** Agitation by region id. */
	private static final AttachmentType<Map<String, Saved>> AGITATION =
		AttachmentRegistry.createPersistent(CreatureData.id("agitation"), Codec.unboundedMap(Codec.STRING, Saved.CODEC));

	/** Whether an animal is wild, decided once and changed when somebody feeds it. */
	private static final AttachmentType<Boolean> WILD = AttachmentRegistry.createPersistent(CreatureData.id("wild"), Codec.BOOL);

	private Wildlife() {
	}

	static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer
					&& state.is(BlockTags.LOGS) && CreatureModule.isDfLevel(serverLevel)) {
				disturb(serverLevel, pos, 1, serverPlayer);
			}
		});
	}

	/** Upsets the region's wildlife if the place is savage. A felled log counts as 1. */
	public static void disturb(ServerLevel level, BlockPos pos, double amount, ServerPlayer culprit) {
		WorldLookup lookup = ExportedWorld.of(level).lookup();
		Region region = lookup.regionAt(pos.getX(), pos.getZ());
		if (region == null || !lookup.tileAt(pos.getX(), pos.getZ()).isSavage()) {
			return;
		}
		long now = level.getGameTime();
		Agitation agitation = read(level, region);
		boolean before = agitation.isAgitated(now);
		agitation.disturb(amount, now);
		Map<String, Saved> all = new HashMap<>(level.getAttachedOrElse(AGITATION, Map.of()));
		all.put(Integer.toString(region.id()), new Saved(agitation.levelAt(now), now));
		level.setAttached(AGITATION, Map.copyOf(all));
		if (!before && agitation.isAgitated(now)) {
			culprit.sendSystemMessage(Component.literal("The wildlife here is agitated."));
		}
	}

	public static boolean isAgitated(ServerLevel level, BlockPos pos) {
		if (!level.hasAttached(AGITATION)) {
			return false;
		}
		Region region = ExportedWorld.of(level).lookup().regionAt(pos.getX(), pos.getZ());
		return region != null && read(level, region).isAgitated(level.getGameTime());
	}

	/** Makes every region of the level forget what was done to it. */
	public static void calmEverywhere(ServerLevel level) {
		level.removeAttached(AGITATION);
	}

	private static Agitation read(ServerLevel level, Region region) {
		Saved saved = level.getAttachedOrElse(AGITATION, Map.of()).get(Integer.toString(region.id()));
		return saved == null ? new Agitation(0, level.getGameTime()) : new Agitation(saved.level(), saved.updatedAt());
	}

	static void addGoals(Animal animal) {
		((MobAccessor) animal).dfworlds$goals().addGoal(1,
			new AvoidEntityGoal<>(animal, Player.class, WARY_DISTANCE, 1.0, 1.3, person -> isScaredOf(animal, person)));
	}

	private static boolean isScaredOf(Animal animal, LivingEntity person) {
		// Someone who sneaks or holds out its food can come close, and feeding it makes it tame for good.
		return isWild(animal) && !person.isCrouching() && !animal.isFood(person.getMainHandItem()) && !animal.isLeashed()
			&& (animal.distanceToSqr(person) < FLEE_DISTANCE * FLEE_DISTANCE || Game.pressureAt((ServerLevel) animal.level(), animal.blockPosition()) >= Quarry.SCARCE);
	}

	/** Someone trained it, or it forgot what it learned. */
	public static void setWild(Animal animal, boolean wild) {
		animal.setAttached(WILD, wild);
	}

	public static boolean isWild(Animal animal) {
		if (animal.isInLove()) {
			animal.setAttached(WILD, false);
		}
		return animal.getAttachedOrCreate(WILD, () -> !isLivestock(animal));
	}

	/** True for a wild animal that nobody has ever tamed, caught, led, ridden or named, and that is no part of a story. */
	public static boolean isGame(Animal animal) {
		return !animal.hasCustomName() && !animal.isLeashed() && !animal.isPersistenceRequired() && !animal.isVehicle() && !animal.isPassenger() && !(animal instanceof TamableAnimal pet && pet.isTame())
			&& !(animal instanceof AbstractHorse horse && horse.isTamed()) && animal.entityTags().stream().noneMatch(tag -> tag.startsWith("dfworlds.")) && !Animals.isTrained(animal) && isWild(animal);
	}

	private static boolean isLivestock(Animal animal) {
		if (animal.isBaby() && !animal.level().getEntitiesOfClass(Animal.class, animal.getBoundingBox().inflate(8),
				other -> other.getType() == animal.getType() && !other.isBaby() && Boolean.FALSE.equals(other.getAttached(WILD))).isEmpty()) {
			return true;
		}
		WorldLookup lookup = ExportedWorld.of((ServerLevel) animal.level()).lookup();
		Site site = lookup.nearestSite(animal.getBlockX(), animal.getBlockZ());
		return site != null && lookup.civilizationOf(site) != null
			&& lookup.distanceTo(site, animal.getBlockX(), animal.getBlockZ()) <= LIVESTOCK_RANGE;
	}
}
