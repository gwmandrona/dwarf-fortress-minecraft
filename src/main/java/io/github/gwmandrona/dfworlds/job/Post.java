package io.github.gwmandrona.dfworlds.job;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/** A job that a player has in a town. @param task what they are at right now, if anything */
record Post(Job job, int site, Optional<Assignment> task) {
	static final Codec<Post> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Job::valueOf, Job::name).fieldOf("job").forGetter(Post::job),
		Codec.INT.fieldOf("site").forGetter(Post::site),
		Assignment.CODEC.optionalFieldOf("task").forGetter(Post::task)
	).apply(i, Post::new));

	Post with(Assignment task) {
		return new Post(job, site, Optional.ofNullable(task));
	}
}
