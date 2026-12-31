package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.Secret;
import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What is in an alembic: what it is boiled with, up to four substances in the order they went in, the fire, and what came out. */
final class AlembicBlockEntity extends BlockEntity {
	static final double REACH = 8;
	private static final double BLAST = 3.5;
	/** Nobody dies of a bad mixture alone. */
	private static final float LEFT_ALIVE = 4, SCALD = 5;
	/** A mixture that cannot settle blows up after this much of the work. */
	private static final int TREMBLES = Fire.WORK / 3;
	private static final int SHOW_TICKS = 2;

	private ItemStack base = ItemStack.EMPTY, made = ItemStack.EMPTY;
	private final List<ItemStack> parts = new ArrayList<>();
	/** Null as long as nothing was boiled of what is in it now. */
	private Fire fire;
	private boolean lit;
	private UUID alchemist;
	/** The bonus of whoever lit it, and how close they are to a legend. */
	private double bonus, share;
	private String word = "";
	private final Set<ServerPlayer> watchers = new HashSet<>();

	AlembicBlockEntity(BlockPos pos, BlockState state) { super(Alchemy.ALEMBIC_ENTITY, pos, state); }

	ItemStack base() { return base; }
	ItemStack made() { return made; }
	List<ItemStack> parts() { return parts; }
	Fire fire() { return fire; }
	boolean isLit() { return lit; }
	double share() { return share; }
	String word() { return word; }

	List<Substance> substances() { return parts.stream().map(Alchemy::substanceOf).toList(); }

	void watch(ServerPlayer player) { watchers.add(player); }
	void leave(ServerPlayer player) { watchers.remove(player); }

	void say(String words) {
		word = words;
		changed();
	}

	private void changed() {
		setChanged();
		if (level instanceof ServerLevel) show();
	}

	private void show() {
		watchers.removeIf(player -> player.hasDisconnected() || player.isRemoved() || !Workbench.isNear(player, this));
		watchers.forEach(player -> Workbench.show(player, this));
	}

	/** Puts one of these in. @return why not, or null */
	String put(ItemStack stack) {
		if (lit) return "Not while it boils.";
		Form form = stack.isEmpty() ? null : Form.of(Alchemy.nameOf(stack));
		Substance substance = Alchemy.substanceOf(stack);
		if (form == null && substance == null) return "There is nothing in this that an alchemist could use.";
		if (form != null) {
			if (!base.isEmpty()) return "Take out the " + base.getHoverName().getString() + " first.";
			base = stack.split(1);
		} else {
			if (parts.size() >= Rules.MOST) return "Four are the most that fit.";
			if (substances().contains(substance)) return "One of each is enough.";
			parts.add(stack.split(1));
		}
		fire = null;
		say("");
		return null;
	}

	/** @param at the place of a substance, or {@link Rules#MOST} for what it is boiled with */
	ItemStack takeOut(int at) {
		if (lit) return ItemStack.EMPTY;
		ItemStack out = ItemStack.EMPTY;
		if (at == Rules.MOST) {
			out = base;
			base = ItemStack.EMPTY;
		} else if (at >= 0 && at < parts.size()) {
			out = parts.remove(at);
		}
		if (out.isEmpty()) return out;
		fire = null;
		say("");
		return out;
	}

	ItemStack collect() {
		ItemStack out = made;
		made = ItemStack.EMPTY;
		changed();
		return out;
	}

	void light(ServerPlayer player) {
		if (lit) return;
		if (!made.isEmpty()) {
			say("Take out what is done first.");
		} else if (base.isEmpty() || parts.size() < Rules.LEAST) {
			say(parts.size() < Rules.LEAST ? "It takes at least two substances." : "Something to boil it with is missing.");
		} else {
			if (fire == null) {
				fire = new Fire();
				fire.blow(true);
			}
			fire.blow(true);
			lit = true;
			alchemist = player.getUUID();
			bonus = Alchemy.bonus(player);
			share = Alchemy.share(player);
			setLit(true);
			level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
			say("");
		}
	}

	void blow(boolean hotter) {
		if (!lit) return;
		fire.blow(hotter);
		level.playSound(null, worldPosition, hotter ? SoundEvents.FIRECHARGE_USE : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.25F, hotter ? 0.7F : 1.4F);
		changed();
	}

