package kosmos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * A big blast (collisions of stars, supernovae: 50..150 blocks): the sphere is carved layer by layer over several
 * ticks, so the server does not freeze; everything living inside is hurt and thrown away.
 */
public final class Blast {
	private Blast() { }
	static final int PER_TICK = 12000;      // blocks checked per tick
	private static final List<Job> JOBS = new ArrayList<>();

	static final class Job { ServerWorld w; Vec3d c; int r; int y; Entity src; }

	public static void start(ServerWorld w, Vec3d c, double r, Entity src) {
		Job j = new Job(); j.w = w; j.c = c; j.r = (int) r; j.y = -j.r; j.src = src; JOBS.add(j);
		for (Entity e : w.getOtherEntities(src, new Box(c, c).expand(r * 1.5), x -> !(x instanceof SpaceBody))) {
			if (e instanceof PlayerEntity p && (p.isCreative() || p.isSpectator() || Physics.IMMUNE.contains(p.getUuid()))) continue;
			double d = e.getPos().distanceTo(c); if (d > r * 1.5) continue;
			if (e instanceof LivingEntity le) le.damage(w.getDamageSources().explosion(null, null), (float) (d < r ? 200 : 40 * (1.5 - d / r)));
			Vec3d away = e.getPos().subtract(c).normalize().multiply(2.5 * (1 - d / (r * 1.5)) + 0.5); e.setVelocity(away); e.velocityModified = true;
		}
	}

	public static void tick(ServerWorld w) {
		for (Iterator<Job> it = JOBS.iterator(); it.hasNext(); ) {
			Job j = it.next(); if (j.w != w) continue;
			int budget = PER_TICK; BlockPos.Mutable m = new BlockPos.Mutable();
			while (budget > 0 && j.y <= j.r) {
				int ry = (int) Math.sqrt(Math.max(0, j.r * j.r - j.y * j.y));
				int Y = (int) j.c.y + j.y;
				if (Y >= w.getBottomY() && Y < w.getTopY()) {
					for (int dx = -ry; dx <= ry; dx++) for (int dz = -ry; dz <= ry; dz++) {
						if (dx * dx + dz * dz > ry * ry) continue;
						// the edge is ragged, like a real crater
						if (dx * dx + dz * dz > (ry - 3) * (ry - 3) && w.random.nextInt(3) == 0) continue;
						m.set((int) j.c.x + dx, Y, (int) j.c.z + dz);
						if (!w.isChunkLoaded(m)) continue;
						BlockState st = w.getBlockState(m);
						if (st.isAir() || st.getHardness(w, m) < 0) continue;
						w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16 | 32);
					}
				}
				budget -= (2 * ry + 1) * (2 * ry + 1);
				j.y++;
			}
			if (j.y > j.r) it.remove();
		}
	}
}
