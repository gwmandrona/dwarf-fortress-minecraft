package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.beast.Ailment;
import io.github.gwmandrona.dfworlds.beast.Animal;
import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Cover;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** The bodies of animals that a cloud has turned, or that got up again where the dead do not rest. */
public final class Husks {
	/** What Minecraft's animals are called where bodies are drawn. */
	private static final Map<String, String> LIKE = Map.ofEntries(Map.entry("cow", "ox"), Map.entry("mooshroom", "ox"), Map.entry("sheep", "ram"), Map.entry("pig", "boar"), Map.entry("rabbit", "hare"),
		Map.entry("chicken", "bird"), Map.entry("donkey", "horse"), Map.entry("mule", "horse"), Map.entry("polar_bear", "bear"), Map.entry("panda", "bear"), Map.entry("ocelot", "cat"), Map.entry("trader_llama", "llama"));
	private static final List<String> SMALL = List.of("hare", "bird", "fox", "cat", "parrot", "armadillo", "turtle", "frog", "bee");

	private Husks() {}

	/** @param species a Minecraft animal, such as "polar_bear" */
	public static Form of(String species, RandomGenerator dice) {
		Animal animal = Animal.of(LIKE.getOrDefault(species, species));
		boolean small = SMALL.contains(animal.name());
		return new Form(animal.shape(), animal.name(), Stuff.FLESH, "flesh", Cover.SKIN, List.of("ash gray", "taupe gray", "gray", "charcoal").get(dice.nextInt(4)), "wrinkled",
			small ? Form.Size.SMALL : Form.Size.MIDDLING, 2, Form.Wings.NONE, animal.extra().equals("horn") ? 2 : 0, Form.HornStyle.CURVED, Form.Mouth.PLAIN, 1, Form.Back.BARE, Form.Build.GAUNT,
			Form.Habit.FIDGETS, Attack.NONE, Ailment.FEVER, dice.nextInt(1 << 30));
	}
}
