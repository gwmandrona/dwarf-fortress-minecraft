package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.sound.SoundModule;
import io.github.gwmandrona.dfworlds.story.Builder;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Stores;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.AABB;

/** Performers, tales, and drinks for sale. */
final class Taverns {
	static final String PERFORMER_TAG = "dfworlds.performer";
	/** Tells the code for daily routines to leave someone alone. */
	private static final String BUSY_TAG = "dfworlds.busy";
	private static final String PLAY = "civic.play";
	private static final String TALE = "civic.tale";
	private static final String ROUND = "civic.round";

	private static final int DAY = 24_000;
	private static final int OPENS = 11_000;
	private static final int CLOSES = 16_000;
	/** Between two verses, at least and at most. In between, it is as long as the music needs. */
	private static final int VERSE_TICKS = 90, LONGEST_VERSE = 240;
	private static final int NOTE_TICKS = 8;
	private static final int BREAK_TICKS = 1200;
	private static final double EARSHOT = 16;
	/** Nobody appears in front of a player. */
	private static final double UNSEEN = 10;
	/** A town whose performer is gone finds another after so many days. */
	private static final int SEARCH_DAYS = 7;
	private static final int ROUND_STANDING = 2;
	/** Steps of a scale on which no two notes clash, as Minecraft pitches. */
	private static final float[] SCALE = {0.63F, 0.71F, 0.79F, 0.94F, 1.06F, 1.26F, 1.41F, 1.59F};

	/** What a performer is doing. Not saved: after a restart they simply begin again. */
	private static final class Show {
		private Ballad piece;
		private int verse;
		private long next;
		/** When the music is over. */
		private long ends;
		private int verseTicks;
		private long rested;
	}

	private static final Map<Villager, Show> SHOWS = new WeakHashMap<>();

	private Taverns() {
	}

	static Optional<StoryLevel.PlacedPlot> tavernOf(StoryLevel story, int site) {
		return story.plotsOf(site).stream().filter(p -> p.plot().use() == TownPlan.Use.TAVERN).findFirst();
	}

	private static boolean isInside(StoryLevel.PlacedPlot tavern, Entity someone) {
		return tavern.contains(someone.getX(), someone.getY(), someone.getZ());
	}

	/** Before the back wall, where everybody can see them. */
	private static BlockPos stage(StoryLevel.PlacedPlot tavern) {
		return tavern.at(0, 1, -tavern.plot().depth() / 2 + 2);
	}

	static boolean isPerformer(Entity entity) {
		return entity instanceof Villager && entity.entityTags().contains(PERFORMER_TAG);
	}

	private static List<Villager> performers(ServerLevel level, StoryLevel.PlacedPlot tavern) {
		return level.getEntitiesOfClass(Villager.class, new AABB(tavern.at(0, 1, 0)).inflate(64), v -> v.isAlive() && isPerformer(v));
	}

	/** Called every second for each player in a town. */
	static void visit(ServerPlayer player, Town town) {
		StoryLevel.PlacedPlot tavern = tavernOf(town.story(), town.id()).orElse(null);
		if (tavern == null || town.race().equals("GOBLIN") || !town.level().isPositionEntityTicking(stage(tavern))) {
			return;
		}
		List<Villager> performers = performers(town.level(), tavern);
		if (performers.isEmpty()) {
			hire(town, tavern);
			return;
		}
		Villager performer = performers.getFirst();
		Show show = SHOWS.computeIfAbsent(performer, p -> new Show());
		if (show.piece != null) {
			return;
		}
		long hour = Math.floorMod(town.level().getDefaultClockTime(), (long) DAY);
		boolean open = hour >= OPENS && hour < CLOSES;
		stayNear(performer, stage(tavern), open ? 2 : 6);
		if (open && isInside(tavern, player) && isInside(tavern, performer) && town.level().getGameTime() >= show.rested && !Listening.hasListener(player)) {
			begin(town, performer);
		}
	}

	private static void hire(Town town, StoryLevel.PlacedPlot tavern) {
		CivicData data = CivicData.of(town.level());
		long day = Faith.day(town.level());
		Long before = data.hired(town.id());
		BlockPos stage = stage(tavern);
		if (before != null && day - before < SEARCH_DAYS || town.level().getNearestPlayer(stage.getX(), stage.getY(), stage.getZ(), UNSEEN, false) != null) {
			return;
		}
		if (spawn(town, stage) != null) {
			data.hire(town.id(), day);
		}
	}

	static Villager spawn(Town town, BlockPos stage) {
		return employ(town, stage, switch (Math.floorMod(town.id(), 3)) {
			case 0 -> "Bard";
			case 1 -> "Poet";
			default -> "Singer";
		}, PERFORMER_TAG);
	}

