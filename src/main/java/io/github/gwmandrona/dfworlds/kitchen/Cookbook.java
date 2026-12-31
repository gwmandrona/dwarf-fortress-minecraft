package io.github.gwmandrona.dfworlds.kitchen;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The recipes that each player knows. They survive death, but another character has their own. */
public final class Cookbook {
	/** Whole recipes and not only their names, so that a town that falls takes nothing out of anybody's book. */
	private static final AttachmentType<List<Recipe>> RECIPES = AttachmentRegistry.create(Cookery.id("cookbook"), builder -> builder.persistent(Codecs.RECIPE.listOf()).copyOnDeath());
	/** Orders of cooks that a player has filled, as town and period. */
	private static final AttachmentType<List<String>> FILLED = AttachmentRegistry.create(Cookery.id("cook_orders"), builder -> builder.persistent(Codec.STRING.listOf()).copyOnDeath());
	private static final int KEPT = 40, LEARNED = 120;
	private static final double GUESS = 0.25, PER_LEVEL = 0.05;

	private Cookbook() {}

	/** Those of whole peoples always as the mod has them now. */
	public static List<Recipe> of(ServerPlayer player) {
		return player.getAttachedOrElse(RECIPES, List.<Recipe>of()).stream().map(r -> {
			Recipe now = Recipe.of(r.key(), Recipe.KNOWN);
			return now == null ? r : now;
		}).toList();
	}

	public static boolean knows(ServerPlayer player, Recipe recipe) { return of(player).stream().anyMatch(r -> r.key().equals(recipe.key()) && r.title().equals(recipe.title())); }

	/** @param how how they found out, such as "Written in your cookbook" @return false if they knew it */
	public static boolean learn(ServerPlayer player, Recipe recipe, String how) {
		if (knows(player, recipe)) return false;
		List<Recipe> all = new ArrayList<>(of(player));
		all.add(recipe);
		player.setAttached(RECIPES, List.copyOf(all));
		if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.COOK, LEARNED);
		player.sendSystemMessage(Component.literal(how + ": ").withStyle(ChatFormatting.GOLD).append(Component.literal(recipe.title() + ". " + needs(recipe) + ".").withStyle(ChatFormatting.GRAY)));
		KitchenPayloads.sendBook(player, false);
		return true;
	}

	/** What goes into it, in words. */
	public static String needs(Recipe recipe) {
		List<String> words = new ArrayList<>();
		for (String need : recipe.needs().stream().distinct().toList()) {
			long count = recipe.needs().stream().filter(need::equals).count();
			String word = Recipe.isOpen(need) ? Fare.valueOf(need).any().toLowerCase(Locale.ROOT) : Alchemy.stackOf(need).getHoverName().getString().toLowerCase(Locale.ROOT);
			words.add(count > 1 ? count + " x " + word : word);
		}
		return Names.sentences(String.join(", ", words));
	}

	/** Null if this world has no such dish. */
	static Recipe find(ServerLevel level, String key) {
		Recipe known = Recipe.of(key, Recipe.KNOWN);
		String[] parts = key.split("\\.");
		StoryLevel story = Cookery.storyOf(level);
		if (known != null || parts.length != 3 || !parts[0].equals("site") || story == null) return known;
		return story.place(Integer.parseInt(parts[1])).map(place -> Cookery.dishOf(level, place, parts[2].toUpperCase(Locale.ROOT))).orElse(null);
	}

	/** Whoever eats something new may find out how it is made. */
	static void taste(ServerPlayer player, Serving serving) {
		if (serving.dish().recipe().isEmpty()) return;
		Recipe recipe = find(player.level(), serving.dish().recipe());
		if (recipe == null || !recipe.title().equals(serving.dish().title()) || knows(player, recipe)) return;
		if (player.getRandom().nextDouble() < GUESS + PER_LEVEL * PlayerSkills.of(player).level(Skill.COOK)) learn(player, recipe, "You can taste how it is made");
		else player.sendSystemMessage(Component.literal("You wonder what is in it. Another plate might tell you.").withStyle(ChatFormatting.GRAY));
	}

	static boolean hasFilled(ServerPlayer player, String order) { return player.getAttachedOrElse(FILLED, List.<String>of()).contains(order); }

	static void fill(ServerPlayer player, String order) {
		List<String> all = new ArrayList<>(player.getAttachedOrElse(FILLED, List.<String>of()));
		all.add(order);
		player.setAttached(FILLED, List.copyOf(all.subList(Math.max(0, all.size() - KEPT), all.size())));
	}

	static void forget(ServerPlayer player) {
		player.removeAttached(RECIPES);
		player.removeAttached(FILLED);
	}
}
