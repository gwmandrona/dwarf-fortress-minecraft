package io.github.gwmandrona.dfworlds.blight;

/**
 * What comes down on a cursed land, or creeps over it.
 *
 * @param name  such as "vile slime" or "creeping murk"
 * @param color red, green and blue
 */
public record Fall(String name, int color, Harm harm) {
	/** Such as "Creeping murk". */
	public String title() { return Character.toUpperCase(name.charAt(0)) + name.substring(1); }
}
