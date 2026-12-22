package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

/** Towns, history and quests. Called once when the mod starts. */
public final class StoryModule {
	private static final Map<ServerLevel, Optional<StoryLevel>> LEVELS = new WeakHashMap<>();
	// Terrain knows which levels came from an export. Until it says so, there are none.
	private static Function<ServerLevel, Optional<StoryLevel>> source = level -> Optional.empty();

	private StoryModule() {
	}

	public static void init() {
		StoryCommands.init();
		Discovery discovery = new Discovery();
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % 20 != 0) return;
			storyOf(level).ifPresent(story -> level.players().forEach(player -> {
				Inhabitants.wakeNearbySites(level, story, player);
				discovery.checkArrival(level, story, player);
				Reclaiming.grow(level, story, player);
			}));
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> discovery.forget(handler.player.getUUID()));
		ServerLivingEntityEvents.AFTER_DEATH.register(StoryModule::remember);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			// Sneaking still opens a villager's trades.
			if (!(player instanceof ServerPlayer reader) || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) return InteractionResult.PASS;
			StoryLevel story = storyOf(reader.level()).orElse(null);
			HistoricalFigure figure = story == null ? null : story.world().figure(Inhabitants.figureId(entity));
			if (figure == null || Beasts.isBeast(figure)) return InteractionResult.PASS;
			new Conversation(reader.level(), story, reader).talk(figure);
			return InteractionResult.SUCCESS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer reader) || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) return InteractionResult.PASS;
			boolean read = storyOf(reader.level()).map(s -> discovery.read(reader.level(), s, reader, hit.getBlockPos())).orElse(false);
			if (!read && level.getBlockState(hit.getBlockPos()).is(Blocks.BELL)) {
				// The bell still rings as usual.
				storyOf(reader.level()).ifPresent(s -> Reclaiming.ring(reader.level(), s, reader, hit.getBlockPos()));
			}
			return read ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
	}

	/** Says which levels were made from an export. The answer is asked for once per level. */
	public static synchronized void setSource(Function<ServerLevel, Optional<StoryLevel>> newSource) {
		source = newSource;
		LEVELS.clear();
	}

	public static synchronized Optional<StoryLevel> storyOf(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, source);
	}

	private static void remember(LivingEntity entity, DamageSource cause) {
		int figure = Inhabitants.figureId(entity);
		if (figure < 0 || !(entity.level() instanceof ServerLevel level)) return;
		storyOf(level).ifPresent(story -> {
			int site = story.placeAt(entity.getBlockX(), entity.getBlockZ()).map(p -> p.site().id()).orElse(-1);
			int year = story.year(level.getGameTime());
			boolean byPlayer = cause.getEntity() instanceof ServerPlayer;
			String player = cause.getEntity() instanceof ServerPlayer p ? p.getGameProfile().name() : "";
			StoryData.of(level).add(new Deed(byPlayer ? Deed.Kind.SLEW : Deed.Kind.DIED, figure, site, year, player));
			for (Artifact artifact : story.world().artifacts()) {
				if (artifact.holderId() == figure) entity.spawnAtLocation(level, Relics.create(artifact, story.history()));
			}
		});
	}
}
