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
 * Round bodies instead of boxes: a smooth sphere with the map of the planet or the surface of the star, a glowing corona,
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
		int c = k.color, cr = (c >> 16) & 255, cg = (c >> 8) & 255, cb = c & 255;
		ms.push();
		switch (k.type) {
			case HOLE -> {
				// the shadow: an absolutely black sphere
				sphere(ms, vcp.getBuffer(RenderLayer.getEntitySolid(WHITE)), R, seg, 0, 0, 0, 255, 0, 0, 1, 1, FULL, 0);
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
				sphere(ms, vcp.getBuffer(RenderLayer.getEntityTranslucentEmissive(getTexture(e))), R, seg, 255, 255, 255, 255, 0, 0, 1, 64f / 72f, FULL, 0);
				ms.pop();
				float pulse = 1 + 0.03f * MathHelper.sin(time * 0.08f);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 2.0f * pulse, cr, cg, cb, 255);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 3.6f, cr, cg, cb, 110);
			}
			case NEUTRON, MAGNETAR -> {
				sphere(ms, vcp.getBuffer(RenderLayer.getEntitySolid(WHITE)), R, seg, cr, cg, cb, 255, 0, 0, 1, 1, FULL, 0);
				billboard(ms, vcp.getBuffer(RenderLayer.getEyes(GLOW)), R * 6f, cr, cg, cb, 255);
				// the pulsar beams sweep the sky
				ms.push(); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(time * (k.type == Kind.Type.MAGNETAR ? 6 : 18))); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(25));
				beam(ms, vcp.getBuffer(RenderLayer.getEyes(BEAM)), R * 0.8f, R * 40, cr, cg, cb, 200);
				ms.pop();
			}
			case WHITE_HOLE -> {
				sphere(ms, vcp.getBuffer(RenderLayer.getEntitySolid(WHITE)), R, seg, 255, 255, 255, 255, 0, 0, 1, 1, FULL, 0);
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
				sphere(ms, vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(getTexture(e))), R, seg, 255, 255, 255, 255, 0, 0, 1, 0.5f, L, 1);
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
