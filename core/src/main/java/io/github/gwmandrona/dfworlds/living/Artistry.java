package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Thinks up strange moods and describes what comes out of them. */
final class Artistry {
	private Artistry() {
	}

	/** @param grieving true for someone who lost family to violence */
	static StrangeMood inspire(HistoricalFigure maker, int site, boolean grieving, NameMaker names, Random random) {
		StrangeMood.Kind kind = grieving && random.nextInt(2) == 0 ? StrangeMood.Kind.MACABRE
			: List.of(StrangeMood.Kind.FEY, StrangeMood.Kind.SECRETIVE, StrangeMood.Kind.POSSESSED).get(random.nextInt(3));
		boolean macabre = kind == StrangeMood.Kind.MACABRE;
		Craft craft = macabre ? Craft.BONE : Craft.of(maker);
		List<StrangeMood.Want> wants = new ArrayList<>(List.of(new StrangeMood.Want(craft.base(), between(craft.base().fewest(), craft.base().most(), random))));
		List<Ingredient> others = new ArrayList<>(List.of(Ingredient.values()));
		others.remove(craft.base());
		others.remove(Ingredient.REMAINS);
		Collections.shuffle(others, random);
		if (macabre) others.addFirst(Ingredient.REMAINS);
		for (Ingredient extra : others.subList(0, 1 + random.nextInt(2))) {
			wants.add(new StrangeMood.Want(extra, between(1, Math.max(1, extra.fewest() / 2), random)));
		}
		String name = names.thing(random).map(Names::title).orElseGet(() -> Names.title(maker.name()).split(" ")[0] + "'s Wonder");
		return new StrangeMood(maker.id(), site, kind, name, craft.forms().get(random.nextInt(craft.forms().size())), List.copyOf(wants));
	}

	/** One item for each want, for when nobody saw what was used. */
	static List<String> anything(StrangeMood mood, Random random) {
		return mood.wants().stream().map(w -> w.what().items().get(random.nextInt(w.what().items().size()))).toList();
	}

	static String materialOf(StrangeMood mood, List<String> items) {
		return material(mood.wants().getFirst(), items.getFirst());
	}

	private static String material(StrangeMood.Want want, String item) {
		return want.what().materialOf(item).orElse(want.what().words());
	}

	/**
	 * In the style of Dwarf Fortress.
	 *
	 * @param items what was used for each want, in the same order
	 */
	static String describe(StrangeMood mood, List<String> items, History history, Site site, Random random) {
		HistoricalFigure maker = history.world().figure(mood.figureId());
		boolean dwarf = maker != null && maker.race().equalsIgnoreCase("DWARF");
		StringBuilder text = new StringBuilder("This is ").append(Names.withArticle(materialOf(mood, items) + " " + mood.form().title())).append(". All ")
			.append(dwarf ? "craftsdwarfship" : "craftsmanship").append(" is of the highest quality.");
		for (int i = 1; i < mood.wants().size(); i++) {
			String adorns = mood.wants().get(i).what().adorns();
			text.append(adorns.startsWith("menaces") ? " It " : " It is ").append(adorns).append(' ').append(material(mood.wants().get(i), items.get(i))).append('.');
		}
		List<HistoricalEvent> memories = new Teller(history).memories(site, 12);
		if (!memories.isEmpty()) {
			text.append(" On it is an image of times past. ").append(new Teller(history).tell(memories.get(random.nextInt(memories.size()))).orElseThrow());
		}
		return text.toString();
	}

	/** For something that nobody saw being made. */
	static String anyMaterial(Form form, Random random) {
		List<String> all = switch (form) {
			case SWORD, AXE, PICK -> List.of("steel", "adamantine", "bronze");
			case HAMMER, HELM, BREASTPLATE -> List.of("steel", "adamantine");
			case BOW, CROSSBOW, SHIELD -> List.of("oak", "ebony", "ash wood");
			case HOOD, JERKIN, ROBE, BOOTS -> List.of("dragon leather", "troll leather", "spider silk");
			case CROWN -> List.of("gold");
			default -> List.of("gold", "silver", "ivory", "jade", "obsidian");
		};
		return all.get(random.nextInt(all.size()));
	}

	static String describe(Form form, String material, Random random) {
		List<String> adorned = List.of("It is encrusted with rough gems.", "It menaces with spikes of bone.", "It is encircled with bands of silver.",
			"On it is an image of a face that nobody remembers.");
		return "This is " + Names.withArticle(material + " " + form.title()) + ". All craftsmanship is of the highest quality. "
			+ adorned.get(random.nextInt(adorned.size())) + " Nobody knows who made it.";
	}

	private static int between(int least, int most, Random random) { return least + random.nextInt(most - least + 1); }
}
