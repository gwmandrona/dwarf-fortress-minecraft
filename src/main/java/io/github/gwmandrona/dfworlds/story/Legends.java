package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.cavern.Tribes;
import io.github.gwmandrona.dfworlds.civic.CivicData;
import io.github.gwmandrona.dfworlds.civic.Ballad;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.embark.EmbarkModule;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.fighting.Fighting;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.legend.Farewell;
import io.github.gwmandrona.dfworlds.legend.Feat;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.legend.LegendView;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.NameMaker;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.hunt.HuntersBook;
import io.github.gwmandrona.dfworlds.rune.Runebook;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.smithing.Melting;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import io.github.gwmandrona.dfworlds.ui.LegendPayloads;
import io.github.gwmandrona.dfworlds.underworld.UnderworldData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * The lives a player leads in one world, one after the other. When a character dies for good or retires, they become a
 * person in history, and the player goes on as somebody new who can meet what is left of them.
 */
public final class Legends {
	public static final int LONGEST_NAME = 32;
	/** Ticks since the last blow until someone is safe enough to retire. */
	private static final int AT_PEACE = 200;
	/** As many friends, and as many enemies, as history remembers of one adventurer. */
	private static final int MOST_FRIENDS = 12;
	private static final int DEEDS_SHOWN = 40;
	/** What the last character thinks of the next one. */
	private static final int KINDRED = 45;
	/** For those who come from no people in particular. */
	private static final String OUTSIDER_RACE = "HUMAN";

	private Legends() {}

