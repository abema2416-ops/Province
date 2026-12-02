package kosmos.client;

import kosmos.Kind;
import kosmos.SpaceBody;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * v50: VOXEL bodies, as in the Bedrock mod: a sphere of cubes with the real map of the planet (or the surface of the
 * star) on every cube face, in 7 levels of detail — 64, 32, 16, 8, 4, 2 and 1 cubes across — chosen from the size of
 * the body on the screen: the farther, the simpler, a single cube at the very end. Around them: a glowing corona,
 * the accretion disk and the photon ring of a black hole, jets of a quasar, beams of a pulsar, the rings of Saturn.
 */
public class BodyRenderer extends EntityRenderer<SpaceBody> {
	static final int FULL = LightmapTextureManager.MAX_LIGHT_COORDINATE;
	static Identifier t(String n) { return Identifier.of("kosmos", "textures/entity/" + n + ".png"); }
	static final Identifier WHITE = t("white"), GLOW = t("glow"), DISK = t("disk"), PHOTON = t("photon"), BEAM = t("beam"), RING = t("ring_saturn"), SWIRL = t("wormhole_swirl");

	public BodyRenderer(EntityRendererFactory.Context ctx) { super(ctx); this.shadowRadius = 0; }

	@Override public Identifier getTexture(SpaceBody e) { return t(e.kind().texture); }
	@Override public boolean shouldRender(SpaceBody e, Frustum f, double x, double y, double z) { return true; }

