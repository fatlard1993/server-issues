package justfatlard.server_issues.mess;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A box seven wide and ten high, with what is drawn in it going on above and below. */
class PatternsTest {
	private static final int WIDE = 7;
	private static final int HIGH = 10;
	private static final Trait AIR = trait("air", true, false, false, false);
	private static final Trait DIRT = trait("dirt", false, true, false, false);
	private static final Trait STONE = trait("stone", false, false, false, false);
	private static final Trait TORCH = trait("torch", true, false, true, false);
	private static final Trait FIRE = trait("fire", true, false, false, true);
	private static final Trait NETHERRACK = new Trait("netherrack", "netherrack", false, Trait.Fluid.NONE, false, false,
		false, false, true, false, false, false, false, false, false);
	private static final Trait PLANKS = grown("oak planks", false, false, true, false);
	private static final Trait LOG = grown("oak log", true, true, false, false);
	private static final Trait LEAVES = grown("oak leaves", true, false, false, true);

	private final Map<List<Integer>, Trait> world = new HashMap<>();

	private static Trait trait(String id, boolean open, boolean junk, boolean marker, boolean fire) {
		return new Trait(id, id, open, Trait.Fluid.NONE, false, junk, false, fire, false, marker, false, false, false, false, false);
	}

	private static Trait grown(String id, boolean natural, boolean named, boolean crafted, boolean leaves) {
		return new Trait(id, id, false, Trait.Fluid.NONE, false, false, false, false, false, false, natural, false, named, crafted, leaves);
	}

	private void column(int x, int z, int from, int to, Trait trait) {
		for (int y = from; y <= to; y++) world.put(List.of(x, y, z), trait);
	}

	private Trait there(int x, int y, int z) {
		return world.getOrDefault(List.of(x, y, z), AIR);
	}

	private Grid grid() {
		int[] cells = new int[WIDE * HIGH * WIDE];
		Trait[] traits = new Trait[cells.length];
		for (int i = 0; i < cells.length; i++) {
			cells[i] = i;
			traits[i] = there(i % WIDE, i / (WIDE * WIDE), i / WIDE % WIDE);
		}
		return new Grid(WIDE, HIGH, WIDE, cells, traits, this::there);
	}

	private static List<Integer> heights(Grid grid, Findings.Group group) {
		int[] ys = Arrays.stream(group.cells()).map(grid::y).sorted().toArray();
		assertEquals(ys.length, ys[ys.length - 1] - ys[0] + 1, "the pillar has gaps or a cell twice");
		for (int cell : group.cells()) assertEquals(List.of(3, 3), List.of(grid.x(cell), grid.z(cell)), "a cell strayed out of its column");
		return List.of(ys[0], ys[ys.length - 1]);
	}

	@Test
	void aPillarTallerThanTheBoxIsFollowedToBothEnds() {
		column(3, 3, -21, 30, DIRT);
		Grid grid = grid();
		Findings findings = Patterns.find(grid, false);
		assertEquals(1, findings.cleaned().size());
		assertEquals(List.of(-21, 30), heights(grid, findings.cleaned().getFirst()));
	}

	@Test
	void aPillarStopsWhereTheGroundClosesRoundIt() {
		column(3, 3, -9, 4, DIRT);
		column(2, 3, -9, -6, STONE);
		Grid grid = grid();
		assertEquals(List.of(-5, 4), heights(grid, Patterns.find(grid, false).cleaned().getFirst()));
	}

	@Test
	void aStubInTheBoxCountsByItsWholeHeight() {
		column(3, 3, -8, 0, DIRT);
		Grid grid = grid();
		assertEquals(List.of(-8, 0), heights(grid, Patterns.find(grid, false).cleaned().getFirst()));
	}

	@Test
	void aTorchOnThePartOutOfSightKeepsTheWholePillar() {
		column(3, 3, 0, 20, DIRT);
		column(3, 3, 21, 21, TORCH);
		Findings findings = Patterns.find(grid(), false);
		assertEquals(0, findings.cleaned().size());
		assertEquals("a dirt pillar by a build", findings.left().getFirst().one());
	}

	@Test
	void aTowerLeftForItsTorchIsNotCleanedAsASplotch() {
		Trait brought = new Trait("netherrack", "netherrack", false, Trait.Fluid.NONE, false, true, false, false, true, false,
			false, true, true, false, false);
		column(3, 3, 0, 20, brought);
		column(3, 3, 21, 21, TORCH);
		Findings findings = Patterns.find(grid(), true);
		assertEquals(0, findings.cleanedBlocks());
		assertEquals(1, findings.left().size());
	}

