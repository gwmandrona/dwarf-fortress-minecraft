package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.story.Legends;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What happens when a player makes something of metal. */
public final class Forge {
	/** Weapons, tools and armor that can be made better or worse. */
	public static final TagKey<Item> METALWORK = TagKey.create(Registries.ITEM, Metals.id("metalwork"));

	private Forge() {
	}

	/**
	 * Called as a player takes what they made, before it is in their inventory, and while the ingredients are still on the
	 * grid. The quality is decided here and not when the result is first shown, or players could wait for a good one.
	 */
	public static void made(ItemStack made, Player player) {
		if (!(player instanceof ServerPlayer smith) || !made.is(METALWORK) || !EverydaySkills.learns(smith)) {
			return;
		}
		if (!(smith.containerMenu instanceof AbstractCraftingMenu table) || Workmanship.of(made) != null) {
			return;
		}
		List<ItemStack> grid = table.getInputGridSlots().stream().map(Slot::getItem).filter(part -> !part.isEmpty()).toList();
		List<ItemStack> repaired = grid.stream().filter(part -> part.is(made.getItem())).toList();
		if (!repaired.isEmpty()) {
			// Two put together are only as good as the worse of them.
			ItemStack worst = repaired.stream().min(Comparator.comparing(Workmanship::qualityOf)).orElseThrow();
			Workmanship.mark(made, Workmanship.qualityOf(worst), Workmanship.of(worst) == null ? "" : Workmanship.of(worst).maker());
			return;
		}
		int bars = (int) grid.stream().filter(part -> part.is(ConventionalItemTags.INGOTS)).count();
		Quality quality = Quality.roll(PlayerSkills.of(smith).level(Skill.METALSMITH), ThreadLocalRandom.current());
		Workmanship.mark(made, quality, Legends.nameOf(smith));
		if (quality == Quality.MASTERWORK) {
			smith.sendSystemMessage(Component.literal("You have created a masterpiece! ").withStyle(ChatFormatting.GOLD).append(made.getDisplayName()));
			smith.level().playSound(null, smith.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1, 0.7F);
		}
		EverydaySkills.smithed(smith, bars);
	}
}