	static void init() {
		LegendPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(LegendPayloads.Ask.TYPE, (ask, context) -> show(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(LegendPayloads.Retire.TYPE, (retire, context) -> retire(context.player()).ifPresent(problem -> {
			context.player().sendSystemMessage(Component.literal(problem));
			show(context.player());
		}));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (CreatureModule.isDfLevel(handler.player.level())) remember(handler.player);
		});
		// What is saved with the player reaches their new body in the same event, before or after this, depending on which mod was loaded first.
		Identifier late = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "after_attachments");
		ServerPlayerEvents.AFTER_RESPAWN.addPhaseOrdering(Event.DEFAULT_PHASE, late);
		ServerPlayerEvents.AFTER_RESPAWN.register(late, (before, player, alive) -> {
			if (!alive && Origins.isChoosing(player)) EmbarkModule.beginAnew(player);
		});
	}

	// --- Names -------------------------------------------------------------------------------------------------------

	/** What the player's character is called. The first one goes by the player's own name unless they chose another. */
	public static String nameOf(ServerPlayer player) {
		return LegendData.of(player.level()).name(player.getUUID()).orElseGet(() -> player.getGameProfile().name());
	}

	private static void remember(ServerPlayer player) {
		LegendData.of(player.level()).face(nameOf(player), ResolvableProfile.createResolved(player.getGameProfile()));
	}

	/** Names to suggest for a new character by the civilization they come from, and at -1 for an outsider. */
	public static Map<Integer, String> suggestions(ServerPlayer player, StoryLevel story, Iterable<Integer> civilizations) {
		LegendData data = LegendData.of(player.level());
		if (data.pastOf(player.getUUID()).isEmpty()) return Map.of(-1, nameOf(player));
		NameMaker names = new NameMaker(story.built().world());
		Random dice = new Random(player.getRandom().nextLong());
		Map<Integer, String> suggested = new HashMap<>();
		for (int civ : civilizations) {
			String race = story.history().entity(civ).map(Entity::race).orElse(OUTSIDER_RACE);
			suggested.put(civ, suggest(data, player, names, race, dice));
		}
		suggested.put(-1, suggest(data, player, names, OUTSIDER_RACE, dice));
		return suggested;
	}

	private static String suggest(LegendData data, ServerPlayer player, NameMaker names, String race, Random dice) {
		for (int tries = 0; tries < 20; tries++) {
			String name = tidy(names.person(race, dice).map(Names::title).orElse(""));
			if (!name.isEmpty() && !isTaken(data, player, name)) return name;
		}
		// Some exports name nobody of a race.
		for (int number = 2; ; number++) {
			String name = player.getGameProfile().name() + " " + "I".repeat(Math.min(number, 3)) + (number > 3 ? number : "");
			if (!isTaken(data, player, name)) return name;
		}
	}

	private static boolean isTaken(LegendData data, ServerPlayer player, String name) {
		return data.isTaken(player.getUUID(), name) || player.level().getServer().getPlayerList().getPlayers().stream()
			.anyMatch(other -> other != player && nameOf(other).equalsIgnoreCase(name));
	}

	private static String tidy(String name) {
		String clean = name.replaceAll("[^\\p{L}\\p{N}_' -]", "").replaceAll("\\s+", " ").strip();
		return clean.substring(0, Math.min(clean.length(), LONGEST_NAME)).strip();
	}

	/** Gives a new character their name. An empty string takes one that would have been suggested. Returns what is wrong with it, if anything. */
	public static Optional<String> name(ServerPlayer player, StoryLevel story, String wanted, int civ) {
		LegendData data = LegendData.of(player.level());
		String name = tidy(wanted);
		if (name.isEmpty()) name = suggestions(player, story, civ < 0 ? List.of() : List.of(civ)).getOrDefault(civ, nameOf(player));
		// Everyone's first character may have the name of their account.
		if (name.equals(nameOf(player)) && data.pastOf(player.getUUID()).isEmpty()) {
			remember(player);
			return Optional.empty();
		}
		// Battles name everyone who fought, with this word between them.
		if (name.contains(" and ")) return Optional.of("A name cannot have \"and\" in it.");
		if (isTaken(data, player, name)) return Optional.of("There is someone called " + name + " already.");
		data.name(player.getUUID(), name);
		remember(player);
		return Optional.empty();
	}

	// --- The end of a life -------------------------------------------------------------------------------------------

	/** Ends this character's time as an adventurer, and lets the player choose who comes next. Returns why that is not possible now, if so. */
	public static Optional<String> retire(ServerPlayer player) {
		String problem = problem(player);
		if (!problem.isEmpty()) return Optional.of(problem);
		ServerLevel level = player.level();
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		int town = refuge(player, living);
		String name = nameOf(player), byname = legendOf(living, name).byname();
		Companions.partAll(player);
		BlockPos at = player.blockPosition();
		boolean here = town >= 0 && living.story().placeAt(at.getX(), at.getZ()).filter(p -> p.site().id() == town).isPresent();
		int figure = living.farewell(Farewell.retired(name, raceOf(player, living.story(), town), town, liked(player, true), liked(player, false)));
		LegendData.of(level).add(new LegendData.Past(name, player.getUUID(), figure, living.story().year(), false, takeAll(player)));
		if (figure >= 0 && here) settle(level, living, town, figure, at);
		String where = town < 0 ? "" : " in " + living.story().history().siteName(town);
		clear(player, living);
		player.sendSystemMessage(Component.literal((byname.isEmpty() ? name : name + " " + byname) + " has laid down their arms, and lives on" + where + ". Somebody else sets out now.").withStyle(ChatFormatting.GOLD));
		EmbarkModule.beginAnew(player);
		return Optional.empty();
	}

	/** In a player's own fortress, they come with the others. */
	private static void settle(ServerLevel level, LivingWorld living, int town, int figure, BlockPos at) {
		if (StoryData.of(level).founding(town).isPresent()) return;
		StoryLevel story = living.story();
		HistoricalFigure hero = story.world().figure(figure);
		StoryLevel.PlacedSite place = story.place(town).orElse(null);
		if (hero != null && place != null && Inhabitants.embody(level, story, place, hero, at) != null) living.embodied(figure, town);
	}

	/** Why this player cannot retire now, or an empty string. */
	private static String problem(ServerPlayer player) {
		ServerLevel level = player.level();
		if (!CreatureModule.isDfLevel(level) || StoryModule.livingOf(level).isEmpty()) return "This is no place to settle down.";
		if (Underworld.is(level)) return "Nobody settles down in the underworld.";
		if (Origins.isChoosing(player) || !player.isAlive() || player.isSpectator()) return "There is nobody to retire.";
		if (Affliction.isChanged(player)) return "Wait until you are yourself again.";
		if (player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < AT_PEACE) return "Not in the middle of a fight.";
		return "";
	}

	/** The town they are in, or a place of their own, or where they came from, or the nearest one that would have them. */
	private static int refuge(ServerPlayer player, LivingWorld living) {
		StoryLevel story = living.story();
		StoryLevel.PlacedSite here = story.placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		if (here != null && takesIn(player, story, here.site())) return here.site().id();
		for (int own : living.forts().ownedBy(player)) {
			if (story.place(own).filter(p -> takesIn(player, story, p.site())).isPresent()) return own;
		}
		int home = Origins.of(player).map(Origins.Origin::siteId).orElse(-1);
		if (story.history().site(home).filter(s -> takesIn(player, story, s)).isPresent()) return home;
		return story.places().stream().filter(p -> takesIn(player, story, p.site()))
			.min(Comparator.comparingInt(p -> p.distance(player.getBlockX(), player.getBlockZ()))).map(p -> p.site().id()).orElse(-1);
	}

	private static boolean takesIn(ServerPlayer player, StoryLevel story, Site site) {
		return site.ownerId() >= 0 && !Outlaws.isCamp(site) && !site.type().contains("tower") && SiteFate.of(story.history(), site).kind() == SiteFate.Kind.STANDING
			&& !Standing.isEnemy(player, site.ownerId());
	}

	/** Called just before a player dies. With the setting on, this character does not come back. */
	public static void dying(ServerPlayer player, DamageSource cause) {
		ServerLevel level = player.level(), land = Underworld.is(level) ? Underworld.landOf(level) : level;
		if (!land.getGameRules().get(WorldSettings.FINAL_DEATH) || level.getLevelData().isHardcore() || player.isSpectator() || Origins.isChoosing(player)) return;
		// Deaths in the Nether or the End count too, as long as the world above is one of Dwarf Fortress.
		if (!CreatureModule.isDfLevel(land)) land = level.getServer().overworld();
		LivingWorld living = CreatureModule.isDfLevel(land) ? StoryModule.livingOf(land).orElse(null) : null;
		if (living == null) return;
		StoryLevel story = living.story();
		String name = nameOf(player), byname = legendOf(living, name).byname();
		int home = Origins.of(player).map(Origins.Origin::siteId).filter(id -> story.history().site(id).isPresent()).orElse(-1);
		BlockPos at = land == level ? player.blockPosition() : null;
		int site = at == null ? -1 : story.placeAt(at.getX(), at.getZ()).map(p -> p.site().id()).orElse(-1);
		int slayer = cause.getEntity() instanceof LivingEntity killer ? Inhabitants.figureId(killer) : -1;
		Companions.partAll(player);
		ItemStack travels = Discovery.journal(land, story, player);
		int figure = living.farewell(new Farewell(name, raceOf(player, story, home), home, causeOf(cause), site, slayer, liked(player, true), liked(player, false)));
		List<ItemStack> goods = takeAll(player);
		goods.add(travels);
		Optional<BlockPos> grave = living.monuments().bury(name, byname, at, home, goods);
		// Better in the open than gone.
		if (grave.isEmpty()) goods.forEach(stack -> player.spawnAtLocation(level, stack));
		LegendData.of(land).add(new LegendData.Past(name, player.getUUID(), figure, story.year(), true, List.of()));
		clear(player, living);
		EmbarkModule.startChoosing(player);
		player.sendSystemMessage(Component.literal("The story of " + (byname.isEmpty() ? name : name + " " + byname) + " ends here."
			+ grave.map(pos -> " They were buried at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ", with everything they had.").orElse("")).withStyle(ChatFormatting.GOLD));
	}

	/** In the words that Dwarf Fortress uses. */
	private static String causeOf(DamageSource cause) {
		if (cause.is(DamageTypeTags.IS_FALL)) return "fell";
		if (cause.is(DamageTypeTags.IS_DROWNING)) return "drowned";
		if (cause.is(DamageTypeTags.IS_FIRE)) return "burned";
		if (cause.is(DamageTypes.STARVE)) return "hunger";
		if (cause.is(DamageTypes.IN_WALL)) return "suffocated";
		if (cause.getEntity() == null) return "unknown";
		return cause.is(DamageTypeTags.IS_PROJECTILE) ? "shot" : "struck";
	}

	private static String raceOf(ServerPlayer player, StoryLevel story, int town) {
		return Origins.of(player).map(Origins.Origin::race).filter(r -> !r.isBlank()).orElseGet(() -> story.history().site(town)
			.map(s -> story.history().entity(s.ownerId()).map(Entity::race).orElse("")).filter(r -> !r.isBlank()).orElse(OUTSIDER_RACE));
	}

	/** Those who will miss them, or those who will not, the strongest feelings first. */
	private static List<Integer> liked(ServerPlayer player, boolean friends) {
		return Society.acquaintances(player).entrySet().stream()
			.filter(e -> friends ? e.getValue().rank().compareTo(Regard.Rank.FRIEND) >= 0 : e.getValue().rank() == Regard.Rank.HATED)
			.sorted(Comparator.comparingInt((Map.Entry<Integer, Regard> e) -> -Math.abs(e.getValue().score()))).limit(MOST_FRIENDS).map(Map.Entry::getKey).toList();
	}

	private static List<ItemStack> takeAll(ServerPlayer player) {
		List<ItemStack> all = new ArrayList<>();
		Money.of(player);
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			// Everyone gets a guide of their own.
			if (!stack.isEmpty() && !GuideBook.isGuide(stack)) all.add(stack.copy());
		}
		ItemStack carried = player.containerMenu.getCarried();
		if (!carried.isEmpty()) all.add(carried.copy());
		player.containerMenu.setCarried(ItemStack.EMPTY);
		ItemStack purse = Money.takeAll(player);
		if (!purse.isEmpty()) all.add(purse);
		player.getInventory().clearContent();
		return all;
	}

	/** Whoever comes next knows nobody and can do nothing yet. Animals, the ender chest and marks on the map stay with the player. */
	private static void clear(ServerPlayer player, LivingWorld living) {
		ServerLevel level = living.level();
		StoryData told = StoryData.of(level);
		RumorMarks.forget(player, told.journal(player.getUUID()));
		told.forget(player.getUUID());
		living.armies().forget(player);
		living.bygones().forget(player);
		living.nights().forget(player);
		Wilds.forget(player);
		CursedLands.forget(player);
		living.caravans().forget(player);
		living.forts().forget(player);
		living.intrigues().forget(player);
		OrderData.of(level).forget(player.getUUID());
		Jobs.forget(player);
		Property.forget(level, player.getUUID());
		ScarcityData.of(level).forget(player.getUUID());
		UnderworldData.forget(level, player.getUUID());
		CivicData.forget(level, player);
		Society.forget(level, player);
		Tribes.forget(level, player);
		Standing.begin(player, Map.of());
		PlayerSkills.forget(player);
		Fighting.forget(player);
		Faith.forget(player);
		Creeds.forget(player);
		Affliction.forget(player);
		Necromancers.forget(player);
		EmbarkModule.forget(player);
		GuideBook.forget(player);
		Loot.forget(player);
		Melting.forget(player);
		Alchemy.forget(player);
		HuntersBook.forget(player);
		Runebook.forget(player);
		GuildModule.forget(player);
		Cookery.forget(player);
		Threat.forget(player);
		player.setExperienceLevels(0);
		player.setExperiencePoints(0);
		player.setRespawnPosition(null, false);
		if (player.isAlive() && player.getHealth() > 0) {
			player.stopRiding();
			player.removeAllEffects();
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(20);
			player.clearFire();
		}
	}

	/** The new character stands in the world. Those who were played before them know a kindred soul when they see one. */
	public static void begun(ServerPlayer player, int home) {
		for (LegendData.Past past : LegendData.of(player.level()).pastOf(player.getUUID())) {
			if (!past.died() && past.figure() >= 0) Society.befriend(player, past.figure(), KINDRED, "You remind me of who I was.");
		}
		StoryModule.livingOf(player.level()).ifPresent(living -> living.forts().takeOver(player, home));
		StoryModule.storyOf(player.level()).ifPresent(story -> Property.inherit(player, story));
		int saved = Money.saved(player);
		if (saved > 0) player.sendSystemMessage(Component.literal("The bankers hold " + Coins.words(saved) + " from the one who came before you. It is yours now."));
	}

	/** True if a player rang the bell of a fortress that had nobody to lead it, and leads it from now on. */
	static boolean takeOver(ServerPlayer player, BlockPos bell) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		return living != null && living.story().placeAt(bell.getX(), bell.getZ()).filter(p -> living.forts().takeOver(player, p.site().id())).isPresent();
	}

	// --- What is left of them ----------------------------------------------------------------------------------------

	private static Legend legendOf(LivingWorld living, String name) {
		living.catchUp();
		return Legend.of(living.story().history(), living.since(), name);
	}

	/** "the Dragonslayer", or an empty string. */
	public static String bynameOf(ServerPlayer player) {
		return StoryModule.livingOf(player.level()).map(living -> Legend.of(living.story().history(), living.since(), nameOf(player)).byname()).orElse("");
	}

	/** What a performer in this town sings next. The same number gives the same song until history goes on. */
	public static Ballad ballad(ServerLevel level, StoryLevel story, Site town, long number) {
		return Ballad.of(story.history(), StoryModule.livingOf(level).map(LivingWorld::since).orElse(List.of()), town, number);
	}

	private static void show(ServerPlayer player) { view(player).ifPresent(view -> ServerPlayNetworking.send(player, new LegendPayloads.Show(view))); }

	/** Empty outside of worlds that were made from an export. */
	static Optional<LegendView> view(ServerPlayer player) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		if (living == null) return Optional.empty();
		String name = nameOf(player);
		Legend legend = legendOf(living, name);
		History history = living.story().history();
		Teller teller = new Teller(history);
		List<String> deeds = legend.feats().reversed().stream().limit(DEEDS_SHOWN).flatMap(f -> teller.deedOf(f.event(), name)
			.map(did -> "In the year " + f.event().year() + ", you " + did.replace(" their ", " your ") + ".").stream()).toList();
		List<LegendView.Past> before = LegendData.of(player.level()).pastOf(player.getUUID()).reversed().stream()
			.map(past -> new LegendView.Past(Legend.of(history, living.since(), past.name()).fullName(), fate(history, past))).toList();
		return Optional.of(new LegendView(name, legend.byname(), legend.standing(), deeds, statuesOf(living, name), before, problem(player)));
	}

	private static List<String> statuesOf(LivingWorld living, String name) {
		return living.since().stream().filter(e -> e.isType(Events.STATUE) && name.equals(e.fields().get(Legend.HERO)))
			.map(e -> Names.title(living.story().history().siteName(History.id(e, History.SITE)))).toList();
	}

	private static String fate(History history, LegendData.Past past) {
		HistoricalFigure figure = history.world().figure(past.figure());
		if (figure == null || !figure.isAlive()) return (past.died() || figure == null ? "Died" : "Retired, and died") + " in the year " + (figure == null ? past.year() : figure.deathYear()) + ".";
		return history.homeOf(figure).map(home -> "Lives in " + history.siteName(home.id()) + ".").orElse("Still alive somewhere.");
	}

	/** What this person says about an adventurer they have reason to think of, whether it is the player or someone from before. A different one each day. */
	static Optional<String> gossip(ServerPlayer player, LivingWorld living, HistoricalFigure speaker, int home) {
		History history = living.story().history();
		LegendData data = LegendData.of(player.level());
		if (data.pastOf(player.getUUID()).stream().anyMatch(p -> p.figure() == speaker.id())) {
			return Optional.of(player.getRandom().nextBoolean() ? "I know that look. I had it too, before I came here to rest." : "You carry it the way I used to. Mind your back out there. I did not always.");
		}
		List<String> words = new ArrayList<>();
		Teller teller = new Teller(history);
		String own = nameOf(player);
		Set<String> names = new HashSet<>(Legend.namesIn(living.since()));
		data.past().forEach(p -> names.add(p.name()));
		for (String name : names.stream().sorted().toList()) {
			Legend legend = Legend.of(history, living.since(), name);
			HistoricalFigure hero = Legend.heroNamed(history, name).orElse(null);
			if (hero != null && hero.id() == speaker.id()) continue;
			if (hero != null) {
				boolean friend = hero.relationships().stream().anyMatch(r -> r.figureId() == speaker.id() && r.type().equals("friend"));
				boolean foe = hero.relationships().stream().anyMatch(r -> r.figureId() == speaker.id() && r.type().equals("grudge"));
				if (friend) words.add(hero.isAlive() ? legend.fullName() + " is a friend of mine. You would like them." : legend.fullName() + " was my friend. I still set out a cup for them.");
				if (foe) words.add("Do not speak to me of " + name + ". I have not forgiven them" + (hero.isAlive() ? "." : ", and I never will."));
			}
			Feat feat = legend.greatestFor(home).filter(f -> legend.credit().getOrDefault(home, 0) > 0).or(() -> legend.byname().isEmpty() ? Optional.empty() : legend.greatest()).orElse(null);
			String did = feat == null ? null : teller.deedOf(feat.event(), name).orElse(null);
			if (did == null || feat.townId() != home && legend.renown() < 15 && legend.infamy() < 15) continue;
			if (name.equals(own)) words.add(feat.dark() ? "I know who you are. You are the one who " + did + "." : "You are " + legend.fullName() + ", who " + did + "! Wait until I tell the others.");
			else words.add("Have you heard of " + legend.fullName() + ", who " + did + "? " + (feat.dark() ? "May they never come back." : hero == null || hero.isAlive() ? "They say it is all true." : "There will not be another like them."));
		}
		if (words.isEmpty()) return Optional.empty();
		long day = Society.day(player.level()) + speaker.id();
		// On every other day they talk of something else.
		return day % 2 != 0 ? Optional.empty() : Optional.of(Names.sentences(words.get((int) Math.floorMod(day / 2, (long) words.size()))));
	}

	/** True if this is a character the player had before, who still has their things. */
	static boolean keepsThingsFor(ServerPlayer player, int figure) { return keeper(player, figure).isPresent(); }

	private static Optional<LegendData.Past> keeper(ServerPlayer player, int figure) {
		return LegendData.of(player.level()).pastOf(player.getUUID()).stream().filter(p -> p.figure() == figure && figure >= 0 && !p.kept().isEmpty()).findFirst();
	}

	/** Hands all of it over. */
	static String handOver(ServerPlayer player, int figure) {
		LegendData.Past past = keeper(player, figure).orElse(null);
		if (past == null) return "I have nothing left to give you.";
		LegendData.of(player.level()).change(past, past.emptied());
		for (ItemStack stack : past.kept()) {
			ItemStack given = stack.copy();
			if (!player.addItem(given)) player.spawnAtLocation(player.level(), given);
		}
		return "I kept all of it, and I do not know why. Now I do. Take good care of it, and it will take care of you.";
	}
}
