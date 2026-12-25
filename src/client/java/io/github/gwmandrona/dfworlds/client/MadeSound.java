package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.sound.Recording;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A sound that the mod has made, as Minecraft plays it. No file belongs to it. */
final class MadeSound extends AbstractTickableSoundInstance {
	/** How much louder or quieter it gets in a tick when it comes and goes. */
	private static final float FADE = 0.025F;

	private final SoundOptions.Group group;
	private final Recording recording;
	private final boolean loops;
	private final float loudness;
	private final int reach;
	/** Who makes the sound, or null if it stays in its place. */
	private final Entity follows;
	private float fade;
	private boolean ending;

	private MadeSound(String name, SoundOptions.Group group, Recording recording, boolean loops, float loudness, int reach, Entity follows, Vec3 at) {
		super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name)), group.source, SoundInstance.createUnseededRandom());
		this.group = group;
		this.recording = recording;
		this.loops = loops;
		this.loudness = loudness;
		this.reach = reach;
		this.follows = follows;
		looping = loops;
		// What goes on for a while comes up slowly. A horn does not.
		fade = loops ? 0 : 1;
		if (at == null) {
			relative = true;
			attenuation = Attenuation.NONE;
		} else {
			move(at);
		}
		volume = loudness * fade * SoundOptions.volume(group);
	}

	/** @param reach blocks from which it can be heard */
	static MadeSound at(String name, SoundOptions.Group group, Recording recording, boolean loops, float loudness, int reach, Vec3 at) {
		return new MadeSound(name, group, recording, loops, loudness, reach, null, at);
	}

	static MadeSound by(Entity someone, String name, SoundOptions.Group group, Recording recording, float loudness, int reach) {
		return new MadeSound(name, group, recording, false, loudness, reach, someone, someone.getEyePosition());
	}

	/** Heard everywhere, for the player alone. */
	static MadeSound everywhere(String name, SoundOptions.Group group, Recording recording, boolean loops, float loudness) {
		return new MadeSound(name, group, recording, loops, loudness, 16, null, null);
	}

	private void move(Vec3 at) {
		x = at.x;
		y = at.y;
		z = at.z;
	}

	/** Fades out and stops. */
	void end() {
		ending = true;
	}

	boolean isEnding() {
		return ending;
	}

	@Override
	public void tick() {
		if (follows != null) {
			if (follows.isRemoved() || !follows.isAlive()) {
				ending = true;
			} else {
				move(follows.getEyePosition());
			}
		}
		fade = Math.clamp(fade + (ending ? -FADE : FADE), 0, 1);
		volume = loudness * fade * SoundOptions.volume(group);
		if (ending && fade == 0) {
			stop();
		}
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public boolean resolveAndSelectSound(SoundManager manager) {
		sound = new Sound(identifier, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, reach);
		soundEvent = new WeighedSoundEvents(group == SoundOptions.Group.MUSIC ? null : Component.translatable("subtitles.dfworlds." + identifier.getPath()));
		return true;
	}

	@Override
	public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id, boolean repeat) {
		return CompletableFuture.completedFuture(new Stream(recording, loops));
	}

	/** Hands out a recording piece by piece, on the thread that plays sounds. */
	static final class Stream implements AudioStream {
		private final Recording recording;
		private final boolean loops;
		private int at;

		Stream(Recording recording, boolean loops) {
			this.recording = recording;
			this.loops = loops;
		}

		@Override
		public AudioFormat getFormat() {
			return new AudioFormat(Recording.RATE, 16, recording.channels(), true, false);
		}

		/** Null once all of it was played. */
		@Override
		public ByteBuffer read(int size) {
			short[] samples = recording.samples();
			int whole = size / 2 / recording.channels() * recording.channels(), count = loops ? whole : Math.min(whole, samples.length - at);
			if (count <= 0) {
				return null;
			}
			ByteBuffer out = ByteBuffer.allocateDirect(count * 2).order(ByteOrder.nativeOrder());
			for (int i = 0; i < count; i++) {
				if (at == samples.length) {
					at = 0;
				}
				out.putShort(samples[at++]);
			}
			return out.flip();
		}

		@Override
		public void close() {
		}
	}
}
