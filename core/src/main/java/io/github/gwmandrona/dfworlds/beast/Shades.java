package io.github.gwmandrona.dfworlds.beast;

import java.util.*;

/** The colors that beasts come in, by the names Dwarf Fortress has for them. */
public final class Shades {
	private static final Map<String, Integer> ALL = new LinkedHashMap<>();

	static {
		add("chocolate", 0x5A3420, "rose taupe", 0x905D5D, "taupe gray", 0x8B8589, "ochre", 0xB8762A, "sepia", 0x6B4526, "russet", 0x80461B, "ecru", 0xC2B280, "charcoal", 0x33373C,
			"black", 0x1E1C22, "white", 0xE6E3DC, "gray", 0x7D7D80, "ash gray", 0xB2BEB5, "slate gray", 0x66737F, "cream", 0xEDE6C4, "buff", 0xD9B77A, "tan", 0xC09A6B, "brown", 0x6F4A2F,
			"dark brown", 0x46301E, "burnt umber", 0x7F3526, "mahogany", 0x64271C, "chestnut", 0x8A3E32, "rust", 0xA8431B, "red", 0xA82020, "crimson", 0x9C1330, "scarlet", 0xC8301A,
			"maroon", 0x6E1423, "vermilion", 0xD8432C, "orange", 0xD67A1E, "pumpkin", 0xDB6F1A, "amber", 0xE0A020, "gold", 0xCBA135, "yellow", 0xD9C52E, "saffron", 0xE6B730, "lemon", 0xEBE45A,
			"green", 0x3C7A33, "dark green", 0x1F4A28, "moss green", 0x7C8B4F, "olive", 0x6E6E2A, "fern green", 0x4F7942, "emerald", 0x2E9E63, "pale green", 0x9BCB94, "mint green", 0x95D6B0,
			"sea green", 0x2E8B6A, "teal", 0x1F7A7A, "aquamarine", 0x74CDB8, "turquoise", 0x3FB8AF, "sky blue", 0x86BBDC, "azure", 0x3C7FC8, "blue", 0x2F4E9E, "midnight blue", 0x1D2350,
			"cobalt", 0x2A4B9B, "indigo", 0x3D2C6E, "violet", 0x7A4FA0, "purple", 0x6A2C74, "lavender", 0xB3A2D1, "lilac", 0xBE9AC4, "mauve", 0xA87C98, "plum", 0x6E3A5E, "pink", 0xD98CA2,
			"dark pink", 0xC25480, "periwinkle", 0x9A9ED6, "silver", 0xBFC4C9, "copper", 0xB0683A, "flax", 0xE0CF8B, "cinnamon", 0xA85B28, "foxglove", 0xB45FA5);
	}

	/** What the matter of a body looks like. Anything else goes by the color of the beast. */
	private static final Map<String, Integer> MATTERS = new LinkedHashMap<>();

	static {
		put(MATTERS, "granite", 0x8E7F7C, "basalt", 0x45474D, "obsidian", 0x1D1626, "marble", 0xD9D6CF, "slate", 0x4D5862, "gneiss", 0x868078, "chert", 0x9A6A4C, "sandstone", 0xCBB382,
			"limestone", 0xB9B49E, "rhyolite", 0xB48E82, "gabbro", 0x54585A, "stone", 0x7F7F7F, "rock", 0x757370, "copper", 0xC16B47, "iron", 0x9A9C9F, "bronze", 0xA8742F, "silver", 0xCFD5DA,
			"brass", 0xCDA741, "steel", 0x7C8894, "gold", 0xE8C13A, "lead", 0x5A5D69, "tin", 0xB9BDB9, "zinc", 0xA3ABB3, "nickel", 0xA9A593, "metal", 0x8C9299, "ruby", 0xB8163A,
			"emerald", 0x1FA35A, "sapphire", 0x2348B5, "amethyst", 0x8A55C4, "garnet", 0x8B1C2C, "jade", 0x4C9C73, "opal", 0xC9D8DC, "topaz", 0xE0A53A, "diamond", 0x9FE8E4, "quartz", 0xE6DFD8,
			"turquoise", 0x3FB8AF, "gem", 0x8A55C4, "glass", 0xBFDDE0, "green glass", 0x6FAE78, "clear glass", 0xD5E8EC, "crystal glass", 0xE4F1F6, "ice", 0x9CC7F0, "snow", 0xF0F5F8,
			"salt", 0xE5DCD6, "rock salt", 0xE2B9A8, "coal", 0x26262A, "lignite", 0x37302C, "charcoal", 0x2B2B2D, "amber", 0xD98A1C, "coral", 0xE0685F, "mud", 0x5A4433, "clay", 0x9A7B68,
			"grime and filth", 0x565A2E, "grime", 0x4A4A34, "filth", 0x5F5426, "vomit", 0x9BA04A, "muck", 0x4C4A2A, "ash", 0x8E8A86, "water", 0x3A6FD0, "steam", 0xD6DCE0, "smoke", 0x55555C,
			"mist", 0xC4D2DA, "shadow", 0x17121F, "flame", 0xF08A1C, "fire", 0xF08A1C);
	}

	private Shades() {}

	private static void add(Object... pairs) { put(ALL, pairs); }

	private static void put(Map<String, Integer> map, Object... pairs) {
		for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Integer) pairs[i + 1]);
	}

	/** In a fixed order, which decides on every beast: add new ones only at the end. */
	static List<String> names() { return List.copyOf(ALL.keySet()); }

	/** Red, green and blue. A name that is not known has a color too, always the same. */
	public static int of(String name) {
		Integer known = ALL.get(name);
		if (known != null) return known;
		int dice = name.hashCode() * 0x9E3779B1;
		return (0x40 + (dice >>> 25)) << 16 | (0x40 + (dice >>> 17 & 0x7F)) << 8 | 0x40 + (dice >>> 9 & 0x7F);
	}

	/** The main color of the whole body. */
	public static int of(Form form) {
		return form.stuff() == Stuff.FLESH ? of(form.shade()) : MATTERS.getOrDefault(form.matter(), of(form.matter()));
	}
}
