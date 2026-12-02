package kosmos;

import java.util.HashMap;
import java.util.Map;

/**
 * Every kind of space body, with the same numbers as the Bedrock mod v48:
 * radius R (blocks), gravity reach, heat zone, mass, life (game days), and what it becomes at the end.
 */
public enum Kind {
	// black holes: R = M / 1000 (Schwarzschild in this world)
	BLACK_HOLE("black_hole", "Чёрная дыра", Type.HOLE, 25, 1000, 0, 25000, 0, Fate.NONE, "black_hole", 0x000000),
	TITAN_HOLE("titan_hole", "Титаническая чёрная дыра", Type.HOLE, 75, 1500, 0, 75000, 0, Fate.NONE, "titan_hole", 0x000000),
	// stars
	RED_DWARF("star_red", "Красный карлик", Type.STAR, 8, 35, 55, 10000, 3650, Fate.WHITE_DWARF, "star_red", 0xff6a3a),
	BROWN_DWARF("brown_dwarf", "Коричневый карлик", Type.STAR, 5, 30, 8, 6000, 100000, Fate.NONE, "brown_dwarf", 0x8a4a2a),
	ORANGE_DWARF("orange_dwarf", "Оранжевый карлик", Type.STAR, 12, 45, 75, 15000, 2500, Fate.RED_GIANT, "orange_dwarf", 0xffa040),
	STAR("star", "Жёлтая звезда", Type.STAR, 16, 60, 100, 25000, 1500, Fate.RED_GIANT, "star", 0xfff0a0),
	SUN("sun", "Солнце", Type.STAR, 60, 150, 260, 100000, 1000, Fate.RED_GIANT, "sun", 0xffe080),
	WHITE_STAR("white_star", "Белая звезда", Type.STAR, 22, 85, 140, 40000, 400, Fate.RED_GIANT, "white_star", 0xf4f6ff),
	BLUE_GIANT("star_blue", "Голубой гигант", Type.STAR, 29, 110, 180, 60000, 100, Fate.RED_SUPERGIANT, "star_blue", 0x8ab4ff),
	RED_GIANT("red_giant", "Красный гигант", Type.STAR, 125, 250, 400, 150000, 60, Fate.SUPERNOVA_OR_DWARF, "red_giant", 0xff5030),
	RED_SUPERGIANT("red_supergiant", "Красный сверхгигант", Type.STAR, 200, 300, 520, 250000, 2, Fate.SUPERNOVA, "red_supergiant", 0xff4020),
	BLUE_SUPERGIANT("blue_supergiant", "Голубой сверхгигант", Type.STAR, 45, 150, 250, 200000, 20, Fate.WOLF_RAYET, "blue_supergiant", 0x6a9aff),
	WOLF_RAYET("wolf_rayet", "Звезда Вольфа — Райе", Type.STAR, 35, 130, 220, 120000, 8, Fate.HYPERNOVA, "wolf_rayet", 0xb0c8ff),
	PROTOSTAR("protostar", "Протозвезда", Type.STAR, 14, 55, 70, 20000, 2, Fate.MAIN_SEQUENCE, "protostar", 0xffb070),
	WHITE_DWARF("white_dwarf", "Белый карлик", Type.DWARF, 4, 30, 20, 30000, 3000, Fate.NONE, "white_dwarf", 0xe8f0ff),
	// remnants and oddities
	NEUTRON("neutron_star", "Нейтронная звезда", Type.NEUTRON, 3, 90, 0, 40000, 4000, Fate.NONE, "neutron_star", 0x9ad0ff),
	MAGNETAR("magnetar", "Магнетар", Type.MAGNETAR, 4, 400, 0, 40000, 400, Fate.NEUTRON, "magnetar", 0xc080ff),
	WHITE_HOLE("white_hole", "Белая дыра", Type.WHITE_HOLE, 10, 300, 0, 30000, 0, Fate.NONE, "white_hole", 0xffffff),
	WORMHOLE("wormhole", "Червоточина", Type.WORMHOLE, 8, 60, 0, 10000, 0, Fate.NONE, "wormhole", 0x80c0ff),
	// planets (they pull within 40 blocks of their surface and do not eat)
	MERCURY("planet_mercury", "Меркурий", Type.PLANET, 26, 66, 0, 2000, 0, Fate.NONE, "planet_mercury", 0x9a9088),
	VENUS("planet_venus", "Венера", Type.PLANET, 44, 84, 0, 4000, 0, Fate.NONE, "planet_venus", 0xe8c880),
	EARTH("planet_earth", "Земля", Type.PLANET, 49, 89, 0, 5000, 0, Fate.NONE, "planet_earth", 0x4a80c8),
	MOON("planet_moon", "Луна", Type.PLANET, 21, 61, 0, 1500, 0, Fate.NONE, "planet_moon", 0xb8b8b8),
	MARS("planet_mars", "Марс", Type.PLANET, 33, 73, 0, 3000, 0, Fate.NONE, "planet_mars", 0xc8603a),
	JUPITER("planet_jupiter", "Юпитер", Type.PLANET, 129, 169, 0, 15000, 0, Fate.NONE, "planet_jupiter", 0xd8b890),
	SATURN("planet_saturn", "Сатурн", Type.PLANET, 108, 148, 0, 12000, 0, Fate.NONE, "planet_saturn", 0xe8d8a8),
	URANUS("planet_uranus", "Уран", Type.PLANET, 77, 117, 0, 8000, 0, Fate.NONE, "planet_uranus", 0x9ad8e8),
	NEPTUNE("planet_neptune", "Нептун", Type.PLANET, 75, 115, 0, 8000, 0, Fate.NONE, "planet_neptune", 0x4a6ad8);

	public enum Type { HOLE, STAR, DWARF, NEUTRON, MAGNETAR, WHITE_HOLE, WORMHOLE, PLANET }
	public enum Fate { NONE, WHITE_DWARF, RED_GIANT, RED_SUPERGIANT, SUPERNOVA, SUPERNOVA_OR_DWARF, WOLF_RAYET, HYPERNOVA, MAIN_SEQUENCE, NEUTRON }

	public final String id, nameRu, texture;
	public final Type type;
	public final float r0, reach, heat, mass, lifeDays;
	public final Fate fate;
	public final int color;

	Kind(String id, String nameRu, Type type, float r0, float reach, float heat, float mass, float lifeDays, Fate fate, String texture, int color) {
		this.id = id; this.nameRu = nameRu; this.type = type; this.r0 = r0; this.reach = reach; this.heat = heat; this.mass = mass;
		this.lifeDays = lifeDays; this.fate = fate; this.texture = texture; this.color = color;
	}

	public boolean isStar() { return type == Type.STAR || type == Type.DWARF; }
	public boolean eats() { return type == Type.HOLE || type == Type.STAR || type == Type.NEUTRON || type == Type.MAGNETAR || type == Type.DWARF; }

	private static final Map<String, Kind> BY_ID = new HashMap<>();
	static { for (Kind k : values()) BY_ID.put(k.id, k); }
	public static Kind byId(String id) { Kind k = BY_ID.get(id); return k == null ? BLACK_HOLE : k; }
	public static Kind find(String id) { return BY_ID.get(id); }
}
