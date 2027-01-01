package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.ship.Harbormaster;
import io.github.gwmandrona.dfworlds.ship.SeaTalk;
import io.github.gwmandrona.dfworlds.job.Jobs;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.core.BlockPos;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.cavern.Tribes;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.guild.Chapter;
import io.github.gwmandrona.dfworlds.guild.GuildOrder;
import io.github.gwmandrona.dfworlds.living.Faiths;
import io.github.gwmandrona.dfworlds.living.Madness;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.season.Festival;
import io.github.gwmandrona.dfworlds.season.Moment;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.terrain.ChunkDecorator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Towns, history and quests. Called once when the mod starts. */
public final class StoryModule {
	static final Function<ServerLevel, Optional<StoryLevel>> EXPORTS = level ->
		ExportTerrain.of(level).map(export -> storyOf(export.world(), export.terrain()));
	/** What it does to someone, and to what they think of a player, to see the dead walk. */
	private static final int HORROR = -25;
	private static final Map<ServerLevel, Optional<LivingWorld>> LEVELS = new WeakHashMap<>();
	/** Shared by the world generation threads and the levels, so both see the same towns. */
	private static final Map<DfWorld, StoryLevel> STORIES = new ConcurrentHashMap<>();
	private static Function<ServerLevel, Optional<StoryLevel>> source = EXPORTS;
	/** Of the save that is open. */
	private static volatile FirstBuildings first;

	private StoryModule() {
	}

