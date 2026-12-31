package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.GuildWork;
import io.github.gwmandrona.dfworlds.guild.Secret;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.story.Legends;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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
			join(repaired, worst, made);
			return;
		}
		int bars = (int) grid.stream().filter(part -> part.is(ConventionalItemTags.INGOTS)).count();
		Quality quality = Quality.roll(PlayerSkills.of(smith).level(Skill.METALSMITH), ThreadLocalRandom.current());
		if (quality.compareTo(Quality.EXCEPTIONAL) < 0 && Secrets.works(smith, Secret.TRUE_EYE, 3)) quality = Quality.values()[quality.ordinal() + 1];
		Workmanship.mark(made, quality, Legends.nameOf(smith));
		GuildWork.made(smith, made);
		if (Secrets.has(smith, Secret.HIDDEN_FOLD)) Traits.grant(made, "guild", Trait.values()[Math.floorMod(Secrets.mark(smith), Trait.values().length)], 1);
		if (bars > 1 && Secrets.works(smith, Secret.NOTHING_WASTED, 4)) {
			Purse.give(smith, grid.stream().filter(part -> part.is(ConventionalItemTags.INGOTS)).findFirst().orElseThrow().copyWithCount(1));
			smith.sendOverlayMessage(Component.literal("Nothing wasted: a bar is left over."));
		}
		boolean isInspired = quality == Quality.MASTERWORK || quality == Quality.EXCEPTIONAL && ThreadLocalRandom.current().nextInt(3) == 0;
		if (isInspired) {
			Trait trait = Trait.values()[ThreadLocalRandom.current().nextInt(Trait.values().length)];
			Traits.grant(made, Grant.MAKER, trait, 1);
			smith.sendSystemMessage(Component.literal("This one came out " + trait.title().toLowerCase(Locale.ROOT) + ".").withStyle(ChatFormatting.AQUA));
		}
		if (quality == Quality.MASTERWORK) {
			smith.sendSystemMessage(Component.literal("You have created a masterpiece! ").withStyle(ChatFormatting.GOLD).append(made.getDisplayName()));
			smith.level().playSound(null, smith.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1, 0.7F);
		}
		EverydaySkills.smithed(smith, bars);
	}

	/** What two things have in common stays in what is made of both, and so does the greater past. */
	private static void join(List<ItemStack> parts, ItemStack worst, ItemStack made) {
		Cast alloy = Cast.of(worst);
		if (alloy != null && parts.stream().allMatch(part -> alloy.equals(Cast.of(part)))) {
			alloy.stamp(made);
		}
		ItemStack famous = parts.stream().max(Comparator.comparingDouble(part -> Chronicle.of(part).renown())).orElseThrow();
		for (ItemStack kept : List.of(worst, famous)) {
			String source = kept == worst ? Grant.MAKER : Grant.DEEDS;
			List<Grant> given = Traits.of(kept).grants().stream().filter(grant -> grant.source().equals(source)).toList();
			if (!given.isEmpty()) {
				Traits.grant(made, source, given);
			}
		}
		if (famous.has(Chronicle.TYPE)) {
			made.set(Chronicle.TYPE, famous.get(Chronicle.TYPE));
			if (famous.has(DataComponents.CUSTOM_NAME)) {
				made.set(DataComponents.CUSTOM_NAME, famous.get(DataComponents.CUSTOM_NAME));
			}
		}
	}
}
