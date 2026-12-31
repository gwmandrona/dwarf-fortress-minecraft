package io.github.gwmandrona.dfworlds.guild;

import java.util.List;

/**
 * A guild as it was at the export. What became of it since is a {@link Chapter}.
 *
 * @param id       the entity in the export, or below -1 for one that the export does not name
 * @param race     of its founders, in upper case
 * @param seat     the town where it began
 * @param founder  the historical figure who began it, or -1
 * @param secrets  what it teaches, in this order
 * @param rival    the guild that it cannot stand, or -1
 * @param quarrel  what stands between them
 * @param mark     picks what is the guild's own: the trait of its smiths, the kind of beast on its door
 * @param houses   the towns where it has one, the seat first
 * @param members  historical figures in it, those in office first
 */
public record Guild(int id, Craft craft, String name, String race, Temper temper, int seat, int founder, int founded, List<Secret> secrets, int rival, String quarrel, int mark,
		List<Integer> houses, List<Integer> members) {
	Guild against(int other, String reason) { return new Guild(id, craft, name, race, temper, seat, founder, founded, secrets, other, reason, mark, houses, members); }

	/** Its name at the start of a sentence, or as a title. */
	public String title() { return Character.toUpperCase(name.charAt(0)) + name.substring(1); }
}
