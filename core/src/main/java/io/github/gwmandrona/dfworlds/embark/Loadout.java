package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.creature.Skill;
import java.util.EnumMap;
import java.util.Map;

/**
 * The skills and goods a new character starts with. As when embarking in Dwarf Fortress, both are paid from one pool of
 * points, so more of one means less of the other.
 *
 * @param skills levels
 * @param goods helpings
 */
public record Loadout(Map<Skill, Integer> skills, Map<Good, Integer> goods) {
	public static final int POINTS = 50;
	/** Proficient. Everything beyond is learned in play. */
	public static final int HIGHEST_SKILL = 5;
	public static final Loadout EMPTY = new Loadout(Map.of(), Map.of());

	public Loadout {
		skills = withoutZeros(Skill.class, skills);
		goods = withoutZeros(Good.class, goods);
	}

	private static <K extends Enum<K>> Map<K, Integer> withoutZeros(Class<K> type, Map<K, Integer> amounts) {
		Map<K, Integer> kept = new EnumMap<>(type);
		amounts.forEach((key, amount) -> {
			if (amount != 0) {
				kept.put(key, amount);
			}
		});
		return Map.copyOf(kept);
	}

	/** Each level costs as many points as its number: 1 for the first, 2 more for the second. */
	public static int skillCost(int level) {
		return level * (level + 1) / 2;
	}

	public int level(Skill skill) {
		return skills.getOrDefault(skill, 0);
	}

	public int helpings(Good good) {
		return goods.getOrDefault(good, 0);
	}

	public int cost() {
		return skills.values().stream().mapToInt(Loadout::skillCost).sum()
			+ goods.entrySet().stream().mapToInt(e -> e.getKey().price() * e.getValue()).sum();
	}

	public int pointsLeft() {
		return POINTS - cost();
	}

	/** A copy with another level of this skill. It may break the rules, so check {@link #isAllowed}. */
	public Loadout with(Skill skill, int level) {
		Map<Skill, Integer> next = new EnumMap<>(Skill.class);
		next.putAll(skills);
		next.put(skill, level);
		return new Loadout(next, goods);
	}

	/** A copy with another amount of this good. It may break the rules, so check {@link #isAllowed}. */
	public Loadout with(Good good, int helpings) {
		Map<Good, Integer> next = new EnumMap<>(Good.class);
		next.putAll(goods);
		next.put(good, helpings);
		return new Loadout(skills, next);
	}

	/** A copy without the goods that only another people has. */
	public Loadout soldTo(String race) {
		Map<Good, Integer> next = new EnumMap<>(Good.class);
		goods.forEach((good, helpings) -> {
			if (good.isSoldTo(race)) {
				next.put(good, helpings);
			}
		});
		return new Loadout(skills, next);
	}

	/** @param race creature id in upper case, or an empty string for an outsider */
	public boolean isAllowed(String race) {
		// The limits come first, so that absurd amounts cannot overflow the cost.
		return skills.values().stream().allMatch(level -> level > 0 && level <= HIGHEST_SKILL)
			&& goods.entrySet().stream().allMatch(e -> e.getValue() > 0 && e.getValue() <= e.getKey().most() && e.getKey().isSoldTo(race))
			&& cost() <= POINTS;
	}

	/** A sound choice for each people, for those who want to start at once. */
	public static Loadout usual(String race) {
		return switch (race) {
			case "DWARF" -> new Loadout(Map.of(Skill.AXEMAN, 3, Skill.FIGHTER, 1, Skill.ARMOR_USER, 2),
				Map.of(Good.STONE_AXE, 1, Good.STONE_PICKAXE, 1, Good.LEATHER_CHESTPLATE, 1, Good.LEATHER_BOOTS, 1,
					Good.BREAD, 3, Good.DWARVEN_ALE, 1, Good.TORCH, 2, Good.WHITE_BED, 1));
			case "ELF" -> new Loadout(Map.of(Skill.ARCHER, 3, Skill.AMBUSHER, 3),
				Map.of(Good.BOW, 1, Good.ARROW, 3, Good.STONE_SPEAR, 1, Good.LEATHER_BOOTS, 1,
					Good.APPLE, 3, Good.STRAWBERRY_WINE, 1, Good.TORCH, 1, Good.WHITE_BED, 1));
			case "GOBLIN" -> new Loadout(Map.of(Skill.SPEARMAN, 3, Skill.FIGHTER, 2, Skill.AMBUSHER, 2),
				Map.of(Good.STONE_SPEAR, 1, Good.STONE_PICKAXE, 1, Good.LEATHER_CHESTPLATE, 1, Good.LEATHER_LEGGINGS, 1,
					Good.COOKED_BEEF, 2, Good.SWAMP_WHISKEY, 1, Good.TORCH, 1, Good.WHITE_BED, 1));
			case "HUMAN" -> new Loadout(Map.of(Skill.SWORDSMAN, 3, Skill.SHIELD_USER, 2),
				Map.of(Good.STONE_SWORD, 1, Good.SHIELD, 1, Good.STONE_AXE, 1, Good.LEATHER_CHESTPLATE, 1,
					Good.BREAD, 2, Good.LONGLAND_BEER, 1, Good.WHITE_BED, 1, Good.TORCH, 1));
			default -> new Loadout(Map.of(Skill.SPEARMAN, 2, Skill.AMBUSHER, 3),
				Map.of(Good.STONE_SPEAR, 1, Good.STONE_AXE, 1, Good.STONE_PICKAXE, 1, Good.LEATHER_CHESTPLATE, 1,
					Good.COOKED_BEEF, 2, Good.TORCH, 2, Good.OAK_LOG, 1, Good.WHITE_BED, 1));
		};
	}
}
