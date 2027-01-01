package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.blight.Murk;
import io.github.gwmandrona.dfworlds.blight.SkyPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** What the sky looks like over cursed land: rain in its own color, clouds that creep over the ground, and the haze in them. */
public final class CursedSky {
	/** Streaks in gray, so that they can have any color. */
	public static final Identifier RAIN = Identifier.fromNamespaceAndPath("dfworlds", "textures/environment/cursed_rain.png");
	/** How much the rain grows in a tick. */
	private static final float SWELLS = 0.02F;
	/** Puffs that one cloud gets in a tick, and how far away it is still drawn. */
	private static final int PUFFS = 7;
	private static final double SEEN = 144;
	/** How far one can see in the thick of a cloud, and in the rain. */
	private static final float BLIND = 9, DREARY = 72;

	private static SkyPayload sky = SkyPayload.CLEAR;
	private static int color = 0xFFFFFF;
	private static float rain;
	/** How deep in a cloud the player is, and its color. It changes slowly, so that nothing flickers. */
	private static float depth;
	private static int murkColor;

	private CursedSky() {
	}

	static void init() {
		ParticleProviderRegistry.getInstance().register(CursedLands.PUFF, sprites -> (type, level, x, y, z, dx, dy, dz, random) -> new Puff(level, x, y, z, dx, dz, sprites.get(random)));
		ClientPlayNetworking.registerGlobalReceiver(SkyPayload.TYPE, (now, context) -> {
			sky = now;
			if (now.rain() != SkyPayload.DRY) color = now.rain();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(CursedSky::clear));
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			if (!Minecraft.getInstance().isPaused()) tick(level);
		});
	}

	private static void clear() {
		sky = SkyPayload.CLEAR;
		rain = 0;
		depth = 0;
	}

	/** How hard it rains something that should not fall from the sky, from 0 to 1. */
	public static float rain() { return rain; }

	/** Gives the rain its color, and keeps how solid it is. */
	public static int tint(int usual) { return rain > 0 ? ARGB.color(ARGB.alpha(usual), bright(ARGB.red(color)), bright(ARGB.green(color)), bright(ARGB.blue(color))) : usual; }

	/** Rain is thin, and dark drops would not be seen. */
	private static int bright(int part) { return Math.min(255, part * 4 / 3); }

	private static void tick(ClientLevel level) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		rain = Math.clamp(rain + (sky.rain() == SkyPayload.DRY ? -SWELLS : SWELLS), 0, 1);
		long now = level.getGameTime();
		Vec3 eye = client.player.getEyePosition();
		float deepest = 0;
		for (Murk murk : sky.murks()) {
			float thick = murk.thickness(now);
			double away = Math.hypot(eye.x - murk.x(now), eye.z - murk.z(now));
			if (thick <= 0 || away > SEEN) continue;
			puff(client, level, murk, thick, now);
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(eye.x), Mth.floor(eye.z));
			float in = (float) Math.clamp((murk.radius() - away) / 4, 0, 1) * thick * (eye.y > ground + Murk.HEIGHT || eye.y < ground - 1 ? 0 : 1);
			if (in > deepest) {
				deepest = in;
				murkColor = murk.color();
			}
		}
		depth += (deepest - depth) * 0.1F;
	}

	private static void puff(Minecraft client, ClientLevel level, Murk murk, float thick, long now) {
		for (int i = 0; i < PUFFS; i++) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2, out = Math.sqrt(level.getRandom().nextDouble()) * (murk.radius() - 1.5);
			double x = murk.x(now) + Math.cos(angle) * out, z = murk.z(now) + Math.sin(angle) * out;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
			// Lower towards the edge, like a heap.
			double top = 1 + (Murk.HEIGHT - 3) * Math.sqrt(1 - out * out / (murk.radius() * murk.radius()));
			if (client.particleEngine.createParticle(CursedLands.PUFF, x, ground + 0.5 + level.getRandom().nextDouble() * top, z, murk.dx(), 0, murk.dz()) instanceof Puff puff) puff.look(murk.color(), thick);
		}
	}

	/** Called by the mixin once Minecraft has decided how far one can see. */
	public static void haze(FogData fog) {
		ThreatSky.haze(fog);
		if (rain > 0) mix(fog, color, rain * 0.35F, 0.45F, DREARY, rain);
		if (depth > 0.01F) mix(fog, murkColor, depth * 0.9F, 0.9F, BLIND, depth);
	}

	static void mix(FogData fog, int tint, float share, float light, float reach, float thick) {
		// Not brighter than the sky is right now, or it would glow at night.
		float bright = Math.max(fog.color.x, Math.max(fog.color.y, fog.color.z)) * light + 0.05F;
		fog.color.x = Mth.lerp(share, fog.color.x, ARGB.red(tint) / 255F * bright * 1.3F);
		fog.color.y = Mth.lerp(share, fog.color.y, ARGB.green(tint) / 255F * bright * 1.3F);
		fog.color.z = Mth.lerp(share, fog.color.z, ARGB.blue(tint) / 255F * bright * 1.3F);
		if (fog.environmentalEnd > reach) {
			fog.environmentalEnd = Mth.lerp(thick, Math.min(fog.environmentalEnd, 256), reach);
			fog.environmentalStart = Mth.lerp(thick, Math.min(fog.environmentalStart, 64), 0);
		}
	}

	/** A large, soft puff that drifts with its cloud. */
	private static final class Puff extends SingleQuadParticle {
		private static final int FADES = 25;
		private static final double CLOSE = 5;
		private float full;
		private final float turns;

		private Puff(ClientLevel level, double x, double y, double z, double dx, double dz, TextureAtlasSprite sprite) {
			super(level, x, y, z, sprite);
			lifetime = 70 + random.nextInt(50);
			quadSize = 2.8F + random.nextFloat() * 2.2F;
			roll = oRoll = random.nextFloat() * Mth.TWO_PI;
			turns = (random.nextFloat() - 0.5F) * 0.012F;
			xd = dx;
			zd = dz;
			yd = 0;
			hasPhysics = false;
			alpha = 0;
		}

		private void look(int tint, float thick) {
			float shade = 0.65F + random.nextFloat() * 0.45F;
			setColor(Math.min(1, ARGB.red(tint) / 255F * shade), Math.min(1, ARGB.green(tint) / 255F * shade), Math.min(1, ARGB.blue(tint) / 255F * shade));
			full = 0.85F * thick;
		}

		@Override
		public void tick() {
			xo = x;
			yo = y;
			zo = z;
			oRoll = roll;
			if (age++ >= lifetime) {
				remove();
				return;
			}
			roll += turns;
			move(xd, yd, zd);
			// Right before the eyes, the edges of a puff would show. The haze takes over there.
			double near = Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(new Vec3(x, y, z));
			alpha = full * Math.min(1, Math.min(age, lifetime - age) / (float) FADES) * (float) Math.clamp((near - CLOSE) / CLOSE, 0, 1);
		}

		@Override
		protected Layer getLayer() { return Layer.TRANSLUCENT; }
	}
}
