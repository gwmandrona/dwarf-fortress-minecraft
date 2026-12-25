package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;

/** Health bars and powers of the monsters history has named. */
public final class Megabeasts {
	private static final int CHECK_TICKS = 10;
	private static final int BITE_TICKS = 30;
	private static final double BITE_RANGE = 3;
	private static final double BAR_RANGE = 40;
	private static final int EXPERIENCE = 300;

	/** The race a beast was spawned with, because its body does not tell. */
	private static final AttachmentType<String> RACE =
		AttachmentRegistry.createPersistent(CreatureData.id("beast_race"), Codec.STRING);

	private record Boss(BeastKind kind, ServerBossEvent bar) {
	}

	private static final Map<Mob, Boss> LOADED = new WeakHashMap<>();
	/** Forgotten beasts, titans and demons from a time when they all had the body of a ravager. */
	private static final List<Mob> OUTDATED = new ArrayList<>();

	private Megabeasts() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && LOADED.remove(mob) instanceof Boss boss) {
				boss.bar().removeAllPlayers();
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			// Not while the chunk that they are in still loads.
			for (Mob old : List.copyOf(OUTDATED)) {
				if (old.level() == level) {
					OUTDATED.remove(old);
					renew(level, old);
				}
			}
			if (level.getGameTime() % CHECK_TICKS == 0) {
				for (Map.Entry<Mob, Boss> entry : List.copyOf(LOADED.entrySet())) {
					if (entry.getKey().level() == level && entry.getKey().isAlive()) {
						update(level, entry.getKey(), entry.getValue());
					}
				}
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
			Boss boss = victim instanceof Mob mob ? LOADED.get(mob) : null;
			if (boss == null) {
				return true;
			}
			if (source.is(DamageTypeTags.IS_FIRE) && boss.kind().has(BeastKind.Power.FIREPROOF)) {
				return false;
			}
			if (source.is(DamageTypeTags.IS_PROJECTILE) && boss.kind().has(BeastKind.Power.ARROWPROOF)) {
				if (source.getEntity() instanceof ServerPlayer archer) {
					archer.sendOverlayMessage(Component.literal("It glances off."));
				}
				return false;
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob mob && LOADED.remove(mob) instanceof Boss boss) {
				boss.bar().removeAllPlayers();
				if (source.getEntity() instanceof ServerPlayer && mob.level() instanceof ServerLevel level) {
					ExperienceOrb.award(level, mob.position(), EXPERIENCE);
				}
			}
		});
	}

	/** Remembers the race. Call it before the beast enters the level. */
	static void setRace(Mob mob, String race) {
		mob.setAttached(RACE, race);
	}

	/** Called when a beast loads. Nameless beasts are left as they are. */
	static void load(PathfinderMob mob) {
		int figureId = NamedCreatures.figureId(mob);
		if (figureId < 0) {
			if (mob instanceof Behemoth) {
				// A command made it. It still deserves to be seen for what it is.
				LOADED.put(mob, new Boss(BeastKind.of("FORGOTTEN_BEAST"), barOf(mob, mob.getName().getString())));
			}
			return;
		}
		String race = mob.getAttached(RACE);
		DfWorld world = ExportedWorld.of((ServerLevel) mob.level()).world();
		HistoricalFigure figure = world.figure(figureId);
		if (race == null) {
			// Spawned by an older version of the mod.
			race = figure == null ? "" : figure.race();
		}
		if (figure != null && Forms.isUnique(race)) {
			if (!(mob instanceof Behemoth behemoth)) {
				OUTDATED.add(mob);
				return;
			}
			// What people say follows from history, and it may have been described only now.
			Form form = Forms.of(world, race, figureId, figure.spheres());
			if (!form.equals(behemoth.form())) {
				behemoth.setForm(form);
			}
		}
		BeastKind kind = BeastKind.of(race);
		// A werebeast is not in the shape it was born in.
		String known = figure != null && figure.race().equalsIgnoreCase(race) ? Names.race(figure) : kind.title();
		String title = known.isEmpty() ? "" : ", the " + known;
		LOADED.put(mob, new Boss(kind, barOf(mob, mob.getName().getString() + title)));
		if (kind.has(BeastKind.Power.FIRE_BREATH)) {
			((MobAccessor) mob).dfworlds$goals().addGoal(1, BreathGoal.ofFire(mob));
		}
	}

	private static ServerBossEvent barOf(Mob mob, String name) {
		return new ServerBossEvent(mob.getUUID(), Component.literal(name), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
	}

	/** Gives an old beast the body that is its own. It keeps its wounds and whatever story it is part of. */
	private static void renew(ServerLevel level, Mob old) {
		HistoricalFigure figure = ExportedWorld.of(level).world().figure(NamedCreatures.figureId(old));
		if (old.isRemoved() || !old.isAlive() || figure == null) {
			return;
		}
		float share = old.getHealth() / old.getMaxHealth();
		Mob beast = NamedCreatures.spawn(level, old.blockPosition(), figure);
		if (beast == null) {
			return;
		}
		beast.snapTo(old.position(), old.getYRot(), old.getXRot());
		beast.setHealth(share * beast.getMaxHealth());
		old.entityTags().forEach(beast::addTag);
		old.discard();
	}

	/** True if this player sees the beast's health bar. */
	public static boolean showsBar(Mob mob, ServerPlayer player) {
		Boss boss = LOADED.get(mob);
		return boss != null && boss.bar().getPlayers().contains(player);
	}

	private static void update(ServerLevel level, Mob beast, Boss boss) {
		ServerBossEvent bar = boss.bar();
		bar.setProgress(Math.clamp(beast.getHealth() / beast.getMaxHealth(), 0F, 1F));
		for (ServerPlayer player : List.copyOf(bar.getPlayers())) {
			if (player.level() != level || !player.isAlive() || player.distanceTo(beast) > BAR_RANGE) {
				bar.removePlayer(player);
			}
		}
		for (ServerPlayer player : level.players()) {
			// A beast that has not been seen yet should stay a surprise.
			if (player.isAlive() && !bar.getPlayers().contains(player) && player.distanceTo(beast) <= BAR_RANGE && beast.hasLineOfSight(player)) {
				bar.addPlayer(player);
				if (beast instanceof Behemoth behemoth) {
					behemoth.showTo(player);
				}
			}
		}
		if (boss.kind().has(BeastKind.Power.MANY_HEADS) && level.getGameTime() % BITE_TICKS == 0) {
			biteAll(level, beast);
		}
	}

	private static void biteAll(ServerLevel level, Mob beast) {
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(BITE_RANGE),
				other -> other != beast.getTarget() && isPrey(beast, other) && beast.hasLineOfSight(other))) {
			beast.doHurtTarget(level, victim);
		}
	}

	/** Whom a beast harms on purpose. */
	static boolean isPrey(Mob beast, LivingEntity other) {
		return other != beast && other.isAlive() && beast.canAttack(other)
			&& (other == beast.getTarget() || other instanceof ServerPlayer || MobRoles.areEnemies(beast, other));
	}
}