	public static void init() {
		// Saves of the same export can differ in which towns were built before.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			STORIES.clear();
			first = FirstBuildings.of(server);
		});
		Smiths.init();
		TownNotices.init();
		Watch.init();
		Legends.init();
		StoryCommands.init();
		HistoryRules.init();
		Books.init();
		Founding.init();
		Marking.init();
		Wilds.init();
		Reigns.init();
		Jobs.init();
		Property.init();
		Creeds.init();
		Shelves.init();
		Delving.init();
		ChunkDecorator.register(new ChunkDecorator() {
			@Override
			public void decorate(ChunkAccess chunk, DfWorld world, SurfaceHeight ground) {
				if (ground instanceof DfTerrain terrain) TownPlacer.decorate(chunk, storyOf(world, terrain));
			}

			@Override
			public boolean reserves(BlockPos pos, BlockState state, DfWorld world, SurfaceHeight ground) {
				// Snow only lies on top.
				if (state.is(Blocks.SNOW) || !(ground instanceof DfTerrain terrain)) return false;
				StoryLevel story = storyOf(world, terrain);
				return story.isBuilt(pos) || (story.isOverStreet(pos) || story.isByScar(pos) && pos.getY() <= story.ground().at(pos.getX(), pos.getZ()) + 3) && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, pos).isEmpty();
			}

			@Override
			public boolean staysClear(BlockPos pos, DfWorld world, SurfaceHeight ground) {
				if (!(ground instanceof DfTerrain terrain)) return false;
				StoryLevel story = storyOf(world, terrain);
				return story.isByStreet(pos) || story.isClearing(pos) && pos.getY() >= ground.at(pos.getX(), pos.getZ());
			}
		});
		Harborside.init();
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (player instanceof ServerPlayer thrower) livingOf(thrower.level()).ifPresent(living -> living.festivities().contests().threw(thrower, player.getItemInHand(hand)));
			return InteractionResult.PASS;
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> livingOf(level).ifPresent(living -> {
			living.festivities().tick();
			living.creeds().rites().tick();
			living.threat().everyTick();
		}));
		Discovery discovery = new Discovery();
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % 20 != 0) return;
			livingOf(level).ifPresent(living -> {
				living.tick(20);
				Marking.show(living, level);
			});
			storyOf(level).ifPresent(story -> level.players().forEach(player -> {
				Inhabitants.wakeNearbySites(level, story, player);
				discovery.checkArrival(level, story, player);
				livingOf(level).ifPresent(living -> living.bygones().check(player));
				Reclaiming.grow(level, story, player);
			}));
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> discovery.forget(handler.player.getUUID()));
		ServerLivingEntityEvents.AFTER_DEATH.register(StoryModule::remember);
		ServerEntityEvents.ENTITY_LOAD.register(Caravans::loaded);
		ServerEntityEvents.ENTITY_LOAD.register(Armies::loaded);
		ServerEntityEvents.ENTITY_LOAD.register(Prowler::loaded);
		ServerEntityEvents.ENTITY_LOAD.register(NightHunts::loaded);
		Necromancers.SEEN.register((player, witnesses) -> witnesses.forEach(witness -> {
			int figure = Inhabitants.figureId(witness);
			if (figure < 0) return;
			Society.befriend(player, figure, HORROR, "You walk with the dead.");
			Society.feel(player.level(), figure, "undead", "I saw the dead walk. I cannot get it out of my head.", HORROR, 5);
		}));
		Vampires.init();
		Werebeasts.init();
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer visitor && !player.isSpectator()) {
				InteractionResult used = livingOf(visitor.level()).map(living -> living.caravans().use(visitor, entity, hand)).orElse(null);
				if (used == null) used = livingOf(visitor.level()).map(living -> living.armies().use(visitor, entity, hand)).orElse(null);
				if (used != null) return used;
			}
			// Sneaking still opens a villager's trades.
			if (!(player instanceof ServerPlayer reader) || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) return InteractionResult.PASS;
			StoryLevel story = storyOf(reader.level()).orElse(null);
			HistoricalFigure figure = story == null ? null : story.world().figure(Inhabitants.figureId(entity));
			// Using someone who has surrendered lets them go, which the creature code handles.
			if (figure == null || Beasts.isBeast(figure) || Outlaws.isBandit(story.history(), figure)
				|| livingOf(reader.level()).flatMap(l -> l.madnessOf(figure.id())).filter(m -> m == Madness.BERSERK).isPresent()
				|| entity instanceof LivingEntity living && Surrender.hasSurrendered(living)) return InteractionResult.PASS;
			if (Nightfolk.captorOf(figure) >= 0) {
				return livingOf(reader.level()).filter(l -> l.nights().free(reader, entity, figure)).isPresent() ? InteractionResult.SUCCESS : InteractionResult.PASS;
			}
			if (Affliction.isChanged(reader)) {
				reader.sendOverlayMessage(Component.literal("Only a growl comes out."));
				return InteractionResult.SUCCESS;
			}
			new Conversation(reader.level(), story, reader, entity).talk(figure);
			return InteractionResult.SUCCESS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer reader) || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) return InteractionResult.PASS;
			boolean read = livingOf(reader.level()).filter(living -> living.monuments().read(reader, hit.getBlockPos()) || living.bygones().read(reader, hit.getBlockPos()) || discovery.read(reader.level(), living.story(), reader, hit.getBlockPos())).isPresent();
			if (!read && level.getBlockState(hit.getBlockPos()).is(Blocks.BELL)) {
				// The bell still rings as usual.
				storyOf(reader.level()).ifPresent(s -> {
					if (!Legends.takeOver(reader, hit.getBlockPos()) && !Reclaiming.ring(reader.level(), s, reader, hit.getBlockPos())) Founding.ring(reader, hit.getBlockPos());
				});
			}
			return read ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
	}

	static StoryLevel storyOf(DfWorld world, DfTerrain terrain) {
		return STORIES.computeIfAbsent(world, w -> new StoryLevel(w, terrain, (x, z) -> terrain.column(x, z).surfaceY() - 1, terrain::cavernFloor, first == null ? Set.of() : first.sites(w), first == null ? Set.of() : first.withoutHalls(w), first == null ? Set.of() : first.withoutDungeons(w), first == null ? Set.of() : first.withStraightStreets(w)));
	}

	/** Villages up to this number were founded before buildings had looks. */
	static int firstVillages(int highest) { return first == null ? -1 : first.villages(highest); }

	static int straightVillages(int highest) { return first == null ? -1 : first.straightVillages(highest); }

	/** Answers what a player said to someone. Ignores anyone who is not a named person within reach. */
	public static void reply(ServerPlayer player, Entity speaker, String reply) {
		if (reply.equals(TalkView.FAREWELL)) {
			Listening.end(player);
			return;
		}
		StoryLevel story = storyOf(player.level()).orElse(null);
		if (story == null || !(speaker instanceof LivingEntity living) || !living.isAlive() || Surrender.hasSurrendered(living)
			|| player.distanceTo(speaker) > Listening.TALKING_DISTANCE) return;
		if (livingOf(player.level()).filter(world -> world.caravans().replied(player, speaker, reply) || world.armies().replied(player, speaker, reply)).isPresent()) return;
		if (SeaTalk.replied(player, speaker, reply) || Harbormaster.replied(player, speaker, reply)) return;
		if (CivicModule.replied(player, speaker, reply) || Tribes.replied(player, speaker, reply)) return;
		HistoricalFigure figure = story.world().figure(Inhabitants.figureId(speaker));
		if (figure == null || Beasts.isBeast(figure) || Outlaws.isBandit(story.history(), figure)) return;
		new Conversation(player.level(), story, player, speaker).reply(figure, reply);
	}

	/** What became of a place, or what lies below it, in a line. */
	public static String describe(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		return Delving.describe(level, story, place.site().id()).orElseGet(() -> place.plan().fate().describe(story.history()));
	}

	/** The name of the place whose dungeon a player is in. */
	public static Optional<String> dungeonAt(ServerPlayer player, StoryLevel story) {
		return story.dungeonAt(player.blockPosition(), 0).map(d -> Names.within(story.history().siteName(d.site())));
	}

	/** True while somebody keeps watch in the dungeon that a player is in. */
	public static boolean isWatched(ServerPlayer player, StoryLevel story) {
		return story.dungeonAt(player.blockPosition(), 0).filter(d -> Delving.isSealed(player.level(), story, d)).isPresent();
	}

	/** What a quest pays, in short. */
	public static String payOf(Quest quest) { return Bounty.inShort(quest); }

	/** True if a town has far too little of something. */
	public static boolean isShort(ServerLevel level, int site, Ware ware) { return livingOf(level).filter(living -> living.scarcity().isShort(site, ware)).isPresent(); }

	/** True if it has more than it can use. */
	public static boolean hasPlenty(ServerLevel level, int site, Ware ware) { return livingOf(level).filter(living -> living.scarcity().hasPlenty(site, ware)).isPresent(); }

	/** What a player brought to a town for pay. If that is what it lacks, it helps as much as a gift would. */
	public static void helped(ServerPlayer player, int site, ItemStack kind, int count) {
		livingOf(player.level()).ifPresent(living -> living.scarcity().helped(player, site, kind, count));
	}

	/** True while an army marches for this people or against them. */
	public static boolean isAtWar(ServerLevel level, int civ) {
		return livingOf(level).filter(living -> living.campaigns().stream().anyMatch(c -> c.attackerId() == civ || c.defenderId() == civ)).isPresent();
	}

	/** True for someone who is on the road with an army or a caravan. */
	public static boolean isAway(ServerLevel level, int figure) { return StoryData.of(level).away.contains(figure); }

	/** True for an artifact that history knows. */
	public static boolean isRelic(ItemStack stack) { return Relics.idOf(stack) >= 0; }

	/** True for an artifact that somebody asks to have back. */
	public static boolean isWanted(ServerLevel level, ItemStack stack) {
		int relic = Relics.idOf(stack);
		return storyOf(level).filter(story -> story.questMaker().open(StoryData.of(level).deeds()).stream()
			.anyMatch(q -> q.kind() == Quest.Kind.RECOVER_ARTIFACT && q.targetId() == relic)).isPresent();
	}

	/** True once an accepted quest only needs the player to go back to whoever asked. */
	public static boolean isFulfilled(ServerPlayer player, StoryLevel story, Quest quest) {
		return new Conversation(player.level(), story, player).isFulfilled(quest);
	}

	/** For tests that tell a story in a level without an export. Null goes back to exports. */
	static synchronized void setSource(Function<ServerLevel, Optional<StoryLevel>> newSource) {
		source = newSource == null ? EXPORTS : newSource;
		LEVELS.clear();
	}

	/** How the guilds of this world stand, also those that are gone. Empty where there is no history. */
	public static List<Chapter> guilds(ServerLevel level) { return livingOf(Underworld.landOf(level)).map(LivingWorld::guilds).orElse(List.of()); }

	/** A player does something for a guild, or against it. Waits until that is written down, and gives what is told about it. */
	public static List<String> order(ServerPlayer player, GuildOrder order) {
		LivingWorld living = livingOf(Underworld.landOf(player.level())).orElse(null);
		if (living == null) return List.of();
		List<HistoricalEvent> written = living.guild(Legends.nameOf(player), order);
		Teller teller = new Teller(living.story().history());
		return written.stream().map(teller::tell).flatMap(Optional::stream).toList();
	}

	/** True for whoever threatens the whole world now. They are in no other place then. */
	public static boolean isThreat(ServerLevel level, int figure) { return livingOf(Underworld.landOf(level)).map(LivingWorld::doom).filter(d -> !d.isOver() && d.figure() == figure).isPresent(); }

	/** Seasons since this world began. */
	public static int seasonsOf(ServerLevel level) { return livingOf(Underworld.landOf(level)).map(LivingWorld::seasons).orElse(0); }

	/** For tests, and for pictures: has a town finish what it builds, however long that takes. */
	public static void buildAll(ServerLevel level, int site) { livingOf(level).ifPresent(living -> living.growing().hurry(site, 200_000)); }

	/** The story as it stands now. It is replaced each time a season passes, so do not keep it. */
	public static Optional<StoryLevel> storyOf(ServerLevel level) {
		return livingOf(level).map(LivingWorld::story);
	}

	/** The story as the export told it, whatever has happened since. */
	public static Optional<StoryLevel> exportOf(ServerLevel level) {
		return livingOf(level).map(LivingWorld::exported);
	}

	/** Those who live in this town now and are at home, as far as they have a body. */
	public static List<HistoricalFigure> peopleOf(ServerLevel level, StoryLevel story, int site) {
		StoryData data = StoryData.of(level);
		return story.residents().of(site).stream().limit(Inhabitants.MAX_PEOPLE)
			.filter(f -> !data.isGone(f.id()) && !data.away.contains(f.id()) && !Companions.isCompanion(level, f.id()) && !Curses.isMask(f)).toList();
	}

	/** Deeds that are not in the history of {@link #storyOf} yet. */
	public static List<Deed> unwrittenDeeds(ServerLevel level) {
		return livingOf(level).map(LivingWorld::unwritten).orElse(List.of());
	}

	/** True while an army or a beast is on its way to a town here, or in it. */
	public static boolean isRaided(ServerLevel level) {
		return livingOf(level).filter(l -> l.raids().isUnderWay()).isPresent();
	}

	/**
	 * Where someone in a player's fortress goes for this, and what they look at there. Empty in any other place.
	 *
	 * @param need null for their daily work
	 */
	public static Optional<Vec3[]> spotFor(ServerLevel level, int site, int figure, Need need) {
		return livingOf(level).flatMap(living -> living.forts().spotFor(site, figure, need));
	}

	/** The figure who preaches on the square of this town right now. */
	public static Optional<Integer> preacherAt(ServerLevel level, int site) {
		return livingOf(level).flatMap(living -> living.creeds().rites().preacher(site)).map(Faiths.Prophet::figure);
	}

	/** Where someone in this town goes to celebrate, or to hear a prophet. Empty if there is nothing of that, or nothing for them to do right now. */
	public static Optional<Festivities.Spot> festivalSpot(ServerLevel level, int site, int figure) {
		return livingOf(level).flatMap(living -> living.festivities().spotFor(site, figure).or(() -> living.creeds().rites().spotFor(site, figure)));
	}

	/** True while a prophet speaks on the square of this town. */
	public static boolean isPreachedAt(ServerLevel level, int site) {
		return livingOf(level).filter(living -> living.creeds().rites().preacher(site).isPresent()).isPresent();
	}

	/** Where someone goes next who is on the way to a place that may be behind a wall. That is a gateway, or the place itself. */
	public static Vec3 wayTo(ServerLevel level, Vec3 from, Vec3 to) {
		StoryLevel story = storyOf(level).orElse(null);
		return story == null ? to : story.throughGate(from, to);
	}

	/** Called every tick after a mob has decided where to go, and before it moves. */
	public static void guide(Mob mob) {
		if (mob.entityTags().contains(Curses.MASK_TAG) && mob.level() instanceof ServerLevel level) {
			livingOf(level).ifPresent(living -> living.vampires().guide(mob));
		}
	}

	/** For the journal: what is known about deaths in this town. */
	public static List<String> describeDeaths(ServerPlayer player, int site) {
		return livingOf(player.level()).map(living -> living.vampires().notes(player, site)).orElse(List.of());
	}

	/** For the journal: the villain's trail that this player follows, or null. */
	public static AdventurerView.Inquiry inquiry(ServerPlayer player) {
		return livingOf(player.level()).map(living -> living.intrigues().inquiry(player)).orElse(null);
	}

	/** Where that trail leads. Empty once the player is there. */
	public static Optional<StoryLevel.PlacedSite> trailOf(ServerPlayer player) {
		return livingOf(player.level()).flatMap(living -> living.intrigues().goal(player));
	}

	/** For the journal: the caravans that a player promised to guard. */
	public static List<AdventurerView.Promise> guardedCaravans(ServerPlayer player) {
		return livingOf(player.level()).map(living -> living.caravans().promises(player)).orElse(List.of());
	}

	/** For the journal: the armies that a player fights for. */
	public static List<AdventurerView.Promise> oaths(ServerPlayer player) {
		return livingOf(player.level()).map(living -> living.armies().promises(player)).orElse(List.of());
	}

	/** The borders a player knows, and the wild land they have seen change. */
	public static Borders wildsOn(Borders borders, ServerPlayer player) {
		return livingOf(player.level()).map(living -> living.wilds().on(borders, player)).orElse(borders);
	}

	/** For the journal: what a player promised to towns that run short of something, and to those who miss their dead or whose kin a troll took. */
	public static List<AdventurerView.Promise> helpPromised(ServerPlayer player) {
		return livingOf(player.level()).map(living -> Stream.of(living.scarcity().promises(player), living.bygones().promises(player), living.nights().promises(player)).flatMap(List::stream).toList()).orElse(List.of());
	}

	/** For the journal: what a town celebrates and believes, and what it lacks if the player knows. */
	public static List<String> describeWant(ServerPlayer player, int site) {
		return livingOf(player.level()).map(living -> Stream.concat(living.festivities().describe(site).stream(), Stream.concat(living.scarcity().describe(player, site).stream(), living.creeds().describe(site).stream())).toList()).orElse(List.of());
	}

	/** What time of the year it is. Empty if no history goes on here. */
	public static Optional<Moment> moment(ServerLevel level) {
		return livingOf(level).filter(LivingWorld::canGoOn).map(LivingWorld::moment);
	}

	/** The festival that this town celebrates right now. */
	public static Optional<Festival> festivalAt(ServerLevel level, int site) {
		return livingOf(level).flatMap(living -> living.festivities().at(site));
	}

	/** The name of the festival in the town that this player is in, or an empty string. */
	public static String festivalNear(ServerPlayer player) {
		return livingOf(player.level()).flatMap(living -> living.festivities().near(player)).map(Festival::name).orElse("");
	}

	/** Such as "Autumn 252", or an empty string. */
	public static String season(ServerLevel level) {
		return livingOf(level).map(LivingWorld::shortDate).orElse("");
	}

	/** True while enemies are in this place. */
	public static boolean isAttacked(ServerLevel level, int site) {
		return livingOf(level).filter(living -> living.raids().isAttacked(site)).isPresent();
	}

	/** True while an army or a beast attacks the town or fortress that this spot belongs to. */
	public static boolean isUnderAttack(ServerLevel level, BlockPos pos) {
		return livingOf(level).filter(living -> living.raids().isUnderAttack(pos)).isPresent();
	}

	/** True for those who came to attack a place, also after they lost. */
	public static boolean isRaider(LivingEntity entity) {
		return entity.entityTags().contains(Raids.RAIDER_TAG);
	}

	/** The people who attack within sight of this player, whether it is a town or another army. */
	public static Optional<Integer> attackersNear(ServerPlayer player) {
		return livingOf(player.level()).flatMap(living -> living.raids().attackersNear(player).or(() -> living.armies().attackersNear(player)));
	}

	/** Whoever keeps this land evil, such as a necromancer in a tower close by. */
	public static Optional<HistoricalFigure> feederOf(ServerLevel level, Coord tile) { return livingOf(level).flatMap(living -> living.wilds().feederOf(tile)); }

	/** What is wrong with the land where this player stands, or an empty string. */
	public static String troubleAt(ServerPlayer player) {
		return livingOf(player.level()).map(living -> living.wilds().troubleAt(player)).orElse("");
	}

	/** What a player with land or a throne should know at once, and who speaks on the square. */
	public static List<HudView.Condition> cares(ServerPlayer player) {
		return livingOf(player.level()).map(living -> Stream.concat(living.reigns().cares(player).stream(), living.creeds().cares(player).stream()).toList()).orElse(List.of());
	}

	/** What this town is to a player, such as "Your own town", or an empty string. */
	public static String holds(ServerPlayer player, int site) {
		return livingOf(player.level()).map(living -> living.reigns().holds(player, site)).orElse("");
	}

	/** True if a player serves or rules this people. */
	public static boolean serves(ServerPlayer player, int civ) {
		return livingOf(player.level()).filter(living -> living.reigns().serves(player, civ)).isPresent();
	}

	/** True if the full moon means anything in this level. */
	public static boolean hasWerebeasts(ServerLevel level) {
		return level.getGameRules().get(HistoryRules.WEREBEASTS);
	}

	/** History goes on during a journey that the players do not see. */
	public static void skipTime(ServerLevel level, int ticks) {
		livingOf(level).ifPresent(living -> living.skip(ticks));
	}

	/** Lets history know that a player opened the underworld here. {@code then} gets the demon who rules below, or -1, and the nearest site, or -1. */
	public static void openUnderworld(ServerLevel land, String player, int x, int z, LivingWorld.IntBinaryConsumer then) {
		livingOf(land).ifPresent(living -> living.breach(player, x, z, then));
	}

	static synchronized Optional<LivingWorld> livingOf(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, l -> source.apply(l).map(story -> new LivingWorld(l, story)));
	}

	private static void remember(LivingEntity entity, DamageSource cause) {
		count(entity, cause);
		if (entity.level() instanceof ServerLevel level) {
			livingOf(level).ifPresent(living -> {
				ServerPlayer slayer = cause.getEntity() instanceof ServerPlayer p ? p : null;
				living.intrigues().died(entity, slayer);
				living.wilds().died(entity, slayer);
				living.nights().died(entity, slayer);
				living.threat().died(entity, slayer);
				Delving.died(entity, living, level, slayer);
			});
		}
	}

	private static void count(LivingEntity entity, DamageSource cause) {
		if (entity.level() instanceof ServerLevel level) {
			livingOf(level).ifPresent(living -> {
				living.raids().died(entity, cause.getEntity() instanceof ServerPlayer p ? p : null);
				living.caravans().died(entity, cause);
				living.armies().died(entity, cause);
			});
		}
		int figure = Inhabitants.figureId(entity);
		if (entity.level() instanceof ServerLevel level) livingOf(level).ifPresent(living -> living.vampires().died(entity, cause.getEntity() instanceof ServerPlayer p ? p : null));
		if (figure < 0 || !(entity.level() instanceof ServerLevel level)) return;
		// Deaths in the underworld belong to the history of the land above it.
		ServerLevel land = Underworld.landOf(level);
		storyOf(land).ifPresent(story -> {
			// Whoever did it has told already.
			if (StoryData.of(land).isGone(figure)) return;
			int site = land != level ? -1 : story.placeAround(entity.blockPosition()).map(p -> p.site().id()).orElse(-1);
			int year = story.year();
			boolean byPlayer = cause.getEntity() instanceof ServerPlayer;
			String player = cause.getEntity() instanceof ServerPlayer p ? Legends.nameOf(p) : "";
			StoryData.of(land).add(new Deed(byPlayer ? Deed.Kind.SLEW : Deed.Kind.DIED, figure, site, year, player));
			for (Artifact artifact : story.world().artifacts()) {
				if (artifact.holderId() == figure) entity.spawnAtLocation(level, Relics.create(level, artifact, story.history()));
			}
		});
	}
}