	@Override public void render(SpaceBody e, float yaw, float td, MatrixStack ms, VertexConsumerProvider vcp, int light) {
		Kind k = e.kind(); float R = e.radius(), time = e.age + td;
		double dist = Math.sqrt(this.dispatcher.camera.getPos().squaredDistanceTo(e.getPos()));
		int seg = dist > 900 ? 16 : dist > 400 ? 24 : 40;
		int N = lod(R, dist);                                            // cubes across the body
		org.joml.Vector3f eye = new org.joml.Vector3f((float) (this.dispatcher.camera.getPos().x - e.getX()), (float) (this.dispatcher.camera.getPos().y - e.getY()), (float) (this.dispatcher.camera.getPos().z - e.getZ()));
		int c = k.color, cr = (c >> 16) & 255, cg = (c >> 8) & 255, cb = c & 255;
		ms.push();
		switch (k.type) {
			case HOLE -> {
				// the shadow: an absolutely black sphere
				voxels(ms, vcp.getBuffer(RenderLayer.getEntitySolid(WHITE)), R, N, 0, 0, 0, 255, FULL, eye);
				// the photon ring and the glow of hot gas, always facing the eye
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(PHOTON)), R * 1.35f, 255, 220, 170, 255);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 3.2f, 255, 120, 40, 150);
				// the accretion disk: tilted, turning, hottest inside
				ms.push(); ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(12 + (e.getId() % 7) * 3)); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(time * 1.5f));
				ring(ms, vcp.getBuffer(RenderLayer.getEntityTranslucentEmissive(DISK)), R * 1.6f, R * 4.2f, seg * 2, 255, 200, 140, 235);
				ms.pop();
				if (e.level() >= 100) jets(ms, vcp, R, time);
			}
			case STAR, DWARF -> {
				float spin = time * 0.15f;
				ms.push(); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin));
				voxels(ms, vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(getTexture(e))), R, N, 255, 255, 255, 255, FULL, null);
				ms.pop();
				float pulse = 1 + 0.03f * MathHelper.sin(time * 0.08f);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 2.0f * pulse, cr, cg, cb, 255);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 3.6f, cr, cg, cb, 110);
			}
			case NEUTRON, MAGNETAR -> {
				voxels(ms, vcp.getBuffer(RenderLayer.getEntitySolid(WHITE)), R, N, cr, cg, cb, 255, FULL, eye);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 6f, cr, cg, cb, 255);
				// the pulsar beams sweep the sky
				ms.push(); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(time * (k.type == Kind.Type.MAGNETAR ? 6 : 18))); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(25));
				beam(ms, vcp.getBuffer(RenderLayer.getEyes(BEAM)), R * 0.8f, R * 40, cr, cg, cb, 200);
				ms.pop();
			}
			case WHITE_HOLE -> {
				voxels(ms, vcp.getBuffer(RenderLayer.getEntitySolid(WHITE)), R, N, 255, 255, 255, 255, FULL, eye);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 4f, 255, 255, 255, 255);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 8f, 200, 220, 255, 120);
			}
			case WORMHOLE -> {
				ms.push(); ms.multiply(this.dispatcher.getRotation()); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(time * 4));
				quad(ms, vcp.getBuffer(RenderLayer.getEntityTranslucentEmissive(SWIRL)), R * 1.6f, 255, 255, 255, 255);
				ms.pop();
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 3f, 120, 180, 255, 160);
			}
			case PLANET -> {
				ms.push(); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(k == Kind.URANUS ? 82 : 20)); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(time * 0.05f));
				int L = Math.max(light, LightmapTextureManager.pack(9, 15));
				voxels(ms, vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(getTexture(e))), R, N, 255, 255, 255, 255, L, null);
				ms.pop();
				if (k == Kind.SATURN) {
					ms.push(); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(20));
					ring(ms, vcp.getBuffer(RenderLayer.getEntityTranslucent(RING)), R * 1.25f, R * 2.25f, seg * 2, 255, 255, 255, 230);
					ms.pop();
				}
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 1.15f, cr, cg, cb, 60);   // a thin atmosphere
			}
		}
		ms.pop();
		super.render(e, yaw, td, ms, vcp, light);
	}

	// ---- the voxel sphere ----
	static final float TH = 0.109f;                                    // angular radius from which the 64-cube sphere is drawn
	/** cubes across the body from its angular radius on the screen: each level is drawn while a cube is ≥ ~3 pixels */
	static int lod(float R, double dist) {
		double th = R / Math.max(dist, 1);
		int n = 64; double t = TH;
		while (n > 1 && th < t) { n >>= 1; t *= 0.5; }
		return n;
	}
	/** the faces of a voxel sphere of n cubes across (radius 1): per face 4 corners × (x, y, z, u, v) and the normal */
	static final java.util.Map<Integer, float[]> CACHE = new java.util.HashMap<>();
	static float[] faces(int n) {
		return CACHE.computeIfAbsent(n, nn -> {
			float Rp = nn <= 4 ? 0.886f : 1f, s = 2 * Rp / nn;
			boolean[][][] in = new boolean[nn][nn][nn];
			for (int i = 0; i < nn; i++) for (int j = 0; j < nn; j++) for (int k = 0; k < nn; k++) {
				float x = (i + 0.5f) * s - Rp, y = (j + 0.5f) * s - Rp, z = (k + 0.5f) * s - Rp;
				in[i][j][k] = nn <= 2 || x * x + y * y + z * z <= Rp * Rp;
			}
			int[][] D = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
			java.util.ArrayList<float[]> out = new java.util.ArrayList<>();
			for (int i = 0; i < nn; i++) for (int j = 0; j < nn; j++) for (int k = 0; k < nn; k++) {
				if (!in[i][j][k]) continue;
				for (int[] d : D) {
					int a = i + d[0], b = j + d[1], c = k + d[2];
					if (a >= 0 && b >= 0 && c >= 0 && a < nn && b < nn && c < nn && in[a][b][c]) continue;
					float x0 = i * s - Rp, y0 = j * s - Rp, z0 = k * s - Rp, x1 = x0 + s, y1 = y0 + s, z1 = z0 + s;
					float[][] q;
					if (d[0] != 0) { float x = d[0] > 0 ? x1 : x0; q = new float[][] { { x, y0, z0 }, { x, y1, z0 }, { x, y1, z1 }, { x, y0, z1 } }; }
					else if (d[1] != 0) { float y = d[1] > 0 ? y1 : y0; q = new float[][] { { x0, y, z0 }, { x1, y, z0 }, { x1, y, z1 }, { x0, y, z1 } }; }
					else { float z = d[2] > 0 ? z1 : z0; q = new float[][] { { x0, y0, z }, { x1, y0, z }, { x1, y1, z }, { x0, y1, z } }; }
					// counter-clockwise seen from outside
					float ux = q[1][0] - q[0][0], uy = q[1][1] - q[0][1], uz = q[1][2] - q[0][2], vx = q[2][0] - q[0][0], vy = q[2][1] - q[0][1], vz = q[2][2] - q[0][2];
					float cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
					if (cx * d[0] + cy * d[1] + cz * d[2] < 0) { float[] tmp = q[1]; q[1] = q[3]; q[3] = tmp; }
					// the map: every corner takes the longitude / latitude of its own direction (east to the right seen from outside)
					float fx = (x0 + x1) / 2 + d[0] * s / 2, fy = (y0 + y1) / 2 + d[1] * s / 2, fz = (z0 + z1) / 2 + d[2] * s / 2;
					float uc = (float) ((Math.atan2(fx, fz) + Math.PI) / (2 * Math.PI));
					float[] f = new float[23];
					for (int m = 0; m < 4; m++) {
						float px = q[m][0], py = q[m][1], pz = q[m][2], len = (float) Math.sqrt(px * px + py * py + pz * pz);
						float u = (float) ((Math.atan2(px, pz) + Math.PI) / (2 * Math.PI)), v = (float) (0.5 - Math.asin(Math.max(-1, Math.min(1, py / Math.max(len, 1e-6f)))) / Math.PI);
						if (u - uc > 0.5f) u -= 1; else if (u - uc < -0.5f) u += 1;
						f[m * 5] = px; f[m * 5 + 1] = py; f[m * 5 + 2] = pz; f[m * 5 + 3] = u; f[m * 5 + 4] = v;
					}
					f[20] = d[0]; f[21] = d[1]; f[22] = d[2];
					out.add(f);
				}
			}
			float[] all = new float[out.size() * 23];
			for (int m = 0; m < out.size(); m++) System.arraycopy(out.get(m), 0, all, m * 23, 23);
			return all;
		});
	}
	/** draws the voxel sphere of radius R; faces turned away from the eye are skipped */
	static void voxels(MatrixStack ms, VertexConsumer vc, float R, int n, int r, int g, int b, int a, int light, org.joml.Vector3f eye) {
		float[] F = faces(n); MatrixStack.Entry en = ms.peek();
		for (int o = 0; o < F.length; o += 23) {
			float nx = F[o + 20], ny = F[o + 21], nz = F[o + 22];
			if (eye != null && (eye.x - F[o] * R) * nx + (eye.y - F[o + 1] * R) * ny + (eye.z - F[o + 2] * R) * nz < 0) continue;
			for (int m = 0; m < 4; m++) v(vc, en, F[o + m * 5] * R, F[o + m * 5 + 1] * R, F[o + m * 5 + 2] * R, r, g, b, a, F[o + m * 5 + 3], F[o + m * 5 + 4], light, nx, ny, nz);
		}
	}

	// ---- shapes ----
	static void v(VertexConsumer vc, MatrixStack.Entry en, float x, float y, float z, int r, int g, int b, int a, float u, float vv, int light, float nx, float ny, float nz) {
		vc.vertex(en, x, y, z).color(r, g, b, a).texture(u, vv).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(en, nx, ny, nz);
	}

	/** a UV sphere; the texture is an equirectangular map in the rectangle u0..u1, v0..v1 */
	static void sphere(MatrixStack ms, VertexConsumer vc, float R, int seg, int r, int g, int b, int a, float u0, float v0, float u1, float v1, int light, int lit) {
		MatrixStack.Entry en = ms.peek(); int rows = seg / 2;
		for (int i = 0; i < rows; i++) {
			float th0 = (float) Math.PI * i / rows, th1 = (float) Math.PI * (i + 1) / rows;
			for (int j = 0; j < seg; j++) {
				float ph0 = (float) (2 * Math.PI) * j / seg, ph1 = (float) (2 * Math.PI) * (j + 1) / seg;
				float[][] p = { pt(th0, ph0), pt(th1, ph0), pt(th1, ph1), pt(th0, ph1) };
				float[][] uv = { { j / (float) seg, i / (float) rows }, { j / (float) seg, (i + 1) / (float) rows }, { (j + 1) / (float) seg, (i + 1) / (float) rows }, { (j + 1) / (float) seg, i / (float) rows } };
				for (int q = 0; q < 4; q++) v(vc, en, p[q][0] * R, p[q][1] * R, p[q][2] * R, r, g, b, a, u0 + (u1 - u0) * uv[q][0], v0 + (v1 - v0) * uv[q][1], light, p[q][0], p[q][1], p[q][2]);
			}
		}
	}
	static float[] pt(float th, float ph) { float s = MathHelper.sin(th); return new float[] { s * MathHelper.cos(ph), MathHelper.cos(th), s * MathHelper.sin(ph) }; }

	/** a flat ring in the XZ plane, seen from both sides */
	static void ring(MatrixStack ms, VertexConsumer vc, float r0, float r1, int seg, int r, int g, int b, int a) {
		MatrixStack.Entry en = ms.peek();
		for (int j = 0; j < seg; j++) {
			float a0 = (float) (2 * Math.PI) * j / seg, a1 = (float) (2 * Math.PI) * (j + 1) / seg;
			float c0 = MathHelper.cos(a0), s0 = MathHelper.sin(a0), c1 = MathHelper.cos(a1), s1 = MathHelper.sin(a1);
			float u0 = j / (float) seg, u1 = (j + 1) / (float) seg;
			v(vc, en, c0 * r0, 0, s0 * r0, r, g, b, a, u0, 0, FULL, 0, 1, 0); v(vc, en, c0 * r1, 0, s0 * r1, r, g, b, a, u0, 1, FULL, 0, 1, 0);
			v(vc, en, c1 * r1, 0, s1 * r1, r, g, b, a, u1, 1, FULL, 0, 1, 0); v(vc, en, c1 * r0, 0, s1 * r0, r, g, b, a, u1, 0, FULL, 0, 1, 0);
			v(vc, en, c1 * r0, 0, s1 * r0, r, g, b, a, u1, 0, FULL, 0, -1, 0); v(vc, en, c1 * r1, 0, s1 * r1, r, g, b, a, u1, 1, FULL, 0, -1, 0);
			v(vc, en, c0 * r1, 0, s0 * r1, r, g, b, a, u0, 1, FULL, 0, -1, 0); v(vc, en, c0 * r0, 0, s0 * r0, r, g, b, a, u0, 0, FULL, 0, -1, 0);
		}
	}

	void billboard(MatrixStack ms, VertexConsumer vc, float half, int r, int g, int b, int a) {
		ms.push(); ms.multiply(this.dispatcher.getRotation()); quad(ms, vc, half, r, g, b, a); ms.pop();
	}
	static void quad(MatrixStack ms, VertexConsumer vc, float h, int r, int g, int b, int a) {
		MatrixStack.Entry en = ms.peek();
		v(vc, en, -h, -h, 0, r, g, b, a, 0, 1, FULL, 0, 0, 1); v(vc, en, h, -h, 0, r, g, b, a, 1, 1, FULL, 0, 0, 1);
		v(vc, en, h, h, 0, r, g, b, a, 1, 0, FULL, 0, 0, 1); v(vc, en, -h, h, 0, r, g, b, a, 0, 0, FULL, 0, 0, 1);
	}
	/** a beam along Y in both directions: two crossed quads */
	static void beam(MatrixStack ms, VertexConsumer vc, float w, float len, int r, int g, int b, int a) {
		for (int s = 0; s < 2; s++) {
			ms.push(); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90 * s)); MatrixStack.Entry en = ms.peek();
			v(vc, en, -w, -len, 0, r, g, b, a, 0, 1, FULL, 0, 0, 1); v(vc, en, w, -len, 0, r, g, b, a, 1, 1, FULL, 0, 0, 1);
			v(vc, en, w, len, 0, r, g, b, a, 1, 0, FULL, 0, 0, 1); v(vc, en, -w, len, 0, r, g, b, a, 0, 0, FULL, 0, 0, 1);
			ms.pop();
		}
	}
	void jets(MatrixStack ms, VertexConsumerProvider vcp, float R, float time) {
		float flick = 0.85f + 0.15f * MathHelper.sin(time * 0.6f);
		beam(ms, vcp.getBuffer(RenderLayer.getEyes(BEAM)), R * 0.35f * flick, R * 12, 170, 200, 255, 230);
	}
}
