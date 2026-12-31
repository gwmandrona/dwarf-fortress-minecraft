package io.github.gwmandrona.dfworlds.kitchen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** How dishes and recipes are saved and sent. */
final class Codecs {
	private Codecs() {}

	static <E extends Enum<E>> Codec<E> named(Class<E> type) { return Codec.STRING.xmap(name -> Enum.valueOf(type, name), Enum::name); }

	/** A list and no map, because the first one is the main one. */
	static final Codec<Map<Boon, Integer>> BOONS = Codec.STRING.listOf().xmap(list -> {
		Map<Boon, Integer> boons = new LinkedHashMap<>();
		for (String each : list) boons.put(Boon.valueOf(each.substring(0, each.indexOf(' '))), Integer.parseInt(each.substring(each.indexOf(' ') + 1)));
		return Collections.unmodifiableMap(boons);
	}, boons -> boons.entrySet().stream().map(e -> e.getKey().name() + " " + e.getValue()).toList());

	static final Codec<Dish> DISH = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.optionalFieldOf("recipe", "").forGetter(Dish::recipe),
		Codec.STRING.fieldOf("title").forGetter(Dish::title),
		named(Style.class).fieldOf("style").forGetter(Dish::style),
		BOONS.fieldOf("boons").forGetter(Dish::boons),
		Codec.INT.fieldOf("minutes").forGetter(Dish::minutes),
		Codec.INT.fieldOf("filling").forGetter(Dish::filling),
		Codec.INT.fieldOf("color").forGetter(Dish::color),
		named(Fare.class).listOf().fieldOf("fares").forGetter(Dish::fares)
	).apply(i, Dish::new));

	static final Codec<Recipe> RECIPE = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("key").forGetter(Recipe::key),
		Codec.STRING.fieldOf("people").forGetter(Recipe::people),
		Codec.INT.fieldOf("site").forGetter(Recipe::site),
		Codec.STRING.fieldOf("title").forGetter(Recipe::title),
		named(Style.class).fieldOf("style").forGetter(Recipe::style),
		BOONS.fieldOf("boons").forGetter(Recipe::boons),
		Codec.STRING.listOf().fieldOf("needs").forGetter(Recipe::needs),
		Codec.STRING.optionalFieldOf("note", "").forGetter(Recipe::note)
	).apply(i, Recipe::new));

	static final Codec<Meals.Course> COURSE = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("title").forGetter(Meals.Course::title),
		BOONS.fieldOf("boons").forGetter(Meals.Course::boons),
		Codec.INT.fieldOf("ticks").forGetter(Meals.Course::ticks)
	).apply(i, Meals.Course::new));

	static final Codec<Meals> MEALS = RecordCodecBuilder.create(i -> i.group(
		COURSE.optionalFieldOf("meal", Meals.Course.NONE).forGetter(Meals::meal),
		COURSE.optionalFieldOf("drink", Meals.Course.NONE).forGetter(Meals::drink)
	).apply(i, Meals::new));
}
