package io.github.gwmandrona.dfworlds.sound;

import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** Songs, horns, and what a place sounds like. Players without the mod hear Minecraft's own sounds instead. */
public final class SoundModule {
	private static final int CHECK_TICKS = 20;
	private static final int DAY = 24_000;
	private static final int TAVERNS_OPEN = 11_000, TAVERNS_CLOSE = 16_000;
	private static final int WORK_BEGINS = 2_000, WORK_ENDS = 9_000;
	private static final int DUSK = 12_000;
	private static final int BELL_RINGS = 300;
	/** This far below the ground, the wind and the birds are gone. */
	private static final int DEEP = 12;
	private static final double EARSHOT = 48;
	private static final double SONG_REACH = 32;
	/** So many songs does each people know, so you can learn to know them too. */
	private static final long REPERTOIRE = 16;
	/** Horns carry far, and are meant to. */
	public static final int HORN_REACH = 160;
	private static final Set<ResourceKey<VillagerProfession>> SMITHS = Set.of(VillagerProfession.ARMORER, VillagerProfession.TOOLSMITH, VillagerProfession.WEAPONSMITH);

	/** A player who respawns is a new object, and is told again. */
	private static final Map<ServerPlayer, Surroundings> SENT = new WeakHashMap<>();

	private SoundModule() {
	}

