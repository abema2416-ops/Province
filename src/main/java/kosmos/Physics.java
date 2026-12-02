package kosmos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

/**
 * The physics of the bodies, every tick on the server: gravity on everything near, eating blocks and mobs,
 * heat of stars, the pull between bodies, collisions, the life of stars (evolution, supernovae), Hawking evaporation.
 * Settings (/kosmos gravity, /kosmos time, /kosmos pause) are the same as in the Bedrock mod.
 */
public final class Physics {
	private Physics() { }

	public static final double BLOCKS_PER_LEVEL = 1000;
	public static double GRAVITY = 1;          // /kosmos gravity <x>
	public static double TIMESCALE = 1;        // /kosmos time <x>: the speed of the life of stars
	public static boolean PAUSED = false;      // /kosmos pause
	public static int EAT_PER_TICK = 48;       // blocks a body may eat per tick (keeps the server alive)
	public static final Set<UUID> IMMUNE = new HashSet<>();

	static final double G = 0.0075;            // a = G * mass / d^2 (blocks / tick^2); a 25000 hole pulls 0.15 at 35 blocks
	static final double MAX_V = 2.5, PLAYER_MAX_V = 1.1, CEL_FACTOR = 0.5, DAMP_SPACE = 0.9998;
	static final double HEAT_ZONE = 50, ISCO = 3, DAY = 24000;
	static final double CHANDRA = 12000, TOV = 30000;
	static final double EVAP_REF = 25000, EVAP_RATE = EVAP_REF / (3 * 20000 * DAY), HOLE_MIN_MASS = 3000;
	static final double ACTIVE = 400;          // a body works in detail only if a player is this close (plus its reach)

	public static void tick(SpaceBody b, ServerWorld w) {
		if (PAUSED) return;
		Kind k = b.kind();
		double R = b.radius();
		Vec3d c = b.getPos();
		long t = w.getTime() + (b.getId() & 7);
		boolean near = w.getClosestPlayer(c.x, c.y, c.z, ACTIVE + Math.min(k.reach, 600), false) != null;

		// ---- the pull between bodies: every body falls towards the strongest field (a player has no mass: never towards a player)
		if (t % 5 == 0) bodies(b, w, k, R, c);
		if (b.vel.lengthSquared() > 1e-8) { b.setPosition(c.add(b.vel)); b.vel = b.vel.multiply(DAMP_SPACE); }

		// ---- the life of the body
		life(b, w, k);
		if (b.isRemoved()) return;
		if (!near) return;

		// ---- gravity, eating, heat
		if (t % 2 == 0) pullEntities(b, w, k, R, c);
		if (k.eats() && k.type != Kind.Type.PLANET) eatBlocks(b, w, k, R, c);
		if (k.type == Kind.Type.MAGNETAR && t % 4 == 0) magnetar(b, w, R, c);
		if (k.type == Kind.Type.HOLE && b.level() >= 100 && t % 3 == 0) jets(w, c, R);
		if (t % 20 == 0) b.updateRadius();
	}

