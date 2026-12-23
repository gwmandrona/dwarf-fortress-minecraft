package io.github.gwmandrona.dfworlds.embark;

/**
 * What a newcomer is told about the world before they choose anything.
 *
 * @param world its name, or an empty string if the export has none
 * @param towns places that a new character could come from
 * @param ruins settlements that were destroyed or left
 * @param beasts monsters of legend that are still alive
 */
public record Setting(String world, int year, int towns, int ruins, int beasts) {
}
