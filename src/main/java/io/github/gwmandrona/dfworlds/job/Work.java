package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;

/** How one {@link Kind} of work is done. Every method but {@link #progress} may be left as it is. */
interface Work {
	/** By kind. Whoever adds a kind puts it here. */
	Map<Kind, Work> ALL = Map.of(
		Kind.BRING, new Orders(),
		Kind.PROSPECT, new Prospecting(),
		Kind.HERD, new Droving(),
		Kind.HUNT, new Culling(),
		Kind.TRACK, new Tracking(),
		Kind.CRAFT, new Commissions(),
		Kind.PATROL, new Rounds(),
		Kind.WANTED, new Manhunt(),
		Kind.DELIVER, new Errands(),
		Kind.SERVE, new Evenings());

	static Work of(Assignment task) {
		return ALL.get(task.kind());
	}

	/** Gives an offer its people and places, always the same with the same numbers. Null if it cannot be done in this town now. */
	default Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		return task;
	}

	/** The player said yes. */
	default Assignment begin(ServerPlayer player, Town town, Assignment task) {
		return task;
	}

	/** Called every second. */
	default void tick(Shift shift) {
	}

	/** Something died near the player. @param byPlayer true if they killed it */
	default void died(Shift shift, LivingEntity victim, boolean byPlayer) {
	}

	/** The player broke a block. */
	default void broke(Shift shift, BlockPos pos, BlockState state) {
	}

	/** True once only the employer is left to see. */
	default boolean isReady(Assignment task) {
		return task.done() >= task.count();
	}

	/** True if saying "here it is" makes sense before that. */
	default boolean canHandIn(Shift shift) {
		return isReady(shift.task());
	}

	/** Takes what the player brings to their employer. What is given back says whether that was all. */
	default Shift handIn(Shift shift) {
		return shift;
	}

	/** Copper on top of the pay, for work that was better than asked. Called once it is done. */
	default int extra(Shift shift) {
		return 0;
	}

	/** What the employer says when it is done. */
	default String thanks(Shift shift) {
		return "Good work.";
	}

	/** Such as "3 of 8", for the journal. */
	String progress(Shift shift);

	/** Where to go now, for the compass. */
	default List<BlockPos> goals(Shift shift) {
		return List.of();
	}

	/** What someone has to say at once because of this work, or null. */
	default Answer greet(Shift shift, HistoricalFigure speaker) {
		return null;
	}

	/** What they say to one of the replies that {@link #greet} gave. Null if this is about something else. */
	default Answer answer(Shift shift, HistoricalFigure speaker, String id) {
		return null;
	}

	/** The player gave up, or it is over. Nothing may be left in the world. */
	default void end(Shift shift) {
	}
}
