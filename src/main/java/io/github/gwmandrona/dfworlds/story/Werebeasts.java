package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.curse.Moon;
import io.github.gwmandrona.dfworlds.curse.WereKind;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * The night of the full moon. Townspeople under the curse turn into beasts, others come in from the wilds, and at dawn
 * they are gone. Whoever survives a bite can be next.
 */
final class Werebeasts {
	/** Late enough that the moon is up, and early enough that people are still in the streets. */
	private static final int RISE = Moon.DUSK + 500;
	private static final int MOST_AT_ONCE = 3, MOST_BITTEN = 2;
	private static final double IN_TOWN = 0.7, OUTDOORS = 0.4;
	private static final double BITE_CURSES_PLAYER = 0.2, BITE_CURSES_OTHERS = 0.35;
	private static final int NEAREST = 36, FARTHEST = 52;

	private final LivingWorld living;
	private final ServerLevel level;
	private final LivingData bodies;
	private final CurseData data;

	Werebeasts(LivingWorld living, ServerLevel level, LivingData bodies, CurseData data) {
		this.living = living;
		this.level = level;
		this.bodies = bodies;
		this.data = data;
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (taken > 0 && !blocked && victim.isAlive() && victim.level() instanceof ServerLevel level && source.getEntity() instanceof Mob beast
					&& beast.entityTags().contains(Curses.WERE_TAG)) {
				StoryModule.livingOf(level).ifPresent(living -> living.werebeasts().bitten(victim, Affliction.kindOf(beast)));
			}
		});
		// Nobody tames a werewolf with a bone.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			entity.entityTags().contains(Curses.WERE_TAG) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/** Call once a second. */
	void tick() {
		long clock = level.getDefaultClockTime();
		boolean full = level.getGameRules().get(HistoryRules.WEREBEASTS) && Moon.isFullNow(clock);
		if (!full) {
			dawn();
		} else if (Math.floorMod(clock, (long) Moon.DAY) >= RISE && !level.players().isEmpty() && data.markMoon(Moon.day(clock))) {
			rise();
		}
	}

	// --- Dusk --------------------------------------------------------------------------------------------------------

	private void rise() {
		Strength strength = level.getGameRules().get(WorldSettings.WEREBEAST_STRENGTH);
		// Then those who are cursed are spared as well.
		if (level.getRandom().nextDouble() >= strength.rate()) return;
		List<Integer> towns = new ArrayList<>();
		for (ServerPlayer player : level.players()) {
			StoryLevel.PlacedSite town = living.story().placeAt(player.getBlockX(), player.getBlockZ())
				.filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(p.site())).orElse(null);
			if (town != null && towns.contains(town.site().id())) continue;
			if (town != null) towns.add(town.site().id());
			boolean struck = town != null && transform(town);
			// An army is trouble enough.
			if (!struck && !living.raids().isUnderWay() && !player.isSpectator() && level.getRandom().nextDouble() < Math.max(1, strength.rate()) * (town != null ? IN_TOWN : OUTDOORS)) come(player, town);
		}
	}

	/** Turns everyone in this town who is under the curse. False if nobody is. */
	private boolean transform(StoryLevel.PlacedSite town) {
		List<Villager> cursed = level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && !v.isBaby() && Inhabitants.homeId(v) == town.site().id()
			&& !Companions.isTravelling(v) && curseOf(Inhabitants.figureId(v)).isPresent()).stream().<Villager>map(v -> v).limit(MOST_AT_ONCE).toList();
		cursed.forEach(v -> transform(v, curseOf(Inhabitants.figureId(v)).orElseThrow()));
		return !cursed.isEmpty();
	}

	/** What someone turns into, if anything. */
	Optional<WereKind> curseOf(int id) {
		HistoricalFigure figure = living.story().world().figure(id);
		if (figure == null) return Optional.empty();
		return Curses.isWerebeast(figure) ? Optional.of(WereKind.of(living.story().world(), figure)) : Optional.ofNullable(data.bitten().get(id));
	}

	Mob transform(Mob person, WereKind kind) {
		HistoricalFigure figure = living.story().world().figure(Inhabitants.figureId(person));
		int home = Inhabitants.homeId(person);
		BlockPos pos = person.blockPosition();
		Mob beast = NamedCreatures.spawnWerebeast(level, pos, figure, kind);
		if (beast == null) return null;
		if (home >= 0) beast.addTag(Inhabitants.HOME_TAG + home);
		person.discard();
		smoke(beast);
		howl(beast, Names.title(figure.name()) + " screams, and turns into a " + kind.title() + "! Not even " + Names.title(figure.name()) + " knew.");
		return beast;
	}

	/** One comes in from the dark. History's own go first, if one of them is on the prowl. */
	private void come(ServerPlayer player, StoryLevel.PlacedSite town) {
		BlockPos from = null;
		for (int tries = 0; tries < 12 && from == null; tries++) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2, far = level.getRandom().nextIntBetweenInclusive(NEAREST, FARTHEST);
			int x = player.getBlockX() + (int) (Math.cos(angle) * far), z = player.getBlockZ() + (int) (Math.sin(angle) * far);
			if (level.isLoaded(new BlockPos(x, player.getBlockY(), z))) from = SafeGround.near(level, living.story().ground(), x, z, 4).orElse(null);
		}
		if (from == null) return;
		HistoricalFigure known = wanderer();
		WereKind kind = known == null ? WereKind.values()[level.getRandom().nextInt(WereKind.values().length)] : WereKind.of(living.story().world(), known);
		Mob beast = NamedCreatures.spawnWerebeast(level, from, known, kind);
		if (beast == null) return;
		March.sendTo(beast, town == null ? player.blockPosition() : living.story().plotsOf(town.site().id()).stream().map(p -> p.at(0, 1, p.plot().depth() / 2 + 2))
			.min((a, b) -> Double.compare(a.distSqr(player.blockPosition()), b.distSqr(player.blockPosition()))).orElse(player.blockPosition()));
		String who = known == null ? "a " + kind.title() : Names.title(known.name()) + ", the " + kind.title();
		howl(beast, "The moon is full, and something howls. It is " + who + ".");
	}

	/** A werebeast from the world's history who has no body here. */
	private HistoricalFigure wanderer() {
		StoryData told = StoryData.of(level);
		List<HistoricalFigure> found = living.story().world().figures().stream().filter(f -> f.isAlive() && !f.deity() && Curses.isWerebeast(f) && !told.isGone(f.id())
			&& bodies.bodyOf(f.id()) < 0 && !Companions.isCompanion(level, f.id())).toList();
		return found.isEmpty() ? null : found.get(level.getRandom().nextInt(found.size()));
	}

	private void howl(Mob beast, String line) {
		String metal = Affliction.kindOf(beast).weakness().word();
		level.players().stream().filter(p -> p.distanceTo(beast) < 96).forEach(p -> {
			level.playSound(null, p.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.8F, 1.5F);
			p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.RED));
			p.sendSystemMessage(Component.literal("They say that its kind cannot stand the touch of " + metal + ". Do not let it bite you.").withStyle(ChatFormatting.GRAY));
		});
	}

	// --- Bites -------------------------------------------------------------------------------------------------------

	private void bitten(LivingEntity victim, WereKind kind) {
		if (victim instanceof ServerPlayer player) {
			if (level.getRandom().nextDouble() < BITE_CURSES_PLAYER) Affliction.bite(player, kind);
			return;
		}
		int id = Inhabitants.figureId(victim);
		HistoricalFigure figure = living.story().world().figure(id);
		if (!(victim instanceof Villager person) || figure == null || person.isBaby() || Curses.isMask(figure) || Companions.isTravelling(person)
			|| living.story().residents().isLeader(figure) || curseOf(id).isPresent() || level.getRandom().nextDouble() >= BITE_CURSES_OTHERS) return;
		int home = Inhabitants.homeId(person);
		Map<Integer, WereKind> all = data.bitten();
		long here = living.story().history().livingAt(home).stream().filter(f -> all.containsKey(f.id()) && !StoryData.of(level).isGone(f.id())).count();
		if (home >= 0 && here < MOST_BITTEN) data.bite(id, kind);
	}

	// --- Dawn --------------------------------------------------------------------------------------------------------

	/** Also finds those who were in chunks that nobody had loaded at dawn. */
	void dawn() {
		for (Mob beast : List.copyOf(level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.isAlive() && m.entityTags().contains(Curses.WERE_TAG)))) {
			HistoricalFigure figure = living.story().world().figure(Inhabitants.figureId(beast));
			StoryLevel.PlacedSite home = living.story().place(Inhabitants.homeId(beast)).orElse(null);
			BlockPos pos = beast.blockPosition();
			smoke(beast);
			beast.discard();
			// Someone who has no home any more goes their own way.
			if (figure == null || home == null || living.story().plotsOf(home.site().id()).isEmpty()) continue;
			Inhabitants.embody(level, living.story(), home, figure, figure.id());
			String name = Names.title(figure.name());
			level.players().stream().filter(p -> p.blockPosition().distSqr(pos) < 64 * 64).forEach(p ->
				p.sendSystemMessage(Component.literal("The sun rises. " + name + " wakes up at home, and remembers nothing.").withStyle(ChatFormatting.GRAY)));
		}
	}

	private void smoke(Mob mob) {
		level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.8, mob.getZ(), 25, 0.5, 0.6, 0.5, 0.03);
	}
}
