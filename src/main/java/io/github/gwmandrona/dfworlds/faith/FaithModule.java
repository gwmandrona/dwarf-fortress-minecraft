package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

/** The gods of the world: their altars, blessings and curses. Called once when the mod starts. */
public final class FaithModule {
	private static final int DESECRATION = 30;
	private static final int BLOODSHED = 20;
	private static final double REACH = 8;

	private FaithModule() {
	}

	public static void init() {
		Faith.init();
		ShrinePayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(ShrinePayloads.Act.TYPE, (act, context) -> {
			ServerPlayer player = context.player();
			if (player.isAlive() && player.blockPosition().closerThan(act.altar(), REACH) && Temples.hasAltar(player.level(), act.altar())) {
				at(player, act.altar(), shrine -> shrine.act(act.id()));
			}
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			// Sneaking still places a block against the altar.
			if (!(player instanceof ServerPlayer visitor) || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator()
				|| !Temples.hasAltar(visitor.level(), hit.getBlockPos())) {
				return InteractionResult.PASS;
			}
			return at(visitor, hit.getBlockPos(), Shrine::approach) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer vandal && !vandal.isCreative() && state.is(Blocks.CHISELED_QUARTZ_BLOCK)) {
				desecrate(vandal, pos);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (source.getEntity() instanceof ServerPlayer killer && MobRoles.of(victim) == Role.CITIZEN) {
				shedBlood(killer, victim);
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % Faith.CURSE_INTERVAL != 0) {
				return;
			}
			StoryModule.storyOf(level).ifPresent(story -> level.players().forEach(player -> Faith.suffer(player, story)));
		});
	}

	/** False if this is not the altar of a temple. */
	private static boolean at(ServerPlayer player, BlockPos altar, Consumer<Shrine> action) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		StoryLevel.PlacedPlot temple = story == null ? null : Temples.withAltarAt(story, altar).orElse(null);
		if (temple == null) {
			return false;
		}
		Temples.godOf(story, temple).ifPresentOrElse(god -> action.accept(new Shrine(player, altar, god)),
			() -> player.sendOverlayMessage(Component.literal("Nobody remembers who was worshipped here.")));
		return true;
	}

	private static void desecrate(ServerPlayer player, BlockPos altar) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		StoryLevel.PlacedPlot temple = story == null ? null : Temples.withAltarAt(story, altar).orElse(null);
		if (temple == null) {
			return;
		}
		Temples.godOf(story, temple).ifPresent(god -> Faith.offend(player, god, DESECRATION, "You have broken an altar."));
		Crime.desecrated(player, Goods.civilizationOf(story.history(), temple.place().site()));
	}

	/** Killing one of the townspeople in a temple. Raiders are fair game. */
	private static void shedBlood(ServerPlayer player, LivingEntity victim) {
		if (player.isCreative()) {
			return;
		}
		StoryModule.storyOf(player.level()).ifPresent(story -> Temples.around(story, victim.blockPosition())
			.flatMap(temple -> Temples.godOf(story, temple))
			.ifPresent(god -> Faith.offend(player, god, BLOODSHED, "You have shed blood in a holy place.")));
	}
}