	// ---- bodies pull each other; the smaller one that touches the bigger one is swallowed ----
	static void bodies(SpaceBody b, ServerWorld w, Kind k, double R, Vec3d c) {
		// v50: only something at least as heavy pulls a body (never a lighter one, never a player). If nothing does, the body
		// stands exactly where it is; if something does, it falls towards it, or circles it once it got sideways speed.
		SpaceBody best = null; double bestA = 0;
		for (SpaceBody o : SpaceBody.ALL) {
			if (o == b || o.isRemoved() || o.getWorld() != w) continue;
			double d = o.getPos().distanceTo(c); if (d > Math.max(o.kind().reach, 200) * 2) continue;
			if (o.mass < b.mass) continue;                                   // a lighter body does not move a heavier one
			// collision: the heavier one takes the lighter one
			if (d < Math.max(R, o.radius()) && b.kind().type != Kind.Type.PLANET) { collide(o, b, w); return; }
			double a = GRAVITY * G * o.mass / Math.max(d * d, 25);
			if (a > bestA) { bestA = a; best = o; }
		}
		if (best == null) { b.vel = Vec3d.ZERO; b.orbiting = -1; return; }   // alone: it stands at its point
		Vec3d to = best.getPos().subtract(c); double d = Math.max(to.length(), 1e-3); Vec3d dir = to.multiply(1 / d);
		double acc = Math.min(bestA * CEL_FACTOR, 0.01);                     // blocks / tick² (applied for 5 ticks below)
		if (b.orbiting != best.getId()) {                                    // newly caught: the speed of a circular orbit, sideways
			Vec3d side = new Vec3d(-dir.z, 0, dir.x); if (side.lengthSquared() < 1e-6) side = new Vec3d(1, 0, 0);
			b.vel = side.normalize().multiply(Math.min(Math.sqrt(acc * d), MAX_V * 0.8)); b.orbiting = best.getId();
		}
		b.vel = b.vel.add(dir.multiply(acc * 5));
		if (b.vel.length() > MAX_V) b.vel = b.vel.normalize().multiply(MAX_V);
	}