	/** Somebody who came to this town for work, and does nothing else. */
	static Villager employ(Town town, BlockPos stage, String title, String tag) {
		Villager performer = EntityTypes.VILLAGER.create(town.level(), null, stage, EntitySpawnReason.EVENT, false, false);
		if (performer == null) {
			return null;
		}
		MobRoles.joinCivilization(performer, town.civ(), town.race());
		performer.setVillagerData(performer.getVillagerData().withProfession(town.level().registryAccess(), VillagerProfession.NITWIT));
		performer.setCustomName(Component.literal(title));
		performer.setPersistenceRequired();
		performer.addTag(Stores.STAFF_TAG);
		performer.addTag(tag);
		performer.addTag(BUSY_TAG);
		return town.level().addFreshEntity(performer) ? performer : null;
	}

	static void stayNear(Villager performer, BlockPos stage, double distance) {
		if (performer.blockPosition().closerThan(stage, distance) || performer.isSleeping()) {
			return;
		}
		boolean seen = performer.level().getNearestPlayer(performer, UNSEEN) != null
			|| performer.level().getNearestPlayer(stage.getX(), stage.getY(), stage.getZ(), UNSEEN, false) != null;
		if (!seen) {
			performer.teleportTo(stage.getX() + 0.5, stage.getY(), stage.getZ() + 0.5);
		} else {
			BehaviorUtils.setWalkAndLookTargetMemories(performer, stage, 0.6F, 1);
		}
	}

	/** What a performer would sing if they began now. */
	static Ballad pieceNow(Town town) {
		return Legends.ballad(town.level(), town.story(), town.place().site(), town.level().getGameTime() / BREAK_TICKS);
	}

	private static void begin(Town town, Villager performer) {
		Show show = SHOWS.computeIfAbsent(performer, p -> new Show());
		show.piece = pieceNow(town);
		show.verse = -1;
		show.next = town.level().getGameTime();
		int music = SoundModule.sing(performer, SoundModule.bandOf(town.level(), town.story(), town.place().site()), show.next / BREAK_TICKS);
		show.ends = show.next + music;
		show.verseTicks = Math.clamp(music / (show.piece.verses().size() + 1), VERSE_TICKS, LONGEST_VERSE);
	}

	/** Called every tick. */
	static void perform(ServerLevel level) {
		if (SHOWS.isEmpty()) {
			return;
		}
		for (Map.Entry<Villager, Show> entry : List.copyOf(SHOWS.entrySet())) {
			Villager performer = entry.getKey();
			Show show = entry.getValue();
			if (performer.level() != level) {
				continue;
			}
			if (performer.isRemoved() || !performer.isAlive()) {
				SHOWS.remove(performer);
			} else if (show.piece != null) {
				play(level, performer, show);
			}
		}
	}

	private static void play(ServerLevel level, Villager performer, Show show) {
		long now = level.getGameTime();
		if (performer.getLastHurtByMob() != null && performer.tickCount - performer.getLastHurtByMobTimestamp() < 100) {
			show.piece = null;
			show.rested = now + BREAK_TICKS;
			SoundModule.hush(performer);
			return;
		}
		performer.getNavigation().stop();
		performer.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		if (now % NOTE_TICKS == 0 && performer.getRandom().nextInt(4) > 0) {
			float pitch = SCALE[performer.getRandom().nextInt(SCALE.length)];
			SoundModule.pluck(performer, pitch);
			level.sendParticles(ParticleTypes.NOTE, performer.getX(), performer.getEyeY() + 0.6, performer.getZ(), 1, 0.3, 0.1, 0.3, 1);
		}
		if (now < show.next) {
			return;
		}
		if (show.verse >= show.piece.verses().size() && now < show.ends) {
			// All has been told, but the tune goes on.
			show.next = show.ends;
			return;
		}
		show.next = now + show.verseTicks;
		List<ServerPlayer> audience = level.players().stream().filter(p -> p.distanceTo(performer) <= EARSHOT).toList();
		String name = performer.getName().getString();
		if (show.verse < 0) {
			tell(audience, "The " + name.toLowerCase(Locale.ROOT) + " " + show.piece.opening());
		} else if (show.verse < show.piece.verses().size()) {
			Ballad.Verse verse = show.piece.verses().get(show.verse);
			tell(audience, "\u266a " + verse.words());
			audience.forEach(listener -> learn(listener, verse.eventId()));
		} else {
			level.playSound(null, performer.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1, 1);
			cheer(level, performer);
			show.piece = null;
			show.rested = now + BREAK_TICKS;
		}
		show.verse++;
	}

