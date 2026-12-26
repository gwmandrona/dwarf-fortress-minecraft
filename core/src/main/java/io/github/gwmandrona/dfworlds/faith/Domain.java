package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What a god can do for people, or to them. Dwarf Fortress gives gods about 130 spheres, such as mountains or lies, and
 * each belongs to one of these. Effects and items are Minecraft ids without their namespace.
 */
public enum Domain {
	WAR("strength", "weakness", "iron_sword", 1, "Your arm feels stronger.", "Your arms grow heavy.",
		Set.of("iron_sword", "iron_axe", "shield", "bow", "crossbow", "gunpowder"),
		"courage", "discipline", "fortresses", "hunting", "rulership", "strength", "valor", "victory", "war", "revenge", "torture"),
	EARTH("haste", "mining_fatigue", "iron_ingot", 6, "Stone will give way to you.", "Your hands forget their work.",
		Set.of("iron_ingot", "copper_ingot", "coal", "redstone", "lapis_lazuli", "amethyst_shard"),
		"boundaries", "caverns", "crafts", "creation", "earth", "jewels", "labor", "metals", "minerals", "mountains", "salt"),
	NATURE("health_boost", "hunger", "golden_carrot", 6, "Life runs strong in you.", "Food turns to ash in your mouth.",
		Set.of("wheat", "bread", "apple", "carrot", "potato", "beetroot", "melon_slice", "pumpkin", "honey_bottle", "sweet_berries"),
		"agriculture", "animals", "birth", "fertility", "food", "muck", "nature", "plants", "pregnancy", "rebirth", "seasons", "trees", "youth"),
	SEA("water_breathing", "slowness", "nautilus_shell", 1, "Water will not take you.", "You walk as if through deep water.",
		Set.of("cod", "salmon", "tropical_fish", "kelp", "nautilus_shell", "prismarine_shard", "ink_sac"),
		"coasts", "fish", "fishing", "lakes", "mist", "oceans", "rain", "rivers", "water"),
	FIRE("fire_resistance", "weakness", "blaze_powder", 2, "Fire will not burn you.", "The warmth goes out of you.",
		Set.of("torch", "candle", "coal", "charcoal", "blaze_powder", "glowstone_dust", "sunflower"),
		"dawn", "day", "fire", "light", "sun", "volcanos"),
	DARKNESS("night_vision", "slowness", "ender_pearl", 2, "The dark hides nothing from you.", "Shadows cling to your feet.",
		Set.of("bone", "rotten_flesh", "spider_eye", "ender_pearl", "wither_rose", "glow_ink_sac"),
		"blight", "darkness", "death", "deformity", "depravity", "disease", "dreams", "dusk", "misery", "moon", "murder", "night",
		"nightmares", "silence", "stars", "suicide", "thralldom", "twilight"),
	SKY("speed", "slowness", "feather", 8, "The wind is at your back.", "The wind is always against you.",
		Set.of("feather", "saddle", "leather_boots", "lightning_rod", "wind_charge", "compass"),
		"freedom", "lightning", "rainbows", "sky", "storms", "thunder", "travelers", "weather", "wind"),
	MERCY("resistance", "weakness", "golden_apple", 1, "A hand is held over you.", "You feel alone and unguarded.",
		Set.of("bread", "honey_bottle", "white_wool", "poppy", "milk_bucket", "cake"),
		"balance", "charity", "children", "consolation", "duty", "family", "forgiveness", "generosity", "healing", "hospitality", "justice",
		"laws", "longevity", "love", "loyalty", "marriage", "mercy", "oaths", "order", "peace", "sacrifice", "truth"),
	FORTUNE("hero_of_the_village", "unluck", "emerald", 4, "People will be glad to see you.", "Your luck runs out.",
		Set.of("book", "paper", "painting", "note_block", "cookie", "cake", "gold_nugget"),
		"art", "beauty", "chaos", "dance", "fame", "fate", "festivals", "gambling", "games", "happiness", "inspiration", "jealousy", "lies",
		"luck", "lust", "music", "painting", "persuasion", "poetry", "revelry", "rumors", "scholarship", "song", "speech", "theft", "trade",
		"treachery", "trickery", "wealth", "wisdom", "writing");

	private final String blessing;
	private final String curse;
	private final String gift;
	private final int giftCount;
	private final String blessingWords;
	private final String curseWords;
	private final Set<String> liked;
	private final Set<String> spheres;

	Domain(String blessing, String curse, String gift, int giftCount, String blessingWords, String curseWords, Set<String> liked,
			String... spheres) {
		this.blessing = blessing;
		this.curse = curse;
		this.gift = gift;
		this.giftCount = giftCount;
		this.blessingWords = blessingWords;
		this.curseWords = curseWords;
		this.liked = liked;
		this.spheres = Set.of(spheres);
	}

	/** What the one worshipped stands for. A beast or a demon who is prayed to has nothing to give but fear. */
	public static Domain of(HistoricalFigure god) { return god.deity() || god.force() || !god.spheres().isEmpty() ? of(god.spheres()) : DARKNESS; }

	/** The domain of most of a god's spheres, or of the earlier ones if there are as many. Gods without any known sphere are merciful. */
	public static Domain of(List<String> spheres) {
		Domain best = MERCY;
		int most = 0;
		for (String sphere : spheres) {
			for (Domain domain : values()) {
				if (!domain.covers(sphere)) {
					continue;
				}
				int count = (int) spheres.stream().filter(domain::covers).count();
				if (count > most) {
					most = count;
					best = domain;
				}
			}
		}
		return best;
	}

	/**
	 * Ordinary things that a god with these spheres is glad of, the most typical ones first. A goddess of sun and
	 * agriculture blesses like the sun, but takes grain as well.
	 */
	public static List<String> likedBy(List<String> spheres) {
		Domain main = of(spheres);
		List<List<String>> piles = new ArrayList<>();
		piles.add(main.liked.stream().sorted().toList());
		for (Domain domain : values()) {
			if (domain != main && spheres.stream().anyMatch(domain::covers)) {
				piles.add(domain.liked.stream().sorted().toList());
			}
		}
		Set<String> all = new LinkedHashSet<>();
		int longest = piles.stream().mapToInt(List::size).max().orElse(0);
		for (int i = 0; i < longest; i++) {
			for (List<String> pile : piles) {
				if (i < pile.size()) {
					all.add(pile.get(i));
				}
			}
		}
		return List.copyOf(all);
	}

	boolean covers(String sphere) {
		return spheres.contains(sphere.toLowerCase(Locale.ROOT));
	}

	/** The status effect of a blessing. */
	public String blessing() {
		return blessing;
	}

	public String curse() {
		return curse;
	}

	/** An item such a god may give. */
	public String gift() {
		return gift;
	}

	public int giftCount() {
		return giftCount;
	}

	public String blessingWords() {
		return blessingWords;
	}

	public String curseWords() {
		return curseWords;
	}
}
