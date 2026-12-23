package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.NightDangers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Something that stops a journey halfway.
 *
 * @param stop how far the traveler came, as an index into the route's stops
 * @param at   dry land near there
 */
record Ambush(Peril peril, int stop, BlockPos at) {
	/** How far from the start, and from any place on the map, an ambush can happen. */
	private static final int OUT_OF_THE_WAY = 96;
	private static final int SHORE = 64;
	/** Far enough to draw a weapon. */
	private static final int DISTANCE = 15;

	static boolean arePossible(ServerPlayer player) {
		ServerLevel level = player.level();
		return level.getGameRules().get(TravelRules.AMBUSHES) && level.getDifficulty() != Difficulty.PEACEFUL && !player.isCreative();
	}

	/** Lets chance decide, one stretch of the way after another. A good ambusher knows how to avoid one. */
	static Optional<Ambush> roll(ServerPlayer player, Plan plan, StoryLevel story, DfTerrain terrain) {
		RandomSource random = player.getRandom();
		double luck = 1 - PlayerSkills.of(player).bonus(Skill.AMBUSHER);
		for (int i = 1; i < plan.route().stops().size(); i++) {
			for (Peril peril : plan.perils().get(i)) {
				if (random.nextDouble() < peril.chance() * luck) {
					Optional<Ambush> ambush = on(plan.route(), i, peril, story, terrain);
					if (ambush.isPresent()) {
						return ambush;
					}
				}
			}
		}
		return Optional.empty();
	}

	/** Empty if there is no good spot for it on this stretch. */
	static Optional<Ambush> on(Route route, int stop, Peril peril, StoryLevel story, DfTerrain terrain) {
		Route.Stop from = route.stops().get(stop - 1), to = route.stops().get(stop), start = route.stops().getFirst();
		return SafeGround.dryLand(terrain, (from.x() + to.x()) / 2, (from.z() + to.z()) / 2, SHORE)
			.filter(at -> Math.hypot(at.getX() - start.x(), at.getZ() - start.z()) > OUT_OF_THE_WAY)
			.filter(at -> story.places().stream().noneMatch(p -> p.distance(at.getX(), at.getZ()) < p.plan().radius() + OUT_OF_THE_WAY))
			.map(at -> new Ambush(peril, stop, at));
	}

	/** Brings them out around the player, and says who they are. */
	String spring(ServerPlayer player, StoryLevel story, DfTerrain terrain, int companions) {
		ServerLevel level = player.level();
		RandomSource random = level.getRandom();
		if (peril.kind() == Peril.Kind.UNDEAD && companions == 0 && level.isDarkOutside()) {
			NightDangers.sendBogeymen(player);
			return "Something laughs in the dark.";
		}
		Biome land = terrain.column(player.getBlockX(), player.getBlockZ()).dfBiome();
		boolean bears = land == Biome.TUNDRA || land == Biome.GLACIER;
		int size = switch (level.getDifficulty()) {
			case PEACEFUL, EASY -> 2;
			case NORMAL -> 3;
			case HARD -> 4;
		} + companions;
		if (peril.kind() == Peril.Kind.ANIMALS && bears) {
			size = Math.max(1, size / 2);
		}
		List<Mob> foes = new ArrayList<>();
		double side = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < size; i++) {
			// From two sides.
			double angle = side + (i % 2) * Math.PI + (random.nextDouble() - 0.5);
			BlockPos pos = SafeGround.near(level, terrain, player.getBlockX() + (int) (Math.cos(angle) * DISTANCE),
				player.getBlockZ() + (int) (Math.sin(angle) * DISTANCE), 5).orElse(null);
			Mob foe = pos == null ? null : switch (peril.kind()) {
				case ANIMALS -> animal(level, pos, bears ? EntityTypes.POLAR_BEAR : EntityTypes.WOLF);
				case UNDEAD -> undead(level, pos, i % 3 == 2 ? EntityTypes.SKELETON : EntityTypes.ZOMBIE);
				case BANDITS -> NamedCreatures.spawnBandit(level, pos, null, peril.who(),
					story.place(peril.site()).map(camp -> Goods.peopleOf(story.history(), camp.site())).orElse("HUMAN"));
				case PATROL -> NamedCreatures.spawnSoldier(level, pos, null, peril.who(),
					story.history().entity(peril.who()).map(Entity::race).orElse("HUMAN"));
			};
			if (foe != null) {
				foe.setTarget(player);
				foes.add(foe);
			}
		}
		if (foes.isEmpty()) {
			return "You heard something, but nobody is there.";
		}
		return switch (peril.kind()) {
			case ANIMALS -> bears ? "A hungry bear has found you!" : "Wolves have followed your trail!";
			case UNDEAD -> "The dead of this cursed land have found you!";
			case BANDITS -> "Bandits block your way!";
			case PATROL -> "A patrol of " + Names.within(story.history().entityName(peril.who())) + " has found you!";
		};
	}

	private static Mob animal(ServerLevel level, BlockPos pos, EntityType<? extends Mob> type) {
		Mob animal = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		return animal != null && level.addFreshEntity(animal) ? animal : null;
	}

	private static Mob undead(ServerLevel level, BlockPos pos, EntityType<? extends Mob> type) {
		Mob dead = animal(level, pos, type);
		if (dead != null && !level.isDarkOutside()) {
			// Without it, the sun would win this fight.
			dead.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			dead.setDropChance(EquipmentSlot.HEAD, 0);
		}
		return dead;
	}
}
