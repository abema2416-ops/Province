package kosmos;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** «Космос» for Minecraft Java (Fabric): the bodies, their eggs, the /kosmos command. */
public class Kosmos implements ModInitializer {
	public static final String MOD = "kosmos";
	public static final EntityType<SpaceBody> BODY = Registry.register(Registries.ENTITY_TYPE, Identifier.of(MOD, "space_body"),
		EntityType.Builder.<SpaceBody>create(SpaceBody::new, SpawnGroup.MISC).dimensions(1f, 1f).maxTrackingRange(32).trackingTickInterval(2).makeFireImmune().build("space_body"));
	public static final List<BodyEgg> EGGS = new ArrayList<>();

	@Override public void onInitialize() {
		for (Kind k : Kind.values()) EGGS.add(Registry.register(Registries.ITEM, Identifier.of(MOD, "egg_" + k.id), new BodyEgg(k, new Item.Settings().maxCount(16))));
		Registry.register(Registries.ITEM_GROUP, Identifier.of(MOD, "space"), FabricItemGroup.builder()
			.icon(() -> new ItemStack(EGGS.get(0))).displayName(Text.literal("Космос"))
			.entries((ctx, entries) -> { for (BodyEgg e : EGGS) entries.add(e); }).build());
		ServerTickEvents.END_WORLD_TICK.register(Physics::worldTick);
		CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(CommandManager.literal("kosmos")
			.then(CommandManager.literal("help").executes(Kosmos::help))
			.then(CommandManager.literal("spawn").then(CommandManager.argument("kind", StringArgumentType.word())
				.suggests((c, b) -> CommandSource.suggestMatching(java.util.Arrays.stream(Kind.values()).map(k -> k.id), b))
				.executes(c -> spawnCmd(c, 0))
				.then(CommandManager.argument("height", FloatArgumentType.floatArg(0, 2000)).executes(c -> spawnCmd(c, FloatArgumentType.getFloat(c, "height"))))))
			.then(CommandManager.literal("remove").then(CommandManager.literal("nearest").executes(Kosmos::removeNearest)).then(CommandManager.literal("all").executes(Kosmos::removeAll)))
			.then(CommandManager.literal("list").executes(Kosmos::list))
			.then(CommandManager.literal("gravity").then(CommandManager.argument("x", FloatArgumentType.floatArg(0, 20)).executes(c -> { Physics.GRAVITY = FloatArgumentType.getFloat(c, "x"); return ok(c, "Гравитация ×" + Physics.GRAVITY); })))
			.then(CommandManager.literal("time").then(CommandManager.argument("x", FloatArgumentType.floatArg(0, 1000000)).executes(c -> { Physics.TIMESCALE = FloatArgumentType.getFloat(c, "x"); return ok(c, "Время звёзд ×" + Physics.TIMESCALE); })))
			.then(CommandManager.literal("pause").executes(c -> { Physics.PAUSED = !Physics.PAUSED; return ok(c, Physics.PAUSED ? "Космос на паузе." : "Космос снова живёт."); }))
			.then(CommandManager.literal("immune").executes(c -> { ServerPlayerEntity p = c.getSource().getPlayer(); if (p == null) return 0; boolean on = Physics.IMMUNE.add(p.getUuid()); if (!on) Physics.IMMUNE.remove(p.getUuid()); return ok(c, on ? "Защита включена: космос вас не трогает." : "Защита выключена."); }))
			.then(CommandManager.literal("supernova").executes(Kosmos::supernova))
		));
	}

	public static SpaceBody spawn(ServerWorld w, Kind k, double x, double y, double z) {
		SpaceBody b = new SpaceBody(BODY, w);
		b.setKind(k); b.refreshPositionAndAngles(x, y, z, 0, 0); b.updateRadius();
		w.spawnEntity(b); return b;
	}

	static int ok(CommandContext<ServerCommandSource> c, String msg) { c.getSource().sendFeedback(() -> Text.literal(msg), false); return 1; }

	static int help(CommandContext<ServerCommandSource> c) {
		return ok(c, "КОСМОС\n/kosmos spawn <объект> [высота] — призвать (black_hole, titan_hole, sun, star, star_red, red_giant, neutron_star, magnetar, planet_earth …)\n"
			+ "/kosmos remove nearest|all — убрать\n/kosmos list — что есть рядом\n/kosmos gravity <x> — сила притяжения\n/kosmos time <x> — скорость жизни звёзд (1 = как в Bedrock)\n"
			+ "/kosmos pause — пауза\n/kosmos immune — защита для себя\n/kosmos supernova — взорвать ближайшую звезду\nЯйца всех объектов — во вкладке «Космос».");
	}

	static int spawnCmd(CommandContext<ServerCommandSource> c, float h) {
		Kind k = Kind.find(StringArgumentType.getString(c, "kind"));
		if (k == null) { c.getSource().sendError(Text.literal("Нет такого объекта. Подсказка: нажмите Tab.")); return 0; }
		Vec3d p = c.getSource().getPosition(); double lift = h > 0 ? h : Math.max(70, k.r0 + (k.heat > 0 ? Physics.HEAT_ZONE : 10) + 10);
		spawn(c.getSource().getWorld(), k, p.x, p.y + lift, p.z);
		return ok(c, k.nameRu + ": появилась в " + (int) lift + " блоках над вами.");
	}

	static SpaceBody nearest(CommandContext<ServerCommandSource> c) {
		Vec3d p = c.getSource().getPosition();
		return Physics.bodiesIn(c.getSource().getWorld()).stream().min(Comparator.comparingDouble(b -> b.getPos().squaredDistanceTo(p))).orElse(null);
	}

	static int removeNearest(CommandContext<ServerCommandSource> c) { SpaceBody b = nearest(c); if (b == null) return ok(c, "Рядом ничего нет."); String n = b.kind().nameRu; b.discard(); return ok(c, "Убрано: " + n + "."); }
	static int removeAll(CommandContext<ServerCommandSource> c) { int n = 0; for (SpaceBody b : Physics.bodiesIn(c.getSource().getWorld())) { b.discard(); n++; } return ok(c, "Убрано объектов: " + n + "."); }

	static int list(CommandContext<ServerCommandSource> c) {
		Vec3d p = c.getSource().getPosition(); StringBuilder s = new StringBuilder();
		List<SpaceBody> bs = Physics.bodiesIn(c.getSource().getWorld()); bs.sort(Comparator.comparingDouble(b -> b.getPos().squaredDistanceTo(p)));
		for (SpaceBody b : bs) {
			Kind k = b.kind(); double life = k.lifeDays > 0 ? Math.max(0, k.lifeDays - b.life / Physics.DAY) : -1;
			s.append("\n• ").append(k.nameRu).append(": ").append((int) b.getPos().distanceTo(p)).append(" бл., радиус ").append((int) b.radius())
				.append(", масса ").append((long) b.mass).append(life >= 0 ? ", жить ещё " + (int) life + " дн." : "");
		}
		return ok(c, bs.isEmpty() ? "В этом мире нет космических тел." : "Тела (" + bs.size() + "):" + s);
	}

	static int supernova(CommandContext<ServerCommandSource> c) {
		SpaceBody b = nearest(c); if (b == null || !b.kind().isStar()) return ok(c, "Рядом нет звезды.");
		Physics.supernova(b, c.getSource().getWorld(), 120, null, "Сверхновая по вашей команде!"); return 1;
	}
}
