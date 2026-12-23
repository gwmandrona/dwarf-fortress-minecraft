package io.github.gwmandrona.dfworlds.ui;

/**
 * A place the player marked on the world map.
 *
 * @param id       tells the markers of one player apart, or {@link #NEW} until it is saved
 * @param followed true if it shows above the hotbar
 */
public record MapMarker(int id, String name, int x, int y, int z, Color color, boolean followed) {
	public static final int NEW = -1;
	public static final int LONGEST_NAME = 32;

	/** Gold is missing because it stands for promises. */
	public enum Color {
		RED(0xe0452c), ORANGE(0xf07613), LIME(0x80c71f), LIGHT_BLUE(0x3ab3da), PURPLE(0xa050d0), WHITE(0xf0f0f0);

		private final int rgb;

		Color(int rgb) {
			this.rgb = rgb;
		}

		public int rgb() {
			return rgb;
		}
	}

	public MapMarker named(String newName) {
		return new MapMarker(id, newName, x, y, z, color, followed);
	}

	public MapMarker colored(Color newColor) {
		return new MapMarker(id, name, x, y, z, newColor, followed);
	}

	public MapMarker following(boolean follow) {
		return new MapMarker(id, name, x, y, z, color, follow);
	}

	public MapMarker at(int newX, int newY, int newZ) {
		return new MapMarker(id, name, newX, newY, newZ, color, followed);
	}

	public MapMarker withId(int newId) {
		return new MapMarker(newId, name, x, y, z, color, followed);
	}

	/** What a typed name is saved as. */
	public static String clean(String typed) {
		StringBuilder name = new StringBuilder();
		typed.codePoints().filter(c -> !Character.isISOControl(c) && c != '\u00a7').forEach(name::appendCodePoint);
		String clean = name.toString().strip();
		if (clean.codePointCount(0, clean.length()) > LONGEST_NAME) {
			clean = clean.substring(0, clean.offsetByCodePoints(0, LONGEST_NAME)).strip();
		}
		return clean.isEmpty() ? "Marker" : clean;
	}
}