	static void collide(SpaceBody big, SpaceBody small, ServerWorld w) {
		Kind bk = big.kind(), sk = small.kind();
		if (bk.isStar() && sk.isStar() && bk.type == Kind.Type.STAR && sk.type == Kind.Type.STAR) {
			// two stars: they merge with a flash; a big pair explodes
			double m = big.mass + small.mass;
			small.discard();
			if (m > 120000) { Blast.start(w, big.getPos(), 150, big); big.setKind(Kind.BLACK_HOLE); big.mass = Math.max(25000, m / 6); big.say("Две звезды столкнулись: взрыв и рождение чёрной дыры!"); }
			else { Blast.start(w, big.getPos(), 50, big); big.mass = m; big.eaten += small.eaten + 5000; big.say("Две звезды слились в одну."); }
			big.updateRadius(); return;
		}
		big.mass += small.mass; if (bk.isStar()) big.eaten += small.mass / 5;
		big.say(nameOf(big) + " поглощает: " + sk.nameRu + ".");
		w.playSound(null, big.getBlockPos(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.AMBIENT, 4f, 0.5f);
		small.discard(); big.updateRadius();
	}

	// ---- gravity on mobs, items and players; inside the horizon or the star — the end ----
	static void pullEntities(SpaceBody b, ServerWorld w, Kind k, double R, Vec3d c) {
		double reach = Math.min(k.type == Kind.Type.PLANET ? R + 40 : Math.max(k.reach, R + HEAT_ZONE + 10), 300);
		List<Entity> list = w.getOtherEntities(b, new Box(c, c).expand(reach), e -> !(e instanceof SpaceBody) && e.isAlive());
		for (Entity e : list) {
			Vec3d to = c.subtract(e.getPos()); double d = Math.max(to.length(), 0.5);
			boolean player = e instanceof PlayerEntity;
			if (player && (((PlayerEntity) e).isCreative() || ((PlayerEntity) e).isSpectator() || IMMUNE.contains(e.getUuid()))) continue;
			// heat of a star: fire near the surface, death inside
			if (k.heat > 0 && d < R + HEAT_ZONE) {
				e.setOnFireFor(5);
				if (e instanceof LivingEntity le) le.damage(w.getDamageSources().inFire(), d < R + 15 ? 6f : 2f);
			}
			if (k.type == Kind.Type.WHITE_HOLE) { // a white hole pushes everything out
				if (d < R + 60) push(e, to.normalize().multiply(-0.35), player);
				continue;
			}
			if (k.type == Kind.Type.WORMHOLE) {
				if (d < R) wormhole(e, w);
				else if (d < R + 30) push(e, to.normalize().multiply(0.08), player);
				continue;
			}
			if (k.type == Kind.Type.PLANET) {
				if (d > R + 1) push(e, to.normalize().multiply(Math.min(0.06, GRAVITY * 0.002 * k.mass / (d * d) * 40)), player);
				else push(e, to.normalize().multiply(-0.3), player); // stand on the surface, do not sink in
				continue;
			}
			// the horizon of a hole (inside 3 Rs nothing escapes) or the body of a star: swallowed
			double horizon = k.type == Kind.Type.HOLE ? R : Math.max(R, 2);
			if (d < horizon) { swallow(b, e, w, k); continue; }
			double a = GRAVITY * G * b.mass / (d * d) * (k.type == Kind.Type.HOLE && d < R * ISCO ? 3 : 1);
			push(e, to.normalize().multiply(Math.min(a, 0.6)), player);
			// tides near a hole tear the living apart
			if (k.type == Kind.Type.HOLE && d < R * ISCO && e instanceof LivingEntity le && w.getTime() % 10 == 0)
				le.damage(w.getDamageSources().outOfWorld(), (float) (6 * Math.pow(R / d, 3)));
		}
	}

	static void push(Entity e, Vec3d dv, boolean player) {
		Vec3d v = e.getVelocity().add(dv); double max = player ? PLAYER_MAX_V : MAX_V;
		if (v.length() > max) v = v.normalize().multiply(max);
		e.setVelocity(v); e.velocityModified = true; e.fallDistance = 0;
	}

	static void swallow(SpaceBody b, Entity e, ServerWorld w, Kind k) {
		if (e instanceof ServerPlayerEntity p) {
			p.damage(w.getDamageSources().outOfWorld(), 1000f);
			b.say(p.getName().getString() + (k.type == Kind.Type.HOLE ? " упал за горизонт событий." : " сгорел в звезде."));
		} else {
			e.discard();
		}
		b.mass += e instanceof LivingEntity ? 100 : 20; if (k.isStar()) b.eaten += 20;
	}

	// ---- eating the world: random points inside the sphere become nothing; the mass grows ----
	static void eatBlocks(SpaceBody b, ServerWorld w, Kind k, double R, Vec3d c) {
		Random r = w.random; int budget = EAT_PER_TICK; double reachR = k.type == Kind.Type.HOLE ? R : R * 0.95;
		if (k.type == Kind.Type.NEUTRON || k.type == Kind.Type.MAGNETAR || k.type == Kind.Type.DWARF) reachR = R + 2;
		BlockPos.Mutable m = new BlockPos.Mutable(); int eaten = 0;
		for (int i = 0; i < budget * 3 && eaten < budget; i++) {
			// a point uniformly inside the sphere
			double u = r.nextDouble(), cos = 2 * r.nextDouble() - 1, ph = r.nextDouble() * Math.PI * 2, rr = reachR * Math.cbrt(u), s = Math.sqrt(1 - cos * cos);
			m.set(c.x + rr * s * Math.cos(ph), c.y + rr * cos, c.z + rr * s * Math.sin(ph));
			if (m.getY() < w.getBottomY() || m.getY() >= w.getTopY()) continue;
			if (!w.isChunkLoaded(m)) continue;
			BlockState st = w.getBlockState(m);
			if (st.isAir() || st.getHardness(w, m) < 0) continue;
			w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16 | 32);
			eaten++;
		}
		if (eaten > 0) {
			if (k.type == Kind.Type.HOLE || k.type == Kind.Type.NEUTRON || k.type == Kind.Type.MAGNETAR || k.type == Kind.Type.DWARF) b.mass += eaten;
			else b.eaten += eaten;
			// a star that eats lives longer (fresh fuel)
			if (k.isStar() && k.lifeDays > 0) b.life = Math.max(0, b.life - eaten * 0.5 * k.lifeDays * DAY / Math.max(b.mass, 1));
			if (w.random.nextInt(4) == 0) w.spawnParticles(k.type == Kind.Type.HOLE ? ParticleTypes.PORTAL : ParticleTypes.FLAME, c.x, c.y, c.z, 8, R * 0.6, R * 0.6, R * 0.6, 0.02);
		}
	}