	@Test
	void aCobbleLaidInAVillagesPathStaysAndOneInTheGrassIsCleaned() {
		for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) column(x, z, -20, 3, STONE);
		world.put(List.of(3, 3, 3), new Trait("minecraft:mossy_cobblestone", "mossy cobblestone", false, Trait.Fluid.NONE, false, true,
			false, false, false, false, false, true, false, false, false));
		assertEquals(1, Patterns.find(grid(), false).cleaned().size(), "one dropped in the open is mess");
		world.put(List.of(5, 3, 4), trait("minecraft:dirt_path", false, false, false, false));
		Findings findings = Patterns.find(grid(), false);
		assertTrue(findings.cleaned().isEmpty(), "taken out of the square: " + findings.cleaned());
		assertEquals(1, findings.left().size(), "left without a word");
	}

	@Test
	void aPillarInsideTheBoxIsAsItWas() {
		column(3, 3, 2, 6, DIRT);
		Grid grid = grid();
		assertEquals(List.of(2, 6), heights(grid, Patterns.find(grid, false).cleaned().getFirst()));
	}

	@Test
	void fireInTheLowestLayerIsKeptByNetherrackUnderTheBox() {
		column(3, 3, -1, -1, NETHERRACK);
		column(3, 3, 0, 0, FIRE);
		assertEquals(0, Patterns.find(grid(), false).cleaned().size());
	}

	private void ground() {
		for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) column(x, z, -3, 0, STONE);
	}

	@Test
	void aPlankPillarIsMessThoughPlanksAreNotForeignHere() {
		ground();
		column(3, 3, 1, 9, PLANKS);
		Grid grid = grid();
		assertEquals(List.of(1, 9), heights(grid, Patterns.find(grid, false).cleaned().getFirst()));
	}

	@Test
	void aShortPlankPostIsCleanedOnlyWhenPillarsAreNamed() {
		ground();
		column(3, 3, 1, 4, PLANKS);
		assertEquals(0, Patterns.find(grid(), false).cleanedBlocks());
		assertEquals(4, Patterns.find(grid(), true).cleanedBlocks());
	}

	@Test
	void aPlankPostUnderAFloorIsLeft() {
		ground();
		column(3, 3, 1, 7, PLANKS);
		for (int x = 1; x < 6; x++) for (int z = 1; z < 6; z++) column(x, z, 8, 8, STONE);
		Findings findings = Patterns.find(grid(), true);
		assertEquals(0, findings.cleanedBlocks());
		assertEquals("an oak planks pillar holding something up", findings.left().getFirst().one());
	}

	/** The two pillars of report 46: up seven, a step to the side, and on up from there. */
	@Test
	void aPillarThatStepsAsideIsOnePillar() {
		ground();
		column(3, 3, 1, 4, PLANKS);
		column(4, 3, 4, 14, PLANKS);
		Findings findings = Patterns.find(grid(), true);
		assertEquals(1, findings.cleaned().size());
		assertEquals(15, findings.cleanedBlocks());
	}

	@Test
	void aBumpInTheGroundBesideAPillarStays() {
		ground();
		column(3, 3, 1, 6, DIRT);
		column(4, 4, 1, 1, DIRT);
		assertEquals(6, Patterns.find(grid(), false).cleanedBlocks());
	}

	@Test
	void aPostOnAPlankFloorStaysAndOneOnTheGroundIsCleaned() {
		ground();
		column(3, 3, 1, 6, DIRT);
		assertEquals(6, Patterns.farPillars(grid()).cleanedBlocks());
		column(3, 3, 0, 0, PLANKS);
		Findings findings = Patterns.farPillars(grid());
		assertEquals(0, findings.cleanedBlocks(), "taken out of a house: " + findings.cleaned());
		assertEquals(1, findings.left().size(), "left without a word");
		assertEquals(6, Patterns.find(grid(), false).cleanedBlocks(), "a dirt one the reporter stands at is mess on any floor");
	}

	@Test
	void waterBesideAFieldStaysAndOnePouredOutIsCleaned() {
		for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) column(x, z, -20, 3, STONE);
		for (int x = 2; x <= 4; x++) world.put(List.of(x, 3, 3), new Trait("minecraft:water", "water", true, Trait.Fluid.WATER, x == 2, false,
			false, false, false, false, false, true, false, false, false));
		assertEquals(3, Patterns.find(grid(), false).cleanedBlocks());
		world.put(List.of(3, 3, 4), trait("minecraft:farmland", false, false, false, false));
		Findings findings = Patterns.find(grid(), false);
		assertEquals(0, findings.cleanedBlocks(), "a field's water taken: " + findings.cleaned());
		assertEquals(1, findings.left().size(), "left without a word");
	}

	@Test
	void furtherOutAStubIsNoPillar() {
		ground();
		column(3, 3, 1, 4, DIRT);
		assertEquals(0, Patterns.farPillars(grid()).cleanedBlocks());
		column(3, 3, 5, 5, DIRT);
		assertEquals(5, Patterns.farPillars(grid()).cleanedBlocks());
	}

	@Test
	void namedLogsWithNoTreeArePointedAtAndATreeIsNot() {
		ground();
		column(1, 1, 1, 1, LOG);
		column(2, 1, 1, 1, LOG);
		column(5, 5, 1, 4, LOG);
		column(5, 5, 5, 5, LEAVES);
		Findings findings = Patterns.find(grid(), true);
		assertEquals(0, findings.cleanedBlocks());
		assertEquals(List.of("2 oak log the report points at"), findings.left().stream().map(Findings.Group::one).toList());
	}

	@Test
	void aWordOneLetterOutStillReads() {
		assertTrue(Misspelt.oneLetterOut("amathyst", "amethyst"));
		assertTrue(Misspelt.oneLetterOut("amethysts", "amethyst"));
		assertTrue(Misspelt.oneLetterOut("amehyst", "amethyst"));
		assertFalse(Misspelt.oneLetterOut("amathist", "amethyst"));
	}

	private static Trait brought(String id, boolean junk) {
		return new Trait(id, id, false, Trait.Fluid.NONE, false, junk, false, false, false, false, false, true, false, false, false);
	}

	@Test
	void hayTwoHighInAVillageStays() {
		ground();
		column(3, 3, 1, 2, brought("hay bale", false));
		assertEquals(List.of(), Patterns.find(grid(), true).cleaned());
		column(3, 3, 1, 5, brought("hay bale", false));
		assertEquals(1, Patterns.find(grid(), false).cleaned().size(), "five high it is somebody's climb");
	}

	@Test
	void netherrackAmongMuchMoreOfItIsTheLandsAndALoneTowerIsNot() {
		Trait netherrack = brought("netherrack", true);
		ground();
		column(3, 3, 1, 5, netherrack);
		assertEquals(1, Patterns.find(grid(), false).cleaned().size(), "a tower on bare ground");
		for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) column(x, z, 0, 1, netherrack);
		assertEquals(List.of(), Patterns.find(grid(), false).cleaned(), "the same standing in a patch of it");
		column(3, 3, 2, 14, netherrack);
		assertEquals(1, Patterns.find(grid(), false).cleaned().size(), "higher than any patch stands");
	}

	@Test
	void grassOnTheEarthItGrewFromStays() {
		for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) column(x, z, 0, 0, trait("dirt-slab:dirt_slab", false, false, false, false));
		column(3, 3, 1, 1, brought("grass_block", true));
		assertEquals(List.of(), Patterns.find(grid(), false).cleaned());
	}

	@Test
	void waterByABuildStaysUnlessTheReportIsAboutWater() {
		for (boolean named : new boolean[] {false, true}) {
			ground();
			column(3, 3, 4, 4, new Trait("water", "water", true, Trait.Fluid.WATER, true, false, false, false, false, false, false, true, named, false, false));
			column(3, 3, 1, 3, new Trait("water", "water", true, Trait.Fluid.WATER, false, false, false, false, false, false, false, true, named, false, false));
			column(5, 3, 1, 1, trait("stairs", false, false, true, false));
			assertEquals(named ? 1 : 0, Patterns.find(grid(), false).cleaned().size(), named ? "a flood" : "a well");
		}
	}

	@Test
	void soulFireIsNoMess() {
		ground();
		column(3, 3, 1, 1, trait("soul_fire", true, false, false, true));
		column(5, 5, 1, 1, FIRE);
		assertEquals(1, Patterns.find(grid(), false).cleaned().getFirst().cells().length);
	}
}
