package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Form;
import io.github.gwmandrona.dfworlds.lore.Book;
import io.github.gwmandrona.dfworlds.model.Artifact;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Artifacts from history as items a player can carry. */
final class Relics {
	private static final String ID = "dfworlds_artifact";

	private Relics() {}

	static ItemStack create(ServerLevel level, Artifact artifact, History history) {
		String form = artifact.fields().get("form");
		ItemStack stack = form == null ? new ItemStack(itemFor(artifact.itemSubtype() + " " + artifact.itemType()))
			: Masterwork.create(level.registryAccess(), Form.valueOf(form), artifact.material());
		Component name = Component.literal(Names.title(artifact.name())).withStyle(ChatFormatting.GOLD);
		stack.set(DataComponents.CUSTOM_NAME, name);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		List<Component> lore = new ArrayList<>();
		String kind = (artifact.material() + " " + (artifact.itemSubtype().isBlank() ? artifact.itemType() : artifact.itemSubtype())).trim();
		if (form != null) Masterwork.lines(artifact.description()).forEach(line -> lore.add(Component.literal(line)));
		else if (!kind.isEmpty()) lore.add(Component.literal(Names.sentences(kind)));
		Teller teller = new Teller(history);
		history.eventsAbout(artifact).stream().map(teller::tell).flatMap(java.util.Optional::stream).limit(3)
			.forEach(line -> lore.add(Component.literal(line)));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(ID, artifact.id()));
		if (stack.is(Items.WRITTEN_BOOK)) {
			Books.write(stack, words(artifact, history));
			if (artifact.itemType().equalsIgnoreCase("slab")) Books.carve(stack, artifact);
			// Named after itself, not after what is written in it.
			stack.set(DataComponents.CUSTOM_NAME, name);
		}
		return stack;
	}

	/** What stands in it. If the export does not say, all that can be read is where it came from. */
	private static Book words(Artifact artifact, History history) {
		return history.library().scribe().read(artifact).orElseGet(() -> history.library().scribe().about(artifact));
	}

	/** The artifact's id, or -1 for any other item. */
	static int idOf(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(ID, -1);
	}

	private static Item itemFor(String kind) {
		String k = kind.toLowerCase(Locale.ROOT);
		if (k.contains("axe")) return Items.IRON_AXE;
		if (k.contains("sword") || k.contains("dagger") || k.contains("scimitar") || k.contains("weapon")) return Items.IRON_SWORD;
		if (k.contains("crown") || k.contains("helm")) return Items.GOLDEN_HELMET;
		if (k.contains("shield") || k.contains("buckler")) return Items.SHIELD;
		if (k.contains("book") || k.contains("scroll") || k.contains("codex") || k.contains("slab")) return Items.WRITTEN_BOOK;
		return Items.GOLD_INGOT;
	}
}