	// ---- the magnetar: pulls everything made of iron, hurts the living ----
	static void magnetar(SpaceBody b, ServerWorld w, double R, Vec3d c) {
		for (Entity e : w.getOtherEntities(b, new Box(c, c).expand(120), x -> !(x instanceof SpaceBody))) {
			Vec3d to = c.subtract(e.getPos()); double d = Math.max(1, to.length());
			boolean metal = e instanceof IronGolemEntity || (e instanceof ItemEntity it && isMetal(it.getStack()));
			if (e instanceof LivingEntity le) {
				for (ItemStack s : le.getArmorItems()) if (isMetal(s)) { metal = true; break; }
				if (d < 80 && !(e instanceof PlayerEntity p && (p.isCreative() || IMMUNE.contains(p.getUuid())))) le.damage(w.getDamageSources().magic(), 1.5f);
			}
			if (metal) push(e, to.normalize().multiply(Math.min(0.5, 6 * 40 / (d * d) + 0.05)), e instanceof PlayerEntity);
		}
	}

	static boolean isMetal(ItemStack s) {
		if (s.isEmpty()) return false; String id = s.getItem().toString();
		return id.matches(".*(iron|gold|copper|netherite|chainmail|anvil|bucket|shears|minecart|rail|chain|bell|lantern).*");
	}

	static void jets(ServerWorld w, Vec3d c, double R) {
		for (int s = -1; s <= 1; s += 2) w.spawnParticles(ParticleTypes.END_ROD, c.x, c.y + s * (R * 1.5 + 20), c.z, 6, 1.5, R, 1.5, 0.3);
	}

