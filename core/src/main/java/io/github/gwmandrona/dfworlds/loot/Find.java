package io.github.gwmandrona.dfworlds.loot;

import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.Map;

/**
 * Something worth finding.
 *
 * @param item         item id, without a namespace for Minecraft's own
 * @param kind         what it is in words, such as "steel sword" or "3 diamonds"
 * @param name         a name of its own, or an empty string
 * @param enchantments levels by id, without a namespace
 */
public record Find(Tier tier, String item, int count, String kind, Quality quality, String name, Map<String, Integer> enchantments) {
	/** Such as "Duskfang the Oath, a masterwork steel sword". */
	public String describe() {
		String made = quality == Quality.ORDINARY ? kind : adjective(quality) + " " + kind;
		String thing = Character.isDigit(kind.charAt(0)) || made.startsWith("a ") ? made : Names.withArticle(made);
		return name.isEmpty() ? thing : name + ", " + thing;
	}

	private static String adjective(Quality quality) {
		return quality == Quality.SUPERIOR ? "superior" : quality.title().toLowerCase(java.util.Locale.ROOT);
	}
}
