package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.creature.Challenge;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.husbandry.Cavalry;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Brings out whoever lies in wait beside a road. */
public final class Foes {
	private Foes() {
	}

	/** True where bears hunt instead of wolves. */
	public static boolean areBears(DfTerrain terrain, int x, int z) {
		Biome land = terrain.column(x, z).dfBiome();
		return land == Biome.TUNDRA || land == Biome.GLACIER;
	}

	/**
	 * Puts them around their victim, on two sides.
	 *
	 * @param size how many come. Of bears, it is half as many.
	 * @return those who found a place to stand
	 */
	public static List<Mob> surround(ServerLevel level, StoryLevel story, SurfaceHeight ground, Peril peril, boolean bears, LivingEntity victim, int distance, int size) {
		if (peril.kind() == Peril.Kind.ANIMALS && bears) {
			size = Math.max(1, size / 2);
		}
		RandomSource random = level.getRandom();
		List<Mob> foes = new ArrayList<>();
		double side = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < size; i++) {
			double angle = side + (i % 2) * Math.PI + (random.nextDouble() - 0.5);
			BlockPos pos = SafeGround.near(level, ground, victim.getBlockX() + (int) (Math.cos(angle) * distance),
				victim.getBlockZ() + (int) (Math.sin(angle) * distance), 5).orElse(null);
			Mob foe = pos == null ? null : switch (peril.kind()) {
				case ANIMALS -> animal(level, pos, bears ? EntityTypes.POLAR_BEAR : EntityTypes.WOLF);
				case UNDEAD -> undead(level, pos, i % 3 == 2 ? EntityTypes.SKELETON : EntityTypes.ZOMBIE);
				case BANDITS -> NamedCreatures.spawnBandit(level, pos, null, peril.who(),
					story.place(peril.site()).map(camp -> Goods.peopleOf(story.history(), camp.site())).orElse("HUMAN"));
				case PATROL -> NamedCreatures.spawnSoldier(level, pos, null, peril.who(),
					story.history().entity(peril.who()).map(Entity::race).orElse("HUMAN"));
			};
			if (foe != null) {
				if (peril.kind() == Peril.Kind.PATROL) {
					Cavalry.equip(level, foe, peril.who(), story.history().entity(peril.who()).map(Entity::race).orElse("HUMAN"), true);
				}
				// These do not wait for an answer.
				if (peril.kind() == Peril.Kind.PATROL && victim instanceof ServerPlayer player) Challenge.call(player, peril.who());
				foe.setTarget(victim);
				foes.add(foe);
			}
		}
		return foes;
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
