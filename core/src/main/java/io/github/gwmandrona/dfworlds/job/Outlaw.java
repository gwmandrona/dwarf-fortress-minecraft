package io.github.gwmandrona.dfworlds.job;

import java.util.List;
import java.util.Random;

/** Somebody who did wrong and ran. History does not know them, but the person they wronged is real. @param crime with %s for that person */
public record Outlaw(String name, String crime) {
	private static final List<String> FIRST = List.of("Rosk", "Tegan", "Mab", "Orrin", "Sella", "Dunstan", "Wick", "Hesper", "Jory", "Brannoc", "Ketil", "Ysolt", "Corbin", "Nessa", "Aldo", "Petra", "Grim", "Lorn", "Vesna", "Odo");
	private static final List<String> LAST = List.of("Crowfoot", "One-Ear", "the Fox", "Blackthumb", "Halfpenny", "the Quiet", "Nine-Fingers", "Gallowglass", "the Red", "Lightfoot", "Ropeburn", "the Smiler", "Coldwater", "Marsh-Eye", "the Tall", "Ragcloak");
	private static final List<String> CRIMES = List.of("robbed %s on the road", "set fire to the barn of %s", "poisoned the well of %s", "sold %s a map to a mine that is not there",
		"stole the wedding ring of %s", "beat %s half to death over a debt", "broke into the house of %s at night", "drove off every animal %s had", "swore an oath to %s and broke it for money", "stole the grave goods of the parents of %s");

	public static Outlaw of(Random random) {
		return new Outlaw(FIRST.get(random.nextInt(FIRST.size())) + " " + LAST.get(random.nextInt(LAST.size())), CRIMES.get(random.nextInt(CRIMES.size())));
	}
}
