package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What is on a feast table, and who is on their way to it. */
public final class FeastTableBlockEntity extends BlockEntity {
	/** Dishes and drinks that fit on it. */
	public static final int ROOM = 6;
	/** On townspeople who come to eat, together with the tag that keeps their usual day away from them. */
	private static final String TAG = "dfworlds.feaster";
	private static final double CALLED = 16, AT_TABLE = 4.5;
	private static final int WAIT = 300, STEP = 10, MOST = 8;
	/** So many make it a feast, and it does them good for longer. */
	static final int COMPANY = 3;
	private static final double TOGETHER = 1.5;
	private static final int LOVED = 12, FINE = 6, HATED = -3, THANKS = 2;

	private final List<ItemStack> served = new ArrayList<>();
	/** Ticks until everybody eats, or 0. Not saved, and neither is who comes. */
	private int wait;
	private UUID host = new UUID(0, 0);
	private final List<Villager> coming = new ArrayList<>();

	public FeastTableBlockEntity(BlockPos pos, BlockState state) { super(Cookery.TABLE_ENTITY, pos, state); }

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && villager.entityTags().contains(TAG)) release(villager);
		});
	}

	private static void release(Villager villager) {
		villager.removeTag(TAG);
		villager.removeTag(Routines.BUSY_TAG);
	}

	static boolean belongs(ItemStack stack) { return Serving.in(stack).isPresent() || Pour.in(stack).isPresent(); }

	public List<ItemStack> served() { return served; }

	private void changed() {
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	void serve(ServerPlayer player, ItemStack held) {
		for (ItemStack there : served) {
			if (!ItemStack.isSameItemSameComponents(there, held) || there.getCount() >= there.getMaxStackSize()) continue;
			int more = Math.min(held.getCount(), there.getMaxStackSize() - there.getCount());
			there.grow(more);
			held.shrink(more);
			changed();
			return;
		}
		if (served.size() >= ROOM) {
			player.sendOverlayMessage(Component.literal("There is no room left on the table."));
			return;
		}
		served.add(held.split(held.getCount()));
		level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, 0.8F);
		player.sendOverlayMessage(Component.literal("With an empty hand, you call everybody to the table."));
		changed();
	}

	void clear(ServerPlayer player) {
		if (served.isEmpty() || wait > 0) return;
		Stove.give(player, served.removeLast());
		changed();
	}

	void call(ServerPlayer player) {
		if (wait > 0) {
			// Nobody has to wait for the last one.
			wait = 1;
			return;
		}
		if (served.stream().noneMatch(s -> Serving.in(s).isPresent())) {
			player.sendOverlayMessage(Component.literal(served.isEmpty() ? "The table is empty. Put dishes and drinks on it." : "There is nothing to eat on it yet."));
			return;
		}
		host = player.getUUID();
		wait = WAIT;
		coming.clear();
		StoryLevel story = Cookery.storyOf(player.level());
		int plates = served.stream().filter(s -> Serving.in(s).isPresent()).mapToInt(ItemStack::getCount).sum();
		List<Villager> near = player.level().getEntitiesOfClass(Villager.class, new AABB(worldPosition).inflate(CALLED, 5, CALLED), v -> v.isAlive() && !v.isSleeping() && !Companions.isTravelling(v) && !v.entityTags().contains(Routines.BUSY_TAG) && personOf(story, v) != null);
		near.sort(Comparator.comparingDouble(v -> v.distanceToSqr(Vec3.atCenterOf(worldPosition))));
		for (Villager villager : near) {
			HistoricalFigure person = personOf(story, villager);
			if (coming.size() >= Math.min(MOST, plates) || Standing.isEnemy(player, MobRoles.civilizationOf(villager)) || Society.regardOf(player, person.id()).rank() == Regard.Rank.HATED) continue;
			villager.addTag(TAG);
			villager.addTag(Routines.BUSY_TAG);
			coming.add(villager);
		}
		level.playSound(null, worldPosition, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 0.8F, 1.4F);
		player.sendOverlayMessage(Component.literal(coming.isEmpty() ? "You call to the table." : "You call to the table. " + coming.size() + (coming.size() == 1 ? " neighbor comes." : " neighbors come.")));
	}

	private static HistoricalFigure personOf(StoryLevel story, Villager villager) {
		int id = Inhabitants.figureId(villager);
		return story == null || id < 0 ? null : story.world().figure(id);
	}

	private boolean isHere(LivingEntity who) { return who.isAlive() && who.distanceToSqr(Vec3.atCenterOf(worldPosition)) <= AT_TABLE * AT_TABLE; }

	void tick(ServerLevel level) {
		if (wait == 0) return;
		if (--wait == 0) {
			feast(level);
			return;
		}
		if (wait % STEP != 0) return;
		coming.removeIf(v -> !v.isAlive() || v.isRemoved());
		for (Villager villager : coming) {
			if (!villager.blockPosition().closerThan(worldPosition, 2.5)) BehaviorUtils.setWalkAndLookTargetMemories(villager, worldPosition, 0.7F, 2);
		}
		// Time to sit down once everybody is there, but not before the first have even turned around.
		if (wait < WAIT - 3 * STEP && coming.stream().allMatch(this::isHere)) wait = 1;
	}

	private void feast(ServerLevel level) {
		List<Villager> invited = List.copyOf(coming);
		coming.clear();
		invited.forEach(FeastTableBlockEntity::release);
		ServerPlayer giver = level.getServer().getPlayerList().getPlayer(host);
		long clock = Cookery.clock(level);
		List<Serving> dishes = served.stream().flatMap(s -> Serving.in(s).stream()).sorted(Comparator.comparingInt((Serving s) -> -s.seconds(clock) * s.dish().boons().values().stream().mapToInt(i -> i).sum())).toList();
		if (dishes.isEmpty()) return;
		Map<String, Serving> different = dishes.stream().collect(Collectors.toMap(s -> s.dish().title(), s -> s, (a, b) -> a, java.util.LinkedHashMap::new));
		Map<Boon, Integer> boons = Kitchen.feast(different.values().stream().map(Serving::dish).toList());
		// Players first, because they paid for it.
		List<LivingEntity> guests = new ArrayList<>(level.players().stream().filter(p -> !p.isSpectator() && isHere(p)).toList());
		if (giver != null) Companions.partyOf(giver).stream().map(Companions.Member::body).filter(b -> b != null && isHere(b)).forEach(guests::add);
		guests.addAll(invited.stream().filter(this::isHere).toList());
		int plates = served.stream().filter(s -> Serving.in(s).isPresent()).mapToInt(ItemStack::getCount).sum(), table = Math.min(plates, guests.size());
		StoryLevel story = Cookery.storyOf(level);
		String title = table >= COMPANY ? "The feast" : dishes.getFirst().dish().title();
		int seconds = (int) (dishes.getFirst().seconds(clock) * (table >= COMPANY ? TOGETHER : 1)), loved = 0, fresh = 0;
		java.util.Set<Integer> pleased = new java.util.HashSet<>();
		for (LivingEntity guest : guests.subList(0, table)) {
			HistoricalFigure person = guest instanceof Villager villager ? personOf(story, villager) : null;
			Palate palate = person == null ? null : Palate.of(person.id(), person.race());
			Serving plate = Serving.in(take(level, guest, s -> Serving.in(s).isPresent(), palate)).orElseThrow();
			Boons.eat(guest, new Meals.Course(title, boons, seconds * 20));
			if (guest instanceof ServerPlayer player) {
				player.getFoodData().eat(plate.dish().filling(), 0.7F);
				Cookbook.taste(player, plate);
				if (table >= COMPANY) Progress.did(player, Milestone.FEASTED);
			}
			Pour.in(take(level, guest, s -> Pour.in(s).isPresent(), null)).ifPresent(pour -> {
				Boons.drink(level, guest, pour);
				if (person != null) Society.satisfy(level, person.id(), Need.DRINK);
			});
			if (person == null || giver == null) continue;
			Society.satisfy(level, person.id(), Need.COMPANY);
			Palate.Verdict verdict = palate.of(plate.dish().fares());
			if (verdict == Palate.Verdict.LOVED) loved++;
			level.sendParticles(verdict == Palate.Verdict.LOVED ? ParticleTypes.HEART : verdict == Palate.Verdict.HATED ? ParticleTypes.SMOKE : ParticleTypes.HAPPY_VILLAGER, guest.getX(), guest.getEyeY() + 0.5, guest.getZ(), 3, 0.2, 0.1, 0.2, 0);
			if (welcome(level, giver, person, verdict, plate.dish().title())) {
				fresh++;
				pleased.add(MobRoles.civilizationOf(guest));
			}
		}
		served.removeIf(ItemStack::isEmpty);
		changed();
		level.playSound(null, worldPosition, SoundEvents.PLAYER_BURP, SoundSource.BLOCKS, 0.6F, 0.9F);
		if (giver == null) return;
		if (fresh >= COMPANY) pleased.stream().filter(civ -> civ >= 0).forEach(civ -> Standing.earn(giver, civ, THANKS));
		giver.sendSystemMessage(Component.literal(table + (table == 1 ? " person ate" : " people ate") + " at your table." + (loved == 0 ? "" : " " + loved + " of them loved it.") + (table >= COMPANY ? " Eating together does everybody good for longer." : "")).withStyle(ChatFormatting.GOLD));
	}

	/** Takes one off the table, if they can one that they love. */
	private ItemStack take(ServerLevel level, LivingEntity guest, Predicate<ItemStack> kind, Palate palate) {
		ItemStack from = served.stream().filter(s -> !s.isEmpty() && kind.test(s)).max(Comparator.comparingInt((ItemStack s) -> palate == null ? 0 : palate.of(Serving.in(s).orElseThrow().dish().fares()).ordinal())).orElse(ItemStack.EMPTY);
		if (from.isEmpty()) return ItemStack.EMPTY;
		ItemStack one = from.split(1);
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(one)), guest.getX(), guest.getEyeY() - 0.2, guest.getZ(), 6, 0.1, 0.1, 0.1, 0.05);
		// Empty bottles stay with the host.
		if (Pour.in(one).isPresent()) {
			if (level.getServer().getPlayerList().getPlayer(host) instanceof ServerPlayer giver) Stove.give(giver, new ItemStack(Items.GLASS_BOTTLE));
		}
		return one;
	}

	/** Once a day, like any other gift. @return true if it made them think better of the host */
	private static boolean welcome(ServerLevel level, ServerPlayer giver, HistoricalFigure person, Palate.Verdict verdict, String dish) {
		Regard regard = Society.regardOf(giver, person.id());
		long today = Society.day(level);
		if (regard.giftOn() == today) return false;
		Society.setRegard(giver, person.id(), regard.change(verdict == Palate.Verdict.LOVED ? LOVED : verdict == Palate.Verdict.HATED ? HATED : FINE, verdict == Palate.Verdict.HATED ? "" : "You had me at your table.").gifted(today));
		String host = Legends.nameOf(giver);
		Society.feel(level, person.id(), "feast", switch (verdict) {
			case LOVED -> host + " had us all at the table. I still think of the " + dish + ".";
			case FINE -> host + " had us all at the table. That was good.";
			case HATED -> host + " meant well, but I cannot stand what was on my plate.";
		}, verdict == Palate.Verdict.LOVED ? 16 : verdict == Palate.Verdict.HATED ? -4 : 8, 3);
		return verdict != Palate.Verdict.HATED;
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		coming.forEach(FeastTableBlockEntity::release);
		for (ItemStack stack : served) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		served.clear();
		input.read("served", ItemStack.CODEC.listOf()).orElse(List.of()).stream().filter(FeastTableBlockEntity::belongs).forEach(served::add);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("served", ItemStack.CODEC.listOf(), served);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) { return saveCustomOnly(registries); }
}
