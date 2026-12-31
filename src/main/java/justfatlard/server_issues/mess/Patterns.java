package justfatlard.server_issues.mess;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.Set;

/**
 * The shapes mess and grief leave, found in a {@link Grid}. A match is cleaned only when nothing about it
 * says a builder meant it: no door, bed, stairs, torch or chest within reach, made of what players drop
 * carelessly or what does not belong here. Whatever looks wrong but might be someone's work is left, with
 * where it is, for a person or Claude to judge.
 */
public final class Patterns {
	static final int SHORTEST_PILLAR = 3;
	/** When the reporter says pillar or tower, a stub of two counts too. */
	static final int SHORTEST_NAMED_PILLAR = 2;
	/** A post of anything but what players drop may be a builder's or a village's, so on nothing but its shape it has to stand this high. */
	static final int SHORTEST_CAUTIOUS_PILLAR = 5;
	static final int LARGEST_FLOATING = 64;
	/** This much more of a block close by, where there is next to none further out, is a patch of the land's own: a ruined portal's netherrack. */
	static final int PATCH = 40;
	static final int PATCH_REACH = 7;
	/** Nothing in a patch stands this high by itself. */
	static final int TALLER_THAN_A_PATCH = 10;
	static final int LARGEST_SPLOTCH = 64;
	/** A block the reporter named but nothing else marks as mess is cleaned only in specks this small. */
	static final int LARGEST_NAMED_SPECK = 4;
	static final int MOST_SPILL_SOURCES = 8;
	static final int LARGEST_SPILL = 512;
	static final int MOST_CLEANED = 4096;
	static final int BUILD_REACH = 2;
	/** A village sets cobblestone, plain and mossy, one at a time into the ground its paths cross. */
	private static final String LAID_PATH = "minecraft:dirt_path";
	private static final String FIELD = "farmland";
	/** Half a clump must face open air: natural blobs sit buried in stone, dropped blocks sit out in the open. */
	static final double LEAST_EXPOSED = 0.5;

	private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
	private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
	private static final int[][] AROUND = around();

	private final Grid grid;
	private final boolean pillarsNamed;
	/** Far from the reporter: every pillar has to pass what a plank one does. */
	private final boolean far;
	private final boolean[] taken;
	private final boolean[] pointedAt;
	private final List<Findings.Group> cleaned = new ArrayList<>();
	private final List<Findings.Group> left = new ArrayList<>();
	private int cleanedCount;

	private Patterns(Grid grid, boolean pillarsNamed, boolean far) {
		this.grid = grid;
		this.pillarsNamed = pillarsNamed;
		this.far = far;
		this.taken = new boolean[grid.size()];
		this.pointedAt = new boolean[grid.size()];
	}

	/** @param pillarsNamed the reporter spoke of pillars or towers */
	public static Findings find(Grid grid, boolean pillarsNamed) {
		Patterns patterns = new Patterns(grid, pillarsNamed, false);
		patterns.tnt();
		patterns.pillars();
		patterns.spills();
		patterns.floating();
		patterns.splotches();
		// Cleaning a splotch can leave what stood on it hanging, and the fire that burned on it.
		patterns.floating();
		patterns.fire();
		return new Findings(List.copyOf(patterns.cleaned), List.copyOf(patterns.left));
	}

	/** The pillars alone, further out than the reporter stood: only tall ones holding nothing up are cleaned. */
	static Findings farPillars(Grid grid) {
		Patterns patterns = new Patterns(grid, false, true);
		patterns.pillars();
		return new Findings(List.copyOf(patterns.cleaned), List.copyOf(patterns.left));
	}

	private void fire() {
		List<Integer> burning = new ArrayList<>();
		for (int i = 0; i < grid.size(); i++) {
			Trait trait = grid.at(i);
			if (trait == null || !trait.fire()) continue;
			int x = grid.x(i), y = grid.y(i), z = grid.z(i);
			Trait below = grid.at(x, y - 1, z);
			// It never spreads, and only burns where it was set or made.
			if (trait.id().endsWith("soul_fire") && !gone(x, y - 1, z)) continue;
			if (below != null && below.keepsFire() && !gone(x, y - 1, z)) continue;
			burning.add(i);
		}
		if (!burning.isEmpty()) take(new Findings.Group("fire", "fires", cells(burning)));
	}

	private void tnt() {
		List<Integer> loose = new ArrayList<>();
		List<Integer> wired = new ArrayList<>();
		for (int i = 0; i < grid.size(); i++) {
			Trait trait = grid.at(i);
			if (trait == null || !trait.tnt()) continue;
			(nearBuild(List.of(i)) ? wired : loose).add(i);
		}
		if (!loose.isEmpty()) take(new Findings.Group("TNT", "TNT", cells(loose)));
		if (!wired.isEmpty()) leave(new Findings.Group("TNT beside redstone or a build", "TNT beside redstone or a build", cells(wired)));
	}

