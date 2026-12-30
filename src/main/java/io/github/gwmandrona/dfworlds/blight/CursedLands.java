package io.github.gwmandrona.dfworlds.blight;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.underworld.Demons;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What evil lands do to those who are in them: foul rain, clouds that make husks, and dead that get up again. Each land has its
 * own curse, see {@link Blights}, and its own times for it, see {@link Forecast}. This finds out what goes on where, warns
 * players and sends the clouds on their way. {@link Exposed} and {@link Restless} do the harm.
 */
public final class CursedLands {
	private static final int SECOND = 20;
	/** Blocks from a player to where a cloud gathers, and that it moves in a tick. A player walks three times as fast. */
	private static final int FAR = 60;
	private static final double PACE = 0.07;
	private static final float RADIUS = 13;
	/** How far a cloud creeps, how close another one may be, and how far away it is still seen. */
	private static final int REACH = 170, APART = 90, IN_SIGHT = 160;
	/** Blocks upwards in which a roof is looked for. */
	private static final int ROOF = 64;

	/** The regions whose curse a player knows. */
	private static final AttachmentType<List<Integer>> KNOWN = AttachmentRegistry.create(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "cursed_lands_known"),
		builder -> builder.persistent(Codec.INT.listOf()).copyOnDeath());

	/** What a player has seen of the spell that is on. */
	private static final class Watch {
		long warned = Long.MIN_VALUE, seen = Long.MIN_VALUE;
		Forecast.Spell spell;
		/** Where it was, for when the player has left. */
		Blight blight;
		SkyPayload sent = SkyPayload.CLEAR;
	}

	private static final class Skies {
		final Blights blights;
		final List<Murk> murks = new ArrayList<>();
		final Map<ServerPlayer, Watch> watches = new WeakHashMap<>();
		/** Spells that were called with the command, by region. */
		final Map<Integer, Forecast.Spell> called = new HashMap<>();
		int next;

		Skies(Blights blights) { this.blights = blights; }
	}

	private static final Map<ServerLevel, Skies> SKIES = new HashMap<>();

	/** A puff of a cloud. Only the players' own games make them. */
	public static final SimpleParticleType PUFF = Registry.register(BuiltInRegistries.PARTICLE_TYPE, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "murk"), FabricParticleTypes.simple(true));

	private CursedLands() {
	}

	/** Has to come before anything asks for an item. */
	public static void initItems() { Growths.init(); }

	public static void init() {
		SkyPayload.register();
		Restless.init();
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % SECOND == 0 && !level.players().isEmpty()) tick(level);
		});
		// Whoever dies in the rain or leaves through a portal must not take it along.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof ServerPlayer player)) return;
			SKIES.values().forEach(skies -> skies.watches.remove(player));
			if (player.connection != null && ServerPlayNetworking.canSend(player, SkyPayload.TYPE)) ServerPlayNetworking.send(player, SkyPayload.CLEAR);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SKIES.clear());
	}

	private static Skies skiesOf(ServerLevel level) {
		Skies known = SKIES.get(level);
		if (known != null || !CreatureModule.isDfLevel(level)) return known;
		return ExportTerrain.of(level).map(export -> {
			Skies skies = new Skies(new Blights(export.world()));
			SKIES.put(level, skies);
			return skies;
		}).orElse(null);
	}

	static boolean isOn(ServerLevel level) { return level.getGameRules().get(WorldSettings.CURSED_LANDS); }

	static Strength strength(ServerLevel level) { return level.getGameRules().get(WorldSettings.CURSED_LAND_STRENGTH); }

	// --- What goes on where --------------------------------------------------------------------------------------------

	/** The curse on the land here. Empty where the land is not evil, and everywhere if this is turned off. */
	public static Optional<Blight> at(ServerLevel level, int x, int z) {
		if (!isOn(level)) return Optional.empty();
		Skies skies = skiesOf(level);
		return skies == null ? Optional.empty() : at(level, skies, Landscape.tileAt(level, x, z));
	}

	/** The curse on a tile. */
	static Optional<Blight> at(ServerLevel level, Coord tile) {
		Skies skies = isOn(level) ? skiesOf(level) : null;
		return skies == null ? Optional.empty() : at(level, skies, tile);
	}

	private static Optional<Blight> at(ServerLevel level, Skies skies, Coord tile) {
		WorldTile land = StoryModule.storyOf(level).map(story -> story.world().tile(tile.x(), tile.y())).orElse(null);
		if (land == null || !land.isEvil()) return Optional.empty();
		Optional<Blight> blight = skies.blights.of(tile);
		// Where evil has spread, whoever feeds it adds something of their own.
		return StoryModule.feederOf(level, tile).map(feeder -> blight.map(b -> Demons.isDemon(feeder.race()) ? b.withCinders() : b.withRestlessDead())).orElse(blight);
	}

	static Optional<Region> regionOf(ServerLevel level, Coord tile) { return Optional.ofNullable(skiesOf(level)).flatMap(skies -> skies.blights.regionOf(tile)); }

	/** The spell that is on or comes next. */
	static Optional<Forecast.Spell> next(ServerLevel level, Blight blight) {
		Forecast.Spell called = called(level, blight);
		return called != null ? Optional.of(called) : Forecast.next(blight, level.getGameTime(), strength(level));
	}

	private static Forecast.Spell called(ServerLevel level, Blight blight) {
		Forecast.Spell called = SKIES.get(level).called.get(blight.region());
		return called == null || called.end() <= level.getGameTime() ? null : called;
	}

	/** The spell that is on, or announces itself. */
	private static Forecast.Spell now(ServerLevel level, Blight blight) {
		return next(level, blight).filter(spell -> level.getGameTime() >= spell.start() - Forecast.WARNING).orElse(null);
	}

	/** True where it rains something foul or clouds creep about, or will in a moment. People who know the land stay inside then, or wait. */
	public static boolean isUnsafe(ServerLevel level, int x, int z) {
		return at(level, x, z).map(blight -> now(level, blight)).filter(spell -> spell.kind() != Blight.Kind.RISING).isPresent();
	}

	/** True while the dead are up here. */
	static boolean isRising(ServerLevel level, int x, int z) {
		return at(level, x, z).filter(Blight::restless).map(blight -> now(level, blight)).filter(spell -> spell.kind() == Blight.Kind.RISING && spell.isOn(level.getGameTime())).isPresent();
	}

	/** What a player should know at once about what is on their skin, and how long the dead are fooled. */
	public static List<HudView.Condition> conditions(ServerPlayer player) {
		List<HudView.Condition> all = new ArrayList<>();
		Exposed.condition(player).ifPresent(all::add);
		long left = Growths.passesFor(player);
		if (left > 0) all.add(new HudView.Condition("Smell of the dead", left > 1200 ? "They leave you alone for " + (left + 1199) / 1200 + " minutes" : "They leave you alone for less than a minute", HudView.Mood.GOOD));
		return all;
	}

	/** In a few words for the screen, or an empty string. */
	public static String brief(ServerPlayer player) { return at(player.level(), player.getBlockX(), player.getBlockZ()).map(Blight::brief).orElse(""); }

	/** The cloud that someone stands in, if any. */
	static Optional<Murk> murkOn(ServerLevel level, LivingEntity someone) {
		Skies skies = SKIES.get(level);
		if (skies == null || skies.murks.isEmpty()) return Optional.empty();
		return skies.murks.stream().filter(murk -> murk.covers(someone.getX(), someone.getZ(), level.getGameTime())).findFirst()
			.filter(murk -> someone.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, someone.getBlockX(), someone.getBlockZ()) + Murk.HEIGHT && !hasRoof(level, someone.blockPosition().above()));
	}

	/** True where rain falls. The light would tell too, but only some time after a roof is built. */
	static boolean isOpen(ServerLevel level, BlockPos head) { return level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ()) <= head.getY(); }

	/** True with something solid overhead. Leaves keep the rain off, but no cloud. */
	public static boolean hasRoof(ServerLevel level, BlockPos head) {
		if (isOpen(level, head)) return false;
		BlockPos.MutableBlockPos pos = head.mutable();
		int top = Math.min(level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ()), head.getY() + ROOF);
		if (top == head.getY() + ROOF) return true;
		for (int y = head.getY() + 1; y <= top; y++) {
			BlockState state = level.getBlockState(pos.setY(y));
			if (!state.is(BlockTags.LEAVES) && !state.getCollisionShape(level, pos).isEmpty()) return true;
		}
		return false;
	}

	// --- Players ---------------------------------------------------------------------------------------------------------

	private static void tick(ServerLevel level) {
		Skies skies = skiesOf(level);
		if (skies == null) return;
		long now = level.getGameTime();
		skies.murks.removeIf(murk -> murk.dies() <= now || !isOn(level));
		for (int i = 0; i < skies.murks.size(); i++) {
			Murk murk = skies.murks.get(i);
			// It cannot live outside of evil land.
			if (murk.dies() > now + 100 && at(level, (int) murk.x(now), (int) murk.z(now)).isEmpty()) skies.murks.set(i, murk.until(now + 100));
		}
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator()) continue;
			Watch watch = skies.watches.computeIfAbsent(player, p -> new Watch());
			Blight blight = at(level, player.getBlockX(), player.getBlockZ()).orElse(null);
			Forecast.Spell spell = blight == null ? null : now(level, blight);
			if (blight != null && player.isAlive()) meet(player, blight);
			follow(level, skies, player, watch, blight, spell);
			boolean raining = spell != null && spell.isOn(now) && spell.kind() == Blight.Kind.RAIN;
			Exposed.tick(player, blight, raining ? blight.rain() : null);
			show(level, skies, player, watch, raining ? blight.rain().color() : SkyPayload.DRY);
		}
		if (now % (2 * SECOND) == 0) skies.murks.forEach(murk -> Exposed.creatures(level, murk, at(level, (int) murk.x(now), (int) murk.z(now)).orElse(null)));
	}

	/** The first time in a cursed land, a player is told what it is. */
	private static void meet(ServerPlayer player, Blight blight) {
		List<Integer> known = player.getAttachedOrElse(KNOWN, List.of());
		if (known.contains(blight.region())) return;
		List<Integer> all = new ArrayList<>(known);
		all.add(blight.region());
		player.setAttached(KNOWN, List.copyOf(all));
		String name = regionOf(player.level(), Landscape.tileAt(player.level(), player.getBlockX(), player.getBlockZ())).map(region -> Names.title(region.name())).orElse("this land");
		say(player, "A curse lies on " + name + ". " + String.join(" ", blight.describe()), ChatFormatting.GOLD);
		say(player, blight.advice(), ChatFormatting.GRAY);
	}

	/** Forgets what this player knows, for the next character. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(KNOWN);
		Exposed.clean(player);
	}

	private static void follow(ServerLevel level, Skies skies, ServerPlayer player, Watch watch, Blight blight, Forecast.Spell spell) {
		long now = level.getGameTime();
		if (watch.spell != null && now >= watch.spell.end()) {
			if (blight != null && blight.region() == watch.spell.region()) end(level, player, watch.blight, watch.spell);
			watch.spell = null;
		}
		if (spell == null) return;
		if (watch.warned != spell.start()) {
			watch.warned = spell.start();
			if (!spell.isOn(now)) warn(level, player, blight, spell);
		}
		if (!spell.isOn(now)) return;
		if (watch.seen != spell.start()) {
			watch.seen = spell.start();
			watch.spell = spell;
			watch.blight = blight;
			begin(player, blight, spell);
		}
		if (spell.kind() == Blight.Kind.CLOUD && spell.end() - now > 600) gather(level, skies, player, blight, spell);
		if (spell.kind() == Blight.Kind.RISING) Restless.stir(player);
	}

	private static void warn(ServerLevel level, ServerPlayer player, Blight blight, Forecast.Spell spell) {
		say(player, switch (spell.kind()) {
			case RAIN -> "The clouds turn the wrong color. It is about to rain " + blight.rain().name() + ". Find a roof!";
			case CLOUD -> "The wind dies, and there is a smell of rot. " + blight.cloud().title() + " gathers in the " + side(spell.wind()) + ".";
			case RISING -> "The ground trembles under your feet. Something down there is waking up.";
		}, ChatFormatting.RED);
		sound(level, player, spell.kind() == Blight.Kind.RISING ? 0.6F : 0.8F);
	}

	private static void begin(ServerPlayer player, Blight blight, Forecast.Spell spell) {
		String line = switch (spell.kind()) {
			case RAIN -> "It rains " + blight.rain().name() + ".";
			case CLOUD -> blight.cloud().title() + " creeps closer from the " + side(spell.wind()) + ".";
			case RISING -> "Hands claw their way out of the soil. The dead are up!";
		};
		player.sendOverlayMessage(Component.literal(line).withStyle(ChatFormatting.RED));
	}

	private static void end(ServerLevel level, ServerPlayer player, Blight blight, Forecast.Spell spell) {
		int grown = Growths.sprout(level, player);
		say(player, switch (spell.kind()) {
			case RAIN -> "The rain stops.";
			case CLOUD -> "The air clears.";
			case RISING -> "The dead lie down again.";
		} + (grown > 0 ? " Sliver barbs push through the soil around you." : ""), ChatFormatting.GRAY);
	}

	private static String side(double angle) { return io.github.gwmandrona.dfworlds.story.Compass.toward((int) (Math.cos(angle) * 100), (int) (Math.sin(angle) * 100)); }

	private static void sound(ServerLevel level, ServerPlayer player, float pitch) {
		level.playSound(null, player.getX(), player.getY() + 6, player.getZ(), SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), SoundSource.WEATHER, 1.5F, pitch);
	}

	static void say(ServerPlayer player, String line, ChatFormatting color) { player.sendSystemMessage(Component.literal(line).withStyle(color)); }

	/** Has a cloud gather in the wind of this player, unless there is one around already. It passes close by them, if they stay. */
	private static void gather(ServerLevel level, Skies skies, ServerPlayer player, Blight blight, Forecast.Spell spell) {
		long now = level.getGameTime();
		if (skies.murks.stream().anyMatch(murk -> Math.hypot(murk.x(now) - player.getX(), murk.z(now) - player.getZ()) < APART)) return;
		for (int distance = FAR; distance >= FAR / 2; distance -= 10) {
			double x = player.getX() + Math.cos(spell.wind()) * distance, z = player.getZ() + Math.sin(spell.wind()) * distance;
			if (at(level, (int) x, (int) z).isEmpty()) continue;
			double heading = spell.wind() + Math.PI + (level.getRandom().nextDouble() - 0.5) * 0.25;
			skies.murks.add(new Murk(skies.next++, blight.cloud().color(), RADIUS, x, z, Math.cos(heading) * PACE, Math.sin(heading) * PACE, now, now + (long) (REACH / PACE)));
			return;
		}
	}

	private static void show(ServerLevel level, Skies skies, ServerPlayer player, Watch watch, int rain) {
		long now = level.getGameTime();
		SkyPayload sky = new SkyPayload(rain, skies.murks.stream().filter(murk -> Math.hypot(murk.x(now) - player.getX(), murk.z(now) - player.getZ()) < IN_SIGHT).toList());
		if (sky.equals(watch.sent) || !ServerPlayNetworking.canSend(player, SkyPayload.TYPE)) return;
		watch.sent = sky;
		ServerPlayNetworking.send(player, sky);
	}

	// --- For the command and for tests -----------------------------------------------------------------------------------

	/**
	 * Has something happen at once in the land where this player is.
	 *
	 * @param kind null to end what goes on
	 * @return a problem to tell the player, or null
	 */
	public static String call(ServerPlayer player, Blight.Kind kind, int warning) {
		ServerLevel level = player.level();
		Blight blight = at(level, player.getBlockX(), player.getBlockZ()).orElse(null);
		if (blight == null) return isOn(level) ? "This land is not cursed. Go to an evil land, or try /df wild evil." : "Cursed lands are turned off in the settings.";
		if (kind != null && !blight.kinds().contains(kind)) return "That never happens in this land. " + String.join(" ", blight.describe());
		long now = level.getGameTime();
		Skies skies = skiesOf(level);
		if (kind == null) {
			skies.called.remove(blight.region());
			skies.murks.clear();
			skies.watches.values().forEach(watch -> watch.spell = null);
			return null;
		}
		skies.called.put(blight.region(), new Forecast.Spell(blight.region(), kind, now + warning, now + warning + 3000, level.getRandom().nextDouble() * Math.PI * 2));
		return null;
	}

	/** Ends all that goes on, and forgets who saw it. */
	static void calm(ServerLevel level) { SKIES.remove(level); }

	static List<Murk> murks(ServerLevel level) {
		Skies skies = skiesOf(level);
		return skies == null ? List.of() : List.copyOf(skies.murks);
	}

	/** Puts a cloud somewhere that does not move for a while. */
	static void place(ServerLevel level, BlockPos at, int color) {
		long now = level.getGameTime();
		Skies skies = skiesOf(level);
		skies.murks.add(new Murk(skies.next++, color, RADIUS, at.getX() + 0.5, at.getZ() + 0.5, 0, 0, now - 80, now + 6000));
	}
}