	public static void init() {
		SoundPayloads.register();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % CHECK_TICKS != 0 || !hears(player)) {
					continue;
				}
				Surroundings now = around(player);
				if (!now.equals(SENT.put(player, now))) {
					ServerPlayNetworking.send(player, new SoundPayloads.Around(now));
				}
			}
		});
	}

	private static boolean hears(ServerPlayer player) {
		return ServerPlayNetworking.canSend(player, SoundPayloads.Around.TYPE);
	}

	/** Those whose songs these are. */
	public static Surroundings.Band band(ServerLevel level, StoryLevel story, int group) {
		int civ = group < 0 ? group : Standing.peopleOf(level, group);
		return new Surroundings.Band(story.history().entity(civ).map(Entity::race).filter(race -> race != null && !race.isBlank()).orElse("HUMAN"), civ);
	}

	/** The people of a town, also if they belong to no civilization. */
	public static Surroundings.Band bandOf(ServerLevel level, StoryLevel story, Site site) {
		int group = site.ownerId() >= 0 ? site.ownerId() : site.civId();
		return group >= 0 ? band(level, story, group) : new Surroundings.Band(Goods.peopleOf(story.history(), site), -1 - site.id());
	}

	// --- Songs -------------------------------------------------------------------------------------------------------

	/**
	 * Lets someone sing.
	 *
	 * @param number the same one gives the same song, for the same people. After all of their songs they begin again.
	 * @return how many ticks the song takes
	 */
	public static int sing(LivingEntity singer, Surroundings.Band band, long number) {
		long song = Math.floorMod(number, REPERTOIRE);
		tell(singer, new SoundPayloads.Sing(singer.getId(), band, song));
		return (int) (Song.of(band.tradition(), song).seconds() * 20);
	}

	public static void hush(LivingEntity singer) {
		tell(singer, new SoundPayloads.Hush(singer.getId()));
	}

	private static void tell(LivingEntity singer, CustomPacketPayload what) {
		// Whoever comes a little closer during the song should hear it too.
		((ServerLevel) singer.level()).players().stream().filter(p -> hears(p) && p.distanceTo(singer) <= SONG_REACH * 2).forEach(p -> ServerPlayNetworking.send(p, what));
	}

	/** One note of a harp, for those who cannot hear the song itself. */
	public static void pluck(Villager singer, float pitch) {
		plain((ServerLevel) singer.level(), singer.blockPosition(), SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.RECORDS, 0.7F, pitch, 16);
	}

	// --- Horns -------------------------------------------------------------------------------------------------------

	public static void horn(ServerLevel level, BlockPos pos, Surroundings.Band band, HornCall call) {
		SoundPayloads.Horn horn = new SoundPayloads.Horn(pos, band, call);
		level.players().stream().filter(p -> hears(p) && p.blockPosition().closerThan(pos, HORN_REACH)).forEach(p -> ServerPlayNetworking.send(p, horn));
		if (call == HornCall.ATTACK) {
			plain(level, pos, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 16, 1, 256);
		}
	}

	/** Plays one of Minecraft's sounds to players without the mod. */
	private static void plain(ServerLevel level, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch, double reach) {
		for (ServerPlayer player : level.players()) {
			if (!hears(player) && player.blockPosition().closerThan(pos, reach)) {
				player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), source,
					pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, volume, pitch, level.getRandom().nextLong()));
			}
		}
	}

	// --- Places ------------------------------------------------------------------------------------------------------

	/** What could be heard where this player is. */
	public static Surroundings around(ServerPlayer player) {
		ServerLevel level = player.level();
		if (Underworld.is(level)) {
			return new Surroundings(Surroundings.Kind.UNDERWORLD, List.of(), Optional.empty());
		}
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null) {
			return Surroundings.NOTHING;
		}
		Optional<Surroundings.Band> foes = StoryModule.attackersNear(player).map(civ -> band(level, story, civ));
		boolean deep = player.getBlockY() < story.ground().at(player.getBlockX(), player.getBlockZ()) - DEEP;
		StoryLevel.PlacedSite place = story.placeAt(player.getBlockX(), player.getBlockZ()).filter(p -> isLivedIn(level, p)).orElse(null);
		if (place == null || deep && !place.plan().underground()) {
			return new Surroundings(deep ? Surroundings.Kind.CAVERNS : Surroundings.Kind.WILDS, List.of(), foes);
		}
		// While enemies are in the streets, nobody works, sells or drinks.
		List<Surroundings.Spot> spots = foes.isPresent() || StoryModule.isAttacked(level, place.site().id()) ? List.of() : spots(player, story, place);
		return new Surroundings(deep ? Surroundings.Kind.HALLS : Surroundings.Kind.TOWN, spots, foes);
	}

	private static boolean isLivedIn(ServerLevel level, StoryLevel.PlacedSite place) {
		return place.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(place.site()) || StoryData.of(level).founding(place.site().id()).isPresent();
	}

	private static List<Surroundings.Spot> spots(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite place) {
		ServerLevel level = player.level();
		int hour = (int) Math.floorMod(level.getDefaultClockTime(), (long) DAY);
		boolean evening = hour >= TAVERNS_OPEN && hour < TAVERNS_CLOSE, working = hour >= WORK_BEGINS && hour < WORK_ENDS;
		Tradition.People people = Tradition.People.of(bandOf(level, story, place.site()).race());
		boolean goblins = people == Tradition.People.GOBLIN;
		List<Surroundings.Spot> spots = new ArrayList<>();
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
		if (evening && !goblins) {
			nearest(plots, TownPlan.Use.TAVERN, player).ifPresent(at -> spots.add(spot(Ambience.TAVERN, at)));
		}
		if (working) {
			nearest(plots, TownPlan.Use.MARKET, player).ifPresent(at -> spots.add(spot(Ambience.MARKET, at)));
			nearest(plots, TownPlan.Use.TRADE, player).ifPresent(at -> spots.add(spot(Ambience.MARKET, at)));
		}
		if (!goblins && (hour < BELL_RINGS || hour >= DUSK && hour < DUSK + BELL_RINGS)) {
			nearest(plots, TownPlan.Use.TEMPLE, player).ifPresent(at -> spots.add(spot(Ambience.BELL, at.above(6))));
		}
		if (people == Tradition.People.ELF) {
			nearest(plots, TownPlan.Use.HOME, player).ifPresent(at -> spots.add(spot(Ambience.CHIMES, at.above(5))));
		}
		if (goblins && hour >= DUSK) {
			spots.add(spot(Ambience.PIT_DRUM, new BlockPos(place.centerX(), player.getBlockY(), place.centerZ())));
		}
		List<Villager> folk = hour >= DUSK + 1000 ? List.of() : level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(EARSHOT, 12, EARSHOT),
			v -> v.isAlive() && !v.isBaby() && !v.isSleeping() && !CivicModule.isPerformer(v));
		if (working) {
			folk.stream().filter(v -> SMITHS.stream().anyMatch(smith -> v.getVillagerData().profession().is(smith))).min(Comparator.comparingDouble(player::distanceToSqr))
				.ifPresent(smith -> spots.add(spot(Ambience.SMITH, still(smith))));
		}
		// Two people who stand together have something to say to each other.
		folk.stream().filter(v -> v.distanceTo(player) > 6 && v.distanceTo(player) < 24 && folk.stream().anyMatch(o -> o != v && o.distanceTo(v) < 5))
			.min(Comparator.comparingInt(Villager::getId)).ifPresent(talker -> spots.add(spot(Ambience.TALK, still(talker))));
		return spots;
	}

	/** People move all the time, but not far. Rounding saves telling the client about each step. */
	private static BlockPos still(Villager villager) {
		return new BlockPos(Math.floorDiv(villager.getBlockX(), 8) * 8 + 4, Math.floorDiv(villager.getBlockY(), 4) * 4 + 2, Math.floorDiv(villager.getBlockZ(), 8) * 8 + 4);
	}

	private static Surroundings.Spot spot(Ambience what, BlockPos at) {
		return new Surroundings.Spot(what, at.getX(), at.getY(), at.getZ());
	}

	private static Optional<BlockPos> nearest(List<StoryLevel.PlacedPlot> plots, TownPlan.Use use, ServerPlayer player) {
		return plots.stream().filter(p -> p.plot().use() == use).map(p -> p.at(0, 2, 0)).filter(at -> at.closerThan(player.blockPosition(), EARSHOT * 2))
			.min(Comparator.comparingDouble(at -> at.distSqr(player.blockPosition())));
	}
}