	/**
	 * One block wide, nothing beside it on any side, standing three or more high: towering up and leaving it.
	 * One that runs out of the box is followed to its ends: cut off there, the rest of a tall one would be left
	 * standing, and a door or a torch on the part out of sight would not say that somebody meant it.
	 * One of planks counts wherever it stands, foreign or not, but may be a builder's post.
	 */
	private void pillars() {
		int shortest = pillarsNamed ? SHORTEST_NAMED_PILLAR : SHORTEST_PILLAR;
		for (int x = 0; x < grid.sx; x++) {
			for (int z = 0; z < grid.sz; z++) {
				List<Integer> run = new ArrayList<>();
				for (int y = 0; y <= grid.sy; y++) {
					if (y < grid.sy && pillarPart(x, y, z)) {
						run.add(grid.index(x, y, z));
						continue;
					}
					if (!run.isEmpty()) {
						if (grid.y(run.getFirst()) == 0) {
							for (int below = -1; pillarPart(x, below, z); below--) run.addFirst(grid.index(x, below, z));
						}
						if (y == grid.sy) {
							for (int above = grid.sy; pillarPart(x, above, z); above++) run.add(grid.index(x, above, z));
						}
					}
					if (run.size() >= shortest) pillar(run);
					run.clear();
				}
			}
		}
	}

	private void pillar(List<Integer> run) {
		List<Integer> whole = withSidesteps(run);
		boolean cautious = far || whole.stream().map(this::there).anyMatch(trait -> !trait.junk() && !trait.named());
		if (cautious && tall(whole) < (pillarsNamed ? SHORTEST_PILLAR : SHORTEST_CAUTIOUS_PILLAR)) return;
		String name = commonest(whole);
		if (nearBuild(whole)) leave(new Findings.Group(a(name) + " pillar by a build", name + " pillars by builds", cells(whole)));
		else if (cautious && holdsSomething(whole)) leave(new Findings.Group(a(name) + " pillar holding something up",
			name + " pillars holding something up", cells(whole)));
		else if (cautious && standsOnAFloor(whole)) leave(new Findings.Group(a(name) + " pillar standing on a floor",
			name + " pillars standing on floors", cells(whole)));
		else if (tall(whole) < TALLER_THAN_A_PATCH && inAPatch(whole)) leave(new Findings.Group(a(name) + " pillar among more of it",
			name + " pillars among more of it", cells(whole)));
		else take(new Findings.Group(a(name) + " pillar", name + " pillars", cells(whole)));
	}

	/**
	 * The run and what carries on from it where the climber stepped to the side: the two blocks side by side
	 * at the step, and the column up or down from there. Anything thicker than that is not one climb, and
	 * the run is taken alone.
	 */
	private List<Integer> withSidesteps(List<Integer> run) {
		Set<Integer> whole = new LinkedHashSet<>(run);
		ArrayDeque<Integer> queue = new ArrayDeque<>(run);
		int foot = grid.y(run.getFirst());
		while (!queue.isEmpty()) {
			int i = queue.poll();
			for (int[] step : AROUND) {
				int x = grid.x(i) + step[0], y = grid.y(i) + step[1], z = grid.z(i) + step[2];
				if (!grid.across(x, z)) continue;
				int next = grid.index(x, y, z);
				if (whole.contains(next) || !pillarPart(x, y, z) && !sidestep(x, y, z)) continue;
				Trait trait = grid.at(x, y, z);
				// A bump in the ground beside the foot is the ground's
				if (y <= foot && !trait.crafted() && !trait.foreign()) continue;
				whole.add(next);
				if (whole.size() > MOST_CLEANED) return List.copyOf(run);
				queue.add(next);
			}
		}
		List<Integer> cells = List.copyOf(whole);
		return cells.size() > 2 * tall(cells) ? List.copyOf(run) : cells;
	}