	static void wormhole(Entity e, ServerWorld w) {
		Random r = w.random; double a = r.nextDouble() * Math.PI * 2, d = 1500 + r.nextDouble() * 2500;
		double x = e.getX() + Math.cos(a) * d, z = e.getZ() + Math.sin(a) * d;
		int y = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, (int) x, (int) z) + 2;
		if (y < w.getBottomY() + 5) y = 120;
		if (e instanceof ServerPlayerEntity p) { p.teleport(w, x, y, z, p.getYaw(), p.getPitch()); p.sendMessage(net.minecraft.text.Text.literal("Червоточина выбросила вас за " + (int) d + " блоков."), true); }
		else e.requestTeleport(x, y, z);
	}

	// ---- the life of stars: they age, run out of fuel and become something else; holes slowly evaporate ----
	static void life(SpaceBody b, ServerWorld w, Kind k) {
		b.life += TIMESCALE;
		if (k.type == Kind.Type.HOLE) {
			b.mass -= EVAP_RATE * Math.pow(EVAP_REF / Math.max(b.mass, 1), 2) * TIMESCALE;
			if (b.mass < HOLE_MIN_MASS) { b.say("Чёрная дыра испарилась последней вспышкой излучения Хокинга."); w.spawnParticles(ParticleTypes.FLASH, b.getX(), b.getY(), b.getZ(), 3, 1, 1, 1, 0); b.discard(); }
			return;
		}
		if (k.type == Kind.Type.DWARF && b.mass > k.mass + CHANDRA) { supernova(b, w, 120, null, "Белый карлик перешёл предел Чандрасекара: сверхновая типа Ia!"); return; }
		if (k.type == Kind.Type.NEUTRON && b.mass > k.mass + TOV) { b.setKind(Kind.BLACK_HOLE); b.mass = 30000; b.updateRadius(); b.say("Нейтронная звезда переела и схлопнулась в чёрную дыру."); return; }
		if (k.lifeDays <= 0 || b.life < k.lifeDays * DAY) return;
		switch (k.fate) {
			case WHITE_DWARF -> become(b, Kind.WHITE_DWARF, "Красный карлик догорел и стал белым карликом.");
			case RED_GIANT -> become(b, Kind.RED_GIANT, k.nameRu + " исчерпала водород и раздулась в красного гиганта.");
			case RED_SUPERGIANT -> become(b, Kind.RED_SUPERGIANT, "Голубой гигант стал красным сверхгигантом.");
			case WOLF_RAYET -> become(b, Kind.WOLF_RAYET, "Голубой сверхгигант сбросил оболочку: звезда Вольфа — Райе.");
			case NEUTRON -> become(b, Kind.NEUTRON, "Магнетар успокоился: теперь это обычная нейтронная звезда.");
			case MAIN_SEQUENCE -> become(b, imf(w.random), "Протозвезда зажглась: родилась новая звезда.");
			case SUPERNOVA_OR_DWARF -> {
				if (b.mass > 120000 + 40000 * w.random.nextDouble()) supernova(b, w, 100, null, "Красный гигант взорвался сверхновой!");
				else { w.spawnParticles(ParticleTypes.END_ROD, b.getX(), b.getY(), b.getZ(), 400, b.radius(), b.radius(), b.radius(), 0.2); become(b, Kind.WHITE_DWARF, "Красный гигант сбросил оболочку — планетарная туманность, в центре белый карлик."); }
			}
			case SUPERNOVA -> supernova(b, w, 150, null, "Сверхновая!");
			case HYPERNOVA -> supernova(b, w, 150, Kind.BLACK_HOLE, "Гиперновая и гамма-всплеск! Родилась чёрная дыра.");
			default -> { }
		}
	}

	static void become(SpaceBody b, Kind to, String msg) { double extra = b.eaten; b.setKind(to); b.eaten = to.type == Kind.Type.STAR ? extra : 0; b.updateRadius(); b.say(msg); }

	static Kind imf(Random r) {
		double x = r.nextDouble();
		if ((x -= 0.72) < 0) return Kind.RED_DWARF; if ((x -= 0.08) < 0) return Kind.BROWN_DWARF; if ((x -= 0.09) < 0) return Kind.ORANGE_DWARF;
		if ((x -= 0.05) < 0) return Kind.STAR; if ((x -= 0.03) < 0) return Kind.SUN; if ((x -= 0.02) < 0) return Kind.WHITE_STAR;
		if ((x -= 0.008) < 0) return Kind.BLUE_GIANT; return Kind.BLUE_SUPERGIANT;
	}

	/** a supernova: a blast of 50..150 blocks, then a neutron star, a magnetar or a black hole (or nothing for type Ia) */
	public static void supernova(SpaceBody b, ServerWorld w, double r, Kind forced, String msg) {
		Vec3d c = b.getPos();
		Blast.start(w, c, r, b);
		w.spawnParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 10, 3, 3, 3, 0);
		w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 30, r / 3, r / 3, r / 3, 0);
		for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(c) < 3000 * 3000) w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.AMBIENT, 1f, 0.3f);
		b.say(msg);
		Kind k = b.kind();
		if (k.type == Kind.Type.DWARF) { b.discard(); return; }
		Kind to = forced != null ? forced : b.mass >= 150000 ? Kind.BLACK_HOLE : w.random.nextDouble() < 0.2 ? Kind.MAGNETAR : Kind.NEUTRON;
		b.setKind(to); b.updateRadius();
	}

	static String nameOf(SpaceBody b) { return b.kind().nameRu; }

	/** every tick: the blasts in progress */
	public static void worldTick(ServerWorld w) { Blast.tick(w); }

	public static List<SpaceBody> bodiesIn(ServerWorld w) {
		List<SpaceBody> out = new ArrayList<>();
		for (Iterator<SpaceBody> it = SpaceBody.ALL.iterator(); it.hasNext(); ) { SpaceBody b = it.next(); if (b.isRemoved()) { it.remove(); continue; } if (b.getWorld() == w) out.add(b); }
		return out;
	}

	static double clamp(double v, double a, double b) { return MathHelper.clamp(v, a, b); }
}
