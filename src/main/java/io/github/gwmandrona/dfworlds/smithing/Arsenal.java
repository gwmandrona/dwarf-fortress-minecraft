package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.rune.Runes;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/** Weapons and armor that others have made, carried and lost. */
public final class Arsenal {
	/** A halberd is of no use to those who always step as close as they can. */
	private static final List<Arms> FOR_MOBS = List.of(Arms.GREATSWORD, Arms.HAMMER, Arms.FLAIL, Arms.DAGGER);
	/** How often a leader loses the weapon that people know them by. */
	private static final float LEFT_BEHIND = 0.2F;
	private static final int MOST_FAMOUS = 400;
	/** One in so many weapons that history knows has runes, and one in so many rare finds. */
	private static final int RUNED = 4;

	private Arsenal() {
	}

	/** An alloy that somebody could have made. The better ones are rarer. */
	public static Alloy alloy(Ring ring, Metal base, Random random) {
		Addition first = Addition.values()[random.nextInt(Ring.SIZE)];
		int luck = random.nextInt(100);
		if (luck < 55) {
			return ring.melt(base, first, null);
		}
		if (luck < 85) {
			Alloy pair = ring.melt(base, first, Addition.values()[random.nextInt(Ring.SIZE)]);
			return pair.isSpoiled() ? ring.melt(base, first, null) : pair;
		}
		return ring.melt(base, first, ring.neighbors(first).get(random.nextInt(2)));
	}

	/** Makes it of some alloy, if it is made of a metal that can be alloyed. */
	public static ItemStack ofSomeAlloy(ServerLevel level, ItemStack stack, Random random) {
		for (Metal metal : Metal.values()) {
			if (metal.takesAdditions() && Cast.formOf(stack, metal) != null) {
				return Cast.of(alloy(Melting.ring(level), metal, random)).stamp(stack);
			}
		}
		return stack;
	}

	/** What a find has besides its spells. */
	public static ItemStack enrich(ServerLevel level, ItemStack stack, Tier tier, String name, Random random) {
		if (!stack.is(Forge.METALWORK) || tier == Tier.FINE) {
			return stack;
		}
		if (random.nextBoolean()) {
			ofSomeAlloy(level, stack, random);
		} else {
			Traits.grant(stack, Grant.MAKER, Trait.values()[random.nextInt(Trait.values().length)], 1);
		}
		if (!name.isEmpty()) {
			Chronicle.invent(stack, name, random);
		}
		return stack;
	}

	/** Some of the rarer finds have runes. */
	public static void perhapsRuned(ServerLevel level, ItemStack stack, Tier tier, Random random) {
		if (tier != Tier.FINE && random.nextInt(RUNED) == 0) Runes.inscribe(level, stack, random);
	}

	/**
	 * Arms a fighter of some people.
	 *
	 * @param usual what they carry if they have nothing better
	 * @param race  creature id, such as DWARF
	 * @param id    the historical figure's id, or -1 for one of many. Somebody whom history knows always carries the same.
	 */
	public static void arm(ServerLevel level, Mob mob, ItemStack usual, String race, int id) {
		Random random = id < 0 ? new Random(level.getRandom().nextLong()) : new Random(id * 0x9E3779B97F4A7C15L);
		if (id < 0 && random.nextInt(5) < 3) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, usual);
			return;
		}
		List<Metal> metals = new ArrayList<>(Metal.knownTo(race.toUpperCase(java.util.Locale.ROOT)));
		// Nobody hands out the best to everybody.
		metals.removeIf(metal -> metal == Metal.ADAMANTINE || metal == Metal.PLATINUM || id < 0 && metal != Metal.BRONZE && metal != Metal.IRON);
		Metal metal = id < 0 ? metals.get(random.nextInt(metals.size())) : metals.getLast() == Metal.SILVER ? Metal.BRONZE : metals.getLast();
		Arms arms = FOR_MOBS.get(random.nextInt(id < 0 ? FOR_MOBS.size() : FOR_MOBS.size() - 1));
		ItemStack weapon = new ItemStack(Cast.itemOf(metal.itemOf(arms)));
		if (id >= 0) {
			Workmanship.mark(weapon, Quality.roll(8, random).atLeast(Quality.SUPERIOR), "");
			ofSomeAlloy(level, weapon, random);
			String name = Smith.name(arms, random);
			weapon.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(style -> style.withColor(ChatFormatting.AQUA).withItalic(false)));
			Chronicle.invent(weapon, name, random);
			if (random.nextInt(RUNED) == 0) Runes.inscribe(level, weapon, random);
			mob.setDropChance(EquipmentSlot.MAINHAND, LEFT_BEHIND);
		}
		mob.setItemSlot(EquipmentSlot.MAINHAND, weapon);
	}

	/** What the knowledge, the fame and the metals in a thing add to its worth, in copper. */
	public static double worth(ItemStack stack) {
		int levels = 0;
		for (Grant grant : Traits.of(stack).grants()) {
			levels += grant.source().equals(Grant.METAL) ? 0 : grant.level();
		}
		return stack.getMaxStackSize() > 1 ? 0 : levels * 10 + Runes.worth(stack) + Math.min(MOST_FAMOUS, Chronicle.of(stack).renown() * 3);
	}
}