	/** Brought here, going by the ground further out, but with so much more of it round this that it lies as the land was made. */
	private boolean inAPatch(List<Integer> cells) {
		Trait first = there(cells.getFirst());
		if (!first.foreign() || first.named()) return false;
		boolean earth = earth(first);
		int x = grid.x(cells.getFirst()), y = grid.y(cells.getFirst()), z = grid.z(cells.getFirst()), more = -cells.size();
		for (int dy = -PATCH_REACH; dy <= PATCH_REACH; dy++)
			for (int dz = -PATCH_REACH; dz <= PATCH_REACH; dz++)
				for (int dx = -PATCH_REACH; dx <= PATCH_REACH; dx++) {
					if (!grid.inside(x + dx, y + dy, z + dz)) continue;
					Trait trait = grid.at(x + dx, y + dy, z + dz);
					if (trait != null && (trait.id().equals(first.id()) || earth && earth(trait)) && ++more >= PATCH) return true;
				}
		return false;
	}

	/** Grass is dirt with the sky on it, and a slab of either is still the ground. */
	private static boolean earth(Trait trait) {
		return !trait.open() && (trait.id().contains("dirt") || trait.id().contains("grass_block") || trait.id().contains("grass_slab"));
	}

	private static String a(String name) {
		return ("aeiou".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name;
	}

	private int tall(List<Integer> cells) {
		return cells.stream().mapToInt(grid::y).max().orElseThrow() - cells.stream().mapToInt(grid::y).min().orElseThrow() + 1;
	}

	private boolean pillarPart(int x, int y, int z) {
		return pillarBlock(x, y, z) && closedSides(x, y, z).isEmpty();
	}

	/** One of exactly two side by side, with open air round the pair. */
	private boolean sidestep(int x, int y, int z) {
		if (!pillarBlock(x, y, z)) return false;
		List<int[]> closed = closedSides(x, y, z);
		if (closed.size() != 1) return false;
		int nx = x + closed.getFirst()[0], nz = z + closed.getFirst()[2];
		return pillarBlock(nx, y, nz) && closedSides(nx, y, nz).size() == 1;
	}

	private boolean pillarBlock(int x, int y, int z) {
		Trait trait = grid.at(x, y, z);
		return trait != null && !gone(x, y, z) && !(grid.inside(x, y, z) && pointedAt[grid.index(x, y, z)])
			&& trait.solidBlock() && !trait.marker() && !trait.natural() && (trait.suspect() || trait.crafted());
	}

	private List<int[]> closedSides(int x, int y, int z) {
		List<int[]> closed = new ArrayList<>();
		for (int[] side : SIDES) if (!empty(x + side[0], y, z + side[2])) closed.add(side);
		return closed;
	}

	/** Something other than itself rests on it: a post under a floor or a roof, not a climb. */
	private boolean holdsSomething(List<Integer> cells) {
		Set<Integer> own = Set.copyOf(cells);
		for (int i : cells) {
			int x = grid.x(i), y = grid.y(i) + 1, z = grid.z(i);
			if (!own.contains(grid.index(x, y, z)) && !empty(x, y, z)) return true;
		}
		return false;
	}

	/** Planks, or what was brought here and is not the stuff people drop: a post in a house still going up. */
	private boolean standsOnAFloor(List<Integer> cells) {
		int foot = cells.stream().min(Comparator.comparingInt(grid::y)).orElseThrow();
		Trait below = grid.at(grid.x(foot), grid.y(foot) - 1, grid.z(foot));
		return below != null && below.solidBlock() && (below.crafted() || below.foreign() && !below.junk() && !below.natural());
	}

	/** Also for cells above and below the box. */
	private Trait there(int i) {
		return grid.at(grid.x(i), grid.y(i), grid.z(i));
	}

	/**
	 * Lava or water poured out, not pooled: a few sources with most of it flowing away from them. Natural
	 * springs look the same, so a spill is cleaned only when that fluid does not belong here or was named.
	 */
	private void spills() {
		boolean[] seen = new boolean[grid.size()];
		for (int start = 0; start < grid.size(); start++) {
			Trait first = grid.at(start);
			if (seen[start] || first == null || first.fluid() == Trait.Fluid.NONE) continue;
			Trait.Fluid fluid = first.fluid();
			Body body = flood(start, seen, LARGEST_SPILL, i -> {
				Trait trait = grid.at(i);
				return trait != null && trait.fluid() == fluid;
			}, FACES);
			if (body.edge || body.overflowed) continue;
			int sources = 0;
			boolean foreign = false, named = false;
			for (int i : body.cells) {
				Trait trait = grid.at(i);
				if (trait.source()) sources++;
				foreign |= trait.foreign();
				named |= trait.named();
			}
			int flowing = body.cells.size() - sources;
			if (sources > MOST_SPILL_SOURCES || flowing < 2 * Math.max(1, sources)) continue;
			String what = fluid == Trait.Fluid.LAVA ? "lava" : "water";
			Findings.Group group = new Findings.Group("a " + what + " spill", what + " spills", cells(body.cells));
			if (fluid == Trait.Fluid.WATER && near(body.cells, trait -> trait.id().contains(FIELD))) {
				leave(new Findings.Group("water beside a field", "waters beside fields", group.cells()));
			} else if (fluid == Trait.Fluid.WATER && !named && near(body.cells, trait -> trait.marker() || trait.id().equals(LAID_PATH))) {
				leave(new Findings.Group("water by a build", "waters by builds", group.cells()));
			} else if (foreign || named) take(group);
			else leave(new Findings.Group("a " + what + " fall from " + sources + (sources == 1 ? " source" : " sources")
				+ " that could be a natural spring", what + " falls that could be natural springs", group.cells()));
		}
	}

	/**
	 * Patches of a block that does not belong here, or that the reporter named, sitting out in the open.
	 * Junk is cleaned up to a size; anything else foreign is only pointed at, since a build is foreign too.
	 * What was already left as something else stays left: a tower somebody meant is no splotch. What grows
	 * here too is only ever pointed at, and only when the report does: logs with no tree, a heap of amethyst.
	 */
	private void splotches() {
		boolean[] seen = new boolean[grid.size()];
		Map<String, List<Integer>> natural = new LinkedHashMap<>();
		for (int start = 0; start < grid.size(); start++) {
			Trait first = grid.at(start);
			if (seen[start] || taken[start] || pointedAt[start] || first == null || !first.solidBlock() || first.marker()
				|| !(first.named() || first.foreign() && !first.natural())) continue;
			String id = first.id();
			Body body = flood(start, seen, Integer.MAX_VALUE, i -> {
				Trait trait = grid.at(i);
				return trait != null && !taken[i] && !pointedAt[i] && trait.id().equals(id);
			}, AROUND);
			if (first.natural()) {
				if (!touchesLeaves(body.cells)) natural.computeIfAbsent(first.name(), name -> new ArrayList<>()).addAll(body.cells);
				continue;
			}
			if (exposed(body.cells) < LEAST_EXPOSED) continue;
			String name = first.name();
			int size = body.cells.size();
			if (nearBuild(body.cells)) {
				leave(new Findings.Group(size + " " + name + " next to a build", name + " next to builds", cells(body.cells)));
			} else if (near(body.cells, trait -> trait.id().equals(LAID_PATH))) {
				leave(new Findings.Group(size + " " + name + " next to a path", name + " next to paths", cells(body.cells)));
			} else if (inAPatch(body.cells)) {
				leave(new Findings.Group(size + " " + name + " among more of it", name + " among more of it", cells(body.cells)));
			} else if ((first.junk() && size <= LARGEST_SPLOTCH) || (first.named() && size <= LARGEST_NAMED_SPECK)) {
				take(new Findings.Group(a(name) + " splotch", name + " splotches", cells(body.cells)));
			} else {
				String why = first.foreign() ? " that does not belong here" : " the report names";
				leave(new Findings.Group(size + " " + name + why, "patches of " + name, cells(body.cells)));
			}
		}
		natural.forEach((name, cells) -> leave(new Findings.Group(cells.size() + " " + name + " the report points at",
			"patches of " + name, cells(cells))));
	}

	private boolean touchesLeaves(List<Integer> cells) {
		for (int i : cells) {
			for (int[] step : AROUND) {
				Trait trait = grid.at(grid.x(i) + step[0], grid.y(i) + step[1], grid.z(i) + step[2]);
				if (trait != null && trait.leaves()) return true;
			}
		}
		return false;
	}

	/**
	 * A small clump touching nothing, not even at a corner: left hanging after towering down, or after what
	 * held it was cleaned. Builds meet at corners along diagonal edges and stairs, so corners hold too.
	 */
	private void floating() {
		boolean[] seen = new boolean[grid.size()];
		for (int start = 0; start < grid.size(); start++) {
			if (seen[start] || empty(start) || grid.at(start) == null) continue;
			Body body = flood(start, seen, LARGEST_FLOATING, i -> grid.at(i) != null && !empty(i), AROUND);
			if (body.edge || body.overflowed || pointedAt[start]) continue;
			boolean natural = false, marker = false, suspect = true;
			for (int i : body.cells) {
				Trait trait = grid.at(i);
				natural |= trait.natural();
				marker |= trait.marker();
				suspect &= trait.suspect() || pillarsNamed && trait.crafted();
			}
			if (natural) continue;
			if (marker) leave(new Findings.Group("a floating build", "floating builds", cells(body.cells)));
			else if (suspect) take(new Findings.Group("a floating clump", "floating clumps", cells(body.cells)));
			else leave(new Findings.Group("a floating clump of " + names(body.cells), "floating clumps", cells(body.cells)));
		}
	}

	private void take(Findings.Group group) {
		if (cleanedCount + group.cells().length > MOST_CLEANED) {
			leave(new Findings.Group(group.one() + ", more than one report cleans", group.many() + ", more than one report cleans", group.cells()));
			return;
		}
		for (int i : group.cells()) if (i >= 0 && i < taken.length) taken[i] = true;
		cleanedCount += group.cells().length;
		cleaned.add(group);
	}

	private void leave(Findings.Group group) {
		for (int i : group.cells()) if (i >= 0 && i < pointedAt.length) pointedAt[i] = true;
		left.add(group);
	}

	/** Nothing there to touch: open, fluid, fire, or already taken. Unknown cells are not empty. */
	private boolean empty(int i) {
		return empty(grid.x(i), grid.y(i), grid.z(i));
	}

	private boolean empty(int x, int y, int z) {
		Trait trait = grid.at(x, y, z);
		if (trait == null) return false;
		return gone(x, y, z) || trait.open() && !trait.marker() || trait.fluid() != Trait.Fluid.NONE || trait.fire();
	}

	private boolean gone(int x, int y, int z) {
		return grid.inside(x, y, z) && taken[grid.index(x, y, z)];
	}

	private boolean nearBuild(List<Integer> cells) {
		return near(cells, Trait::marker);
	}

	private boolean near(List<Integer> cells, Predicate<Trait> what) {
		for (int i : cells) {
			int x = grid.x(i), y = grid.y(i), z = grid.z(i);
			for (int dx = -BUILD_REACH; dx <= BUILD_REACH; dx++)
				for (int dy = -BUILD_REACH; dy <= BUILD_REACH; dy++)
					for (int dz = -BUILD_REACH; dz <= BUILD_REACH; dz++) {
						Trait trait = grid.at(x + dx, y + dy, z + dz);
						if (trait != null && what.test(trait)) return true;
					}
		}
		return false;
	}

	private double exposed(List<Integer> cells) {
		int open = 0;
		for (int i : cells) {
			int x = grid.x(i), y = grid.y(i), z = grid.z(i);
			for (int[] face : FACES) {
				int nx = x + face[0], ny = y + face[1], nz = z + face[2];
				if (grid.inside(nx, ny, nz) && empty(grid.index(nx, ny, nz))) {
					open++;
					break;
				}
			}
		}
		return (double) open / cells.size();
	}

	private record Body(List<Integer> cells, boolean edge, boolean overflowed) {}

	/**
	 * The connected cells from {@code start} that {@code joins}, marking each seen. Past {@code largest} it
	 * stops keeping cells but still walks the rest, so a big body is seen once and not once a cell.
	 */
	private Body flood(int start, boolean[] seen, int largest, java.util.function.IntPredicate joins, int[][] steps) {
		List<Integer> cells = new ArrayList<>();
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		boolean edge = false;
		int count = 0;
		seen[start] = true;
		queue.add(start);
		while (!queue.isEmpty()) {
			int i = queue.poll();
			if (++count <= largest) cells.add(i);
			int x = grid.x(i), y = grid.y(i), z = grid.z(i);
			for (int[] step : steps) {
				int nx = x + step[0], ny = y + step[1], nz = z + step[2];
				if (!grid.inside(nx, ny, nz)) {
					edge = true;
					continue;
				}
				int next = grid.index(nx, ny, nz);
				if (grid.at(next) == null) edge = true;
				if (seen[next] || !joins.test(next)) continue;
				seen[next] = true;
				queue.add(next);
			}
		}
		return new Body(cells, edge, count > largest);
	}

	private String commonest(List<Integer> cells) {
		Map<String, Integer> counts = new HashMap<>();
		for (int i : cells) counts.merge(there(i).name(), 1, Integer::sum);
		return counts.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
	}

	private String names(List<Integer> cells) {
		Set<String> names = new LinkedHashSet<>();
		cells.stream().map(i -> grid.at(i).name()).sorted(Comparator.naturalOrder()).forEach(names::add);
		return String.join(", ", names);
	}

	private static int[] cells(List<Integer> list) {
		return list.stream().mapToInt(Integer::intValue).toArray();
	}

	private static int[][] around() {
		List<int[]> steps = new ArrayList<>();
		for (int dx = -1; dx <= 1; dx++)
			for (int dy = -1; dy <= 1; dy++)
				for (int dz = -1; dz <= 1; dz++)
					if (dx != 0 || dy != 0 || dz != 0) steps.add(new int[] {dx, dy, dz});
		return steps.toArray(int[][]::new);
	}
}
