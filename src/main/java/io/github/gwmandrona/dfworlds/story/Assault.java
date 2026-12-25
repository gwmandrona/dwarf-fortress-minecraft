package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.living.Raid;
import java.util.List;
import java.util.stream.Stream;

/**
 * How far a raid has come. It is saved, so a raid goes on after the world is loaded again.
 *
 * @param delay   ticks until the raiders arrive, or 0 once they have
 * @param fought  ticks since they arrived
 * @param fallen  raiders killed so far
 * @param helpers names of the players who killed one
 */
record Assault(Raid raid, int delay, int fought, int fallen, List<String> helpers) {
	private static final Codec<Raid> RAID = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("site").forGetter(Raid::siteId),
		Codec.INT.fieldOf("attacker").forGetter(Raid::attackerId),
		Codec.INT.fieldOf("defender").forGetter(Raid::defenderId),
		Codec.INT.fieldOf("leader").forGetter(Raid::leaderId),
		Codec.INT.fieldOf("size").forGetter(Raid::size),
		Codec.INT.optionalFieldOf("campaign", -1).forGetter(Raid::campaign)
	).apply(i, Raid::new));
	static final Codec<Assault> CODEC = RecordCodecBuilder.create(i -> i.group(
		RAID.fieldOf("raid").forGetter(Assault::raid),
		Codec.INT.fieldOf("delay").forGetter(Assault::delay),
		Codec.INT.fieldOf("fought").forGetter(Assault::fought),
		Codec.INT.fieldOf("fallen").forGetter(Assault::fallen),
		Codec.STRING.listOf().fieldOf("helpers").forGetter(Assault::helpers)
	).apply(i, Assault::new));

	Assault(Raid raid, int delay) {
		this(raid, delay, 0, 0, List.of());
	}

	boolean hasArrived() { return delay == 0; }

	Assault waiting(int ticks) { return new Assault(raid, ticks, fought, fallen, helpers); }

	/** The raiders are here. Some may have found no room. */
	Assault arrived(Raid raiders) { return new Assault(raiders, 0, 0, 0, List.of()); }

	Assault fighting(int ticks) { return new Assault(raid, delay, fought + ticks, fallen, helpers); }

	Assault losing(int raiders) { return new Assault(raid, delay, fought, fallen + raiders, helpers); }

	Assault helpedBy(String player) {
		return helpers.contains(player) ? this : new Assault(raid, delay, fought, fallen, Stream.concat(helpers.stream(), Stream.of(player)).toList());
	}
}