	private void setLit(boolean on) {
		if (getBlockState().getValue(AlembicBlock.LIT) != on) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(AlembicBlock.LIT, on));
	}

	/** How hot it has to be for what is in it. */
	int right(Rules rules, Outcome outcome) { return outcome.first() < 0 ? 42 : rules.heat(outcome.first()); }

	void tick(ServerLevel level) {
		if (!lit) return;
		Rules rules = Alchemy.rules(level);
		Outcome outcome = rules.mix(substances());
		int right = right(rules, outcome);
		fire.burn(right, share);
		Fire.Look look = fire.look(right, share);
		if (level.getGameTime() % 6 == 0 && look != Fire.Look.COLD && outcome.first() >= 0) {
			// The two strongest essences rise as smoke, the stronger one first.
			int essence = outcome.second() >= 0 && level.getGameTime() % 18 == 0 ? outcome.second() : outcome.first();
			level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ARGB.opaque(rules.essence(essence).color())), worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, look == Fire.Look.SPITS ? 4 : 1, 0.1, 0.05, 0.1, 1);
		}
		if (look == Fire.Look.SPITS && level.getGameTime() % 8 == 0) level.playSound(null, worldPosition, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.7F, 1.3F);
		if (fire.bursts() && Secrets.has(alchemist(), Secret.STEADY_FLAME)) {
			empty();
			say("Too hot. It is burnt, but you kept it from bursting.");
		} else if (fire.bursts()) {
			burst(level, rules, outcome, "Too hot! It blew up.");
		} else if (outcome.kind() == Outcome.Kind.UNSETTLED && fire.work() >= TREMBLES) {
			learn(level, outcome);
			burst(level, rules, outcome, rules.essence(outcome.first()).name() + " and " + rules.essence(outcome.second()).name() + " are equally strong, and fought over it.");
		} else if (fire.isDone()) {
			finish(level, rules, outcome);
		} else if (fire.isOut()) {
			lit = false;
			setLit(false);
			say("The fire went out. Light it again to go on.");
		} else if (level.getGameTime() % SHOW_TICKS == 0) {
			show();
		}
		setChanged();
	}

	private List<Notes.Fact> learn(ServerLevel level, Outcome outcome) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(alchemist);
		if (player == null) return List.of();
		List<Notes.Fact> learned = Notebook.observe(player, new Trial(parts.stream().map(Alchemy::nameOf).toList(), Form.of(Alchemy.nameOf(base)), outcome, false));
		Workbench.tellLearned(player, learned, "");
		if (outcome.kind() == Outcome.Kind.BREW) Progress.did(player, Milestone.BREWED);
		if (watchers.contains(player)) AlchemyPayloads.sendNotes(player);
		return learned;
	}

	private void empty() {
		base = ItemStack.EMPTY;
		parts.clear();
		fire = null;
		lit = false;
		setLit(false);
	}

	/** Whoever lit the fire, or null if they are not here any more. */
	private ServerPlayer alchemist() { return level instanceof ServerLevel here ? here.getServer().getPlayerList().getPlayer(alchemist) : null; }

	private void finish(ServerLevel level, Rules rules, Outcome outcome) {
		learn(level, outcome);
		String words = "Only gray water. Nothing in it was strong enough.";
		if (outcome.kind() == Outcome.Kind.BREW) {
			Brew brew = rules.brew(outcome, Form.of(Alchemy.nameOf(base)), fire.grade());
			boolean more = Secrets.works(alchemist(), Secret.SECOND_DRAW, 3);
			made = BrewItem.stack(Vial.of(brew, bonus), brew.yield() + (more ? 1 : 0));
			if (Secrets.works(alchemist(), Secret.KEEN_NOSE, 3)) {
				String fact = Lessons.teach(alchemist(), new java.util.Random(level.getRandom().nextLong()));
				if (!fact.isEmpty()) alchemist().sendSystemMessage(net.minecraft.network.chat.Component.literal("Your nose tells you more. " + fact));
			}
			words = "Done: " + brew.title() + ", " + brew.grade().title().toLowerCase(java.util.Locale.ROOT) + ".";
		}
		empty();
		level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1, 1);
		say(words);
	}

	private void burst(ServerLevel level, Rules rules, Outcome outcome, String words) {
		empty();
		int color = outcome.first() < 0 ? 0x9C9CA6 : rules.essence(outcome.first()).color();
		ThrownFlask.splash(level, Vec3.atBottomCenterOf(worldPosition), color, BLAST);
		level.sendParticles(ParticleTypes.EXPLOSION, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 2, 0.3, 0.2, 0.3, 0);
		level.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.8F, 1.3F);
		if (Alchemy.isRisky(level)) {
			Vial fumes = outcome.first() < 0 ? null : fumes(rules, outcome.first());
			for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(BLAST))) {
				if (near instanceof ServerPlayer player && Powers.isIllusion(player)) continue;
				float hurt = Math.min(SCALD, near.getHealth() - LEFT_ALIVE);
				if (hurt > 0) Powers.hurt(level, near, null, hurt);
				if (fumes != null) Brewing.harm(level, null, near, fumes);
			}
		}
		say(words);
	}

	/** The bad side of an essence, for a few seconds. */
	static Vial fumes(Rules rules, int essence) {
		return new Vial(new Brew(Form.FLASK, rules.virtue(essence), java.util.Optional.empty(), java.util.Optional.empty(), 1, Grade.CRUDE, rules.essence(essence).color()), 4, 0);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		List<ItemStack> all = new ArrayList<>(parts);
		all.add(base);
		all.add(made);
		for (ItemStack stack : all) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		base = input.read("base", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		made = input.read("made", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		parts.clear();
		input.read("parts", ItemStack.CODEC.listOf()).orElse(List.of()).stream().filter(s -> Alchemy.substanceOf(s) != null).forEach(parts::add);
		lit = input.getBooleanOr("lit", false) && parts.size() >= Rules.LEAST && !base.isEmpty();
		alchemist = input.read("alchemist", UUIDUtil.CODEC).orElse(new UUID(0, 0));
		bonus = input.getDoubleOr("bonus", 0);
		share = input.getDoubleOr("share", 0);
		List<Double> kept = input.read("fire", Codec.DOUBLE.listOf()).orElse(List.of());
		fire = kept.size() == 5 ? new Fire(kept.get(0), kept.get(1), kept.get(2).intValue(), kept.get(3).intValue(), kept.get(4).intValue()) : lit ? new Fire() : null;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("base", ItemStack.OPTIONAL_CODEC, base);
		output.store("made", ItemStack.OPTIONAL_CODEC, made);
		output.store("parts", ItemStack.CODEC.listOf(), List.copyOf(parts));
		output.putBoolean("lit", lit);
		if (alchemist != null) output.store("alchemist", UUIDUtil.CODEC, alchemist);
		output.putDouble("bonus", bonus);
		output.putDouble("share", share);
		if (fire != null) output.store("fire", Codec.DOUBLE.listOf(), List.of(fire.fire(), fire.heat(), (double) fire.work(), (double) fire.waited(), (double) fire.spoiled()));
	}
}