	private static void tell(List<ServerPlayer> audience, String words) {
		audience.forEach(listener -> listener.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC)));
	}

	private static void learn(ServerPlayer listener, int event) {
		StoryData data = StoryData.of(listener.level());
		if (data.journal(listener.getUUID()).knownEvents().add(event)) {
			data.setDirty();
			EverydaySkills.heardSomethingNew(listener);
		}
	}

	private static void cheer(ServerLevel level, LivingEntity middle) {
		for (Villager guest : level.getEntitiesOfClass(Villager.class, middle.getBoundingBox().inflate(8, 3, 8))) {
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, guest.getX(), guest.getEyeY() + 0.4, guest.getZ(), 4, 0.3, 0.2, 0.3, 0);
		}
	}

	/** A player speaks to a performer. Without the mod's screens, that alone asks for a song. */
	static void approach(ServerPlayer player, Villager performer) {
		Town town = townOf(player, performer);
		if (town == null) {
			return;
		}
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			request(town, performer);
			return;
		}
		Listening.begin(player, performer, true);
		say(player, town, performer, "Welcome, friend. Sit down, have something to drink, and listen.", true);
	}

	static Town townOf(ServerPlayer player, Villager performer) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		return story == null ? null : story.placeAt(performer.getBlockX(), performer.getBlockZ())
			.flatMap(place -> Town.of(player.level(), story, place.site().id())).orElse(null);
	}

	private static void say(ServerPlayer player, Town town, Villager performer, String words, boolean more) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			player.sendSystemMessage(Component.literal(words));
			return;
		}
		TalkView.Reply farewell = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");
		List<TalkView.Reply> replies = more ? List.of(new TalkView.Reply(PLAY, "Play something for us."), new TalkView.Reply(TALE, "Let me tell a tale of my own."),
			new TalkView.Reply(ROUND, "A round for everyone! (" + Coins.silverWords(Prices.ROUND) + ")"), farewell) : List.of(farewell);
		String tavern = tavernOf(town.story(), town.id()).map(p -> p.plot().name()).filter(n -> !n.isEmpty()).map(n -> " at " + Names.within(n)).orElse("");
		String name = performer.getName().getString();
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(performer.getId(), name, "performer" + tavern, words, replies)));
	}

	/** The id comes from the client, so nothing about it is certain. */
	static void reply(ServerPlayer player, Villager performer, String id) {
		Town town = townOf(player, performer);
		if (town == null || Standing.isEnemy(player, town.civ())) {
			return;
		}
		switch (id) {
			case PLAY -> say(player, town, performer, request(town, performer) ? "Gladly. Listen, then." : "Let me finish this one first.", false);
			case TALE -> say(player, town, performer, tale(player, town, player.getRandom().nextInt(20) + 1), true);
			case ROUND -> say(player, town, performer, round(player, town, performer), true);
			default -> { }
		}
	}

	private static boolean request(Town town, Villager performer) {
		if (SHOWS.computeIfAbsent(performer, p -> new Show()).piece != null) {
			return false;
		}
		begin(town, performer);
		return true;
	}

	/** @param die from 1 to 20 */
	static String tale(ServerPlayer player, Town town, int die) {
		CivicData.Affairs affairs = CivicData.of(player);
		long day = Faith.day(town.level());
		if (affairs.tales().getOrDefault(town.id(), -1L) == day) {
			return "You had your turn today. Let the others have theirs.";
		}
		affairs.tales().put(town.id(), day);
		CivicData.of(town.level()).setDirty();
		List<Deed> deeds = StoryData.of(town.level()).deeds().stream().filter(d -> d.player().equals(Legends.nameOf(player))).toList();
		Crowd crowd = Crowd.judge(die, PlayerSkills.of(player).level(Skill.PERSUADER), deeds.size(), Drinking.stage(player));
		EverydaySkills.toldTale(player);
		if (crowd.standing() > 0) {
			Standing.earn(player, town.civ(), crowd.standing());
			Money.give(player, Coins.silver(crowd.silver()));
		}
		return (deeds.isEmpty() ? "You have no great deeds to tell of yet, so you tell them about the road. "
			: "You tell them how it was. \"" + deeds.getLast().tell(town.story().history()) + "\" ") + crowd.words();
	}

	static String round(ServerPlayer player, Town town, Villager performer) {
		if (!Purse.pay(player, Prices.ROUND)) {
			return "A kind thought, but the barrels are not free.";
		}
		List<Drink> drinks = Drink.of(town.race());
		Purse.give(player, Drinking.pour(drinks.get(player.getRandom().nextInt(drinks.size()))));
		cheer(town.level(), performer);
		CivicData.Affairs affairs = CivicData.of(player);
		long day = Faith.day(town.level());
		if (affairs.rounds().getOrDefault(town.id(), -1L) == day) {
			return "Another one! They will never let you leave.";
		}
		affairs.rounds().put(town.id(), day);
		CivicData.of(town.level()).setDirty();
		Standing.earn(player, town.civ(), ROUND_STANDING);
		return "To your health! They will remember that. Here is one for you, too.";
	}

	/** Puts drinks on a tavern keeper's list before a player sees it. Their barrels never run dry. */
	static void stock(ServerPlayer player, Villager keeper) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		Town town = story == null ? null : Town.at(player, story).orElse(null);
		if (town == null || keeper.isBaby() || !keeper.entityTags().contains(Stores.STAFF_TAG)
			|| !keeper.getVillagerData().profession().is(VillagerProfession.BUTCHER)) {
			return;
		}
		for (Drink drink : Drink.of(town.race())) {
			MerchantOffer known = keeper.getOffers().stream().filter(o -> ItemStack.isSameItemSameComponents(o.getResult(), Drinking.pour(drink)))
				.findFirst().orElse(null);
			if (known == null) {
				keeper.getOffers().add(new MerchantOffer(Market.cost(Coins.silver(Prices.DRINK)), Drinking.pour(drink), 16, 0, 0));
			} else {
				known.resetUses();
			}
		}
	}
}
