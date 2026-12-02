package kosmos;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * One space body: a black hole, a star, a remnant or a planet. Its kind, radius and level travel to the clients;
 * everything else (mass, age, velocity) lives on the server.
 */
public class SpaceBody extends Entity {
	public static final TrackedData<String> KIND = DataTracker.registerData(SpaceBody.class, TrackedDataHandlerRegistry.STRING);
	public static final TrackedData<Float> RADIUS = DataTracker.registerData(SpaceBody.class, TrackedDataHandlerRegistry.FLOAT);
	public static final TrackedData<Integer> LEVEL = DataTracker.registerData(SpaceBody.class, TrackedDataHandlerRegistry.INTEGER);

	/** every loaded body on the server: the bodies pull each other */
	public static final Set<SpaceBody> ALL = ConcurrentHashMap.newKeySet();

	public double mass;          // grows when it eats
	public double eaten;         // blocks eaten (levels for stars)
	public double life;          // ticks lived (not Entity.age)
	public Vec3d vel = Vec3d.ZERO;
	public int orbiting = -1;     // the id of the body it circles (not saved: found again after a restart)
	private int seed;

	public SpaceBody(EntityType<?> type, World world) {
		super(type, world);
		this.noClip = true;
		this.setNoGravity(true);
		this.seed = world.random.nextInt();
	}

	public Kind kind() { return Kind.byId(this.dataTracker.get(KIND)); }
	public float radius() { return this.dataTracker.get(RADIUS); }
	public int level() { return this.dataTracker.get(LEVEL); }

	public void setKind(Kind k) {
		this.dataTracker.set(KIND, k.id);
		this.mass = k.mass; this.eaten = 0; this.life = 0;
		this.dataTracker.set(RADIUS, k.r0); this.dataTracker.set(LEVEL, 0);
	}

	@Override protected void initDataTracker(DataTracker.Builder b) {
		b.add(KIND, Kind.BLACK_HOLE.id);
		b.add(RADIUS, 25f);
		b.add(LEVEL, 0);
	}

	@Override protected void readCustomDataFromNbt(NbtCompound n) {
		this.dataTracker.set(KIND, n.getString("kind").isEmpty() ? Kind.BLACK_HOLE.id : n.getString("kind"));
		this.mass = n.contains("mass") ? n.getDouble("mass") : kind().mass;
		this.eaten = n.getDouble("eaten"); this.life = n.getDouble("age");
		this.vel = new Vec3d(n.getDouble("vx"), n.getDouble("vy"), n.getDouble("vz"));
		updateRadius();
	}

	@Override protected void writeCustomDataToNbt(NbtCompound n) {
		n.putString("kind", kind().id); n.putDouble("mass", mass); n.putDouble("eaten", eaten); n.putDouble("age", life);
		n.putDouble("vx", vel.x); n.putDouble("vy", vel.y); n.putDouble("vz", vel.z);
	}

	// a body cannot be hit or pushed; it is seen from far away
	@Override public boolean damage(DamageSource source, float amount) { return false; }
	@Override public boolean isPushable() { return false; }
	@Override public boolean canHit() { return false; }
	@Override public boolean shouldRender(double distance) { return distance < 2048.0 * 2048.0; }
	@Override public boolean isImmuneToExplosion(net.minecraft.world.explosion.Explosion explosion) { return true; }

	@Override public void remove(RemovalReason reason) { ALL.remove(this); super.remove(reason); }

	// ---- the radius from the mass: the same rules as in the Bedrock mod ----
	public void updateRadius() {
		Kind k = kind(); float r; int lvl;
		if (k.type == Kind.Type.HOLE) {
			lvl = (int) MathHelper.clamp((mass - k.mass) / Physics.BLOCKS_PER_LEVEL, -200, 400);
			r = (float) Math.max(3, k.r0 + Math.min(lvl, 100) + 0.05 * Math.max(lvl - 100, 0));
		} else if (k.type == Kind.Type.STAR) {
			lvl = (int) MathHelper.clamp(eaten / Physics.BLOCKS_PER_LEVEL, 0, 100);
			r = (float) (k.r0 + 5 * Math.min(lvl, 20) + 0.25 * Math.max(lvl - 20, 0));
		} else { lvl = 0; r = k.r0; }
		if (Math.abs(r - radius()) > 0.01f) this.dataTracker.set(RADIUS, r);
		if (lvl != level()) this.dataTracker.set(LEVEL, lvl);
	}

	@Override public void tick() {
		super.tick();
		if (this.getWorld().isClient) return;
		ALL.add(this);
		Physics.tick(this, (ServerWorld) this.getWorld());
	}

	public int seed() { return seed; }

	public void say(String msg) {
		for (ServerPlayerEntity p : ((ServerWorld) getWorld()).getPlayers()) if (p.squaredDistanceTo(this) < 600 * 600) p.sendMessage(Text.literal(msg), false);
	}
}
