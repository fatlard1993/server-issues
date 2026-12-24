package justfatlard.server_issues.mess;

/**
 * A box of the world read once: each cell holds the index of its {@link Trait}, or {@link #UNKNOWN}
 * where the chunk was not loaded. Unknown cells count as solid and as the box's edge, so nothing that
 * reaches into them is taken for a small thing on its own.
 *
 * <p>The box is as wide as the scan and no taller, but what stands in it may go on above and below, so
 * {@link #at(int, int, int)} answers there too. An index above or below the box is a real place, and is
 * not one of its cells.
 */
public final class Grid {
	public static final int UNKNOWN = -1;

	/** What is above and below the box, in its own coordinates; null where that is not known. */
	@FunctionalInterface
	public interface Outside {
		Trait at(int x, int y, int z);
	}

	final int sx, sy, sz;
	private final int[] cells;
	private final Trait[] traits;
	private final Outside outside;

	public Grid(int sx, int sy, int sz, int[] cells, Trait[] traits, Outside outside) {
		if (cells.length != sx * sy * sz) throw new IllegalArgumentException("cells do not fill the box");
		this.sx = sx;
		this.sy = sy;
		this.sz = sz;
		this.cells = cells;
		this.traits = traits;
		this.outside = outside;
	}

	public int size() {
		return cells.length;
	}

	public int index(int x, int y, int z) {
		return (y * sz + z) * sx + x;
	}

	public int x(int i) {
		return Math.floorMod(i, sx);
	}

	public int y(int i) {
		return Math.floorDiv(i, sx * sz);
	}

	public int z(int i) {
		return Math.floorMod(Math.floorDiv(i, sx), sz);
	}

	public boolean inside(int x, int y, int z) {
		return across(x, z) && y >= 0 && y < sy;
	}

	/** Whether the column is one of the box's, at any height. */
	public boolean across(int x, int z) {
		return x >= 0 && z >= 0 && x < sx && z < sz;
	}

	/** @return the cell's trait, or null when it is unknown */
	public Trait at(int i) {
		int type = cells[i];
		return type == UNKNOWN ? null : traits[type];
	}

	/** @return the trait there, above and below the box too, or null when it is unknown or off to the side */
	public Trait at(int x, int y, int z) {
		if (inside(x, y, z)) return at(index(x, y, z));
		return across(x, z) ? outside.at(x, y, z) : null;
	}
}
