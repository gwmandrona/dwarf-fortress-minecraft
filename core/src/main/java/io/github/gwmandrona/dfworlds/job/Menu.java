package io.github.gwmandrona.dfworlds.job;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** What a tavern serves, and how its guests ask for it without saying so. */
public final class Menu {
	/**
	 * @param about for whoever serves, so that the hints can be understood
	 * @param hints what a guest who wants it says
	 */
	public record Dish(String name, String about, List<String> hints) {
	}

	private static final List<Dish> FOOD = List.of(
		new Dish("Hot Stew", "warm and filling", List.of("I am frozen to the bone. Something to warm my hands on.", "I have not eaten since yesterday, and I want a spoon in my hand.", "Whatever is bubbling in that pot smells right.")),
		new Dish("Bread and Cheese", "plain and cheap", List.of("Nothing fancy. What a shepherd has for lunch.", "My stomach is not what it was. Something plain, and dry.", "Just a bite that I can wrap up and take along.")),
		new Dish("Honey Cake", "sweet", List.of("My mother made one for every birthday. I am homesick today.", "Do the bees around here do good work?", "I have a sweet tooth, and nobody at home to scold me.")));

	private static final List<Dish> DWARVEN = List.of(
		new Dish("Dwarven Ale", "light, for a long evening", List.of("A small one. I still have a shift tomorrow.", "Something with foam on it, and not too strong.", "I mean to sit here for hours, so nothing that knocks me over.")),
		new Dish("Dwarven Wine", "dark and fine, from mushrooms", List.of("We have something to celebrate. In a good cup, please.", "Something from the plump helmets, pressed and aged.", "My wife says I have no taste. I will show her.")),
		new Dish("Dwarven Rum", "the strongest there is", List.of("I want to forget this day. All of it.", "Something that would clean a rusty pick.", "The strongest you have. I lost a bet.")));
	private static final List<Dish> ELVEN = List.of(
		new Dish("Strawberry Wine", "soft and fruity", List.of("Something that tastes of early summer.", "Is there anything made of berries?", "A gentle one, that was picked and not brewed.")),
		new Dish("Sunshine", "golden, and stronger than it looks", List.of("I dance tonight. Something with fire in it.", "I want to see the day again, at the bottom of a cup.", "Something golden, and I do not mean honey.")));
	private static final List<Dish> HUMAN = List.of(
		new Dish("Longland Beer", "cold and simple", List.of("I plowed all day. Something cold, with foam on it.", "What everybody else is having. In a big mug.", "Something made of barley.")),
		new Dish("Mead", "strong, from an old recipe", List.of("What my grandfather drank, when they still had heroes.", "Something old that goes to the head.", "I sing better after a horn of it.")));

	private Menu() {
	}

	/** Three things to eat and what this people drinks. */
	public static List<Dish> of(String race) {
		List<Dish> menu = new ArrayList<>(switch (race) {
			case "DWARF" -> DWARVEN;
			case "ELF" -> ELVEN;
			default -> HUMAN;
		});
		menu.addAll(FOOD);
		return List.copyOf(menu);
	}

	/** What someone always has. It never changes, so whoever serves them can learn it. */
	public static int usual(int figure, int dishes) {
		return Math.floorMod(figure * 31 + 7, dishes);
	}

	/** @param known true if they have been served by this player before, and expect to be remembered */
	public static String order(Dish dish, boolean known, Random random) {
		return known ? List.of("The usual, please.", "Ah, you again. You know what I have.", "Same as last time.").get(random.nextInt(3)) : dish.hints().get(random.nextInt(dish.hints().size()));
	}
}
