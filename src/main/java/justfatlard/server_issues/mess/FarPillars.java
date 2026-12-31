package justfatlard.server_issues.mess;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Pillars in the loaded chunks past the scan's box. Nobody stood at these, so only tall ones with nothing
 * resting on them count as mess, and nothing the ground out there is made of counts at all: the Nether
 * has netherrack spires of its own.
 */
final class FarPillars {
	private FarPillars() {}

	static final int REACH_CHUNKS = 4;
	static final int BELOW = 32;
	static final int ABOVE = 96;
	/** Seen this often in the ground around, a block is that ground. */
	private static final double GROUND_SHARE = 0.1;
	/** Room round a pillar to see its sidesteps and anything a builder put by it. */
	private static final int ROOM = 6;
	private static final int ROOM_UP = 12;

	/** What a state is to the scan, worked out where it was first met. */
	@FunctionalInterface
	interface Reading {
		Trait of(BlockPos at, BlockState state, Scan.Count count);
	}

	/** @param near the box already scanned, whose corner is {@code corner}: what stands in it is not looked at again */
	static Scan.Further around(ServerLevel level, BlockPos at, Function<Block, Scan.Count> count, Reading reading, BlockPos corner, Grid near) {
		// Asked for every block of whole sections, and working out whether the report names one is slow
		Map<Block, Scan.Count> counted = new IdentityHashMap<>();
		Function<Block, Scan.Count> counts = block -> counted.computeIfAbsent(block, count);
		// The same few states fill every room, and there is a room for each block that might be part of a pillar
		Map<BlockState, Trait> known = new IdentityHashMap<>();
		Reading traits = (there, state, seenAs) -> known.computeIfAbsent(state, first -> reading.of(there, first, seenAs));
		List<Scan.Placed> mess = new ArrayList<>(), unsure = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		int chunkX = SectionPos.blockToSectionCoord(at.getX()), chunkZ = SectionPos.blockToSectionCoord(at.getZ());
		int lowest = Math.max(level.getMinY(), at.getY() - BELOW), highest = Math.min(level.getMaxY(), at.getY() + ABOVE);
		for (int cx = chunkX - REACH_CHUNKS; cx <= chunkX + REACH_CHUNKS; cx++) {
			for (int cz = chunkZ - REACH_CHUNKS; cz <= chunkZ + REACH_CHUNKS; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) continue;
				for (int index = 0; index < chunk.getSectionsCount(); index++) {
					int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
					if (bottom + 15 < lowest || bottom > highest) continue;
					LevelChunkSection section = chunk.getSection(index);
					if (section.hasOnlyAir() || !section.maybeHas(state -> climbedOn(state, counts))) continue;
					for (int cell = 0; cell < 16 * 16 * 16; cell++) {
						int dx = cell & 15, dz = cell >> 4 & 15, dy = cell >> 8;
						if (!climbedOn(section.getBlockState(dx, dy, dz), counts)) continue;
						BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + dx, bottom + dy, chunk.getPos().getMinBlockZ() + dz);
						if (near.across(pos.getX() - corner.getX(), pos.getZ() - corner.getZ()) || seen.contains(pos)
							|| !standsAlone(level, pos)) continue;
						Grid room = room(level, pos, counts, traits);
						Findings found = Patterns.farPillars(room);
						keep(found.cleaned(), room, pos, mess, seen);
						keep(found.left(), room, pos, unsure, seen);
					}
				}
			}
		}
		return new Scan.Further(List.copyOf(mess), List.copyOf(unsure));
	}

	private static boolean climbedOn(BlockState state, Function<Block, Scan.Count> counts) {
		if (state.is(BlockTags.PLANKS)) return true;
		if (state.isAir()) return false;
		Scan.Count count = counts.apply(state.getBlock());
		return (Scan.JUNK.contains(state.getBlock()) || count.foreign()) && count.sampledShare() < GROUND_SHARE;
	}

	/** Open on every side, with the same above and below it: the middle of any pillar long enough to count. */
	private static boolean standsAlone(ServerLevel level, BlockPos pos) {
		for (int up = -1; up <= 1; up++) {
			BlockPos there = pos.above(up);
			if (!level.getBlockState(there).isCollisionShapeFullBlock(level, there)) return false;
			for (int side = 0; side < 4; side++) {
				BlockPos beside = there.offset(side == 0 ? 1 : side == 1 ? -1 : 0, 0, side == 2 ? 1 : side == 3 ? -1 : 0);
				if (!Scan.ready(level, beside) || !level.getBlockState(beside).getCollisionShape(level, beside).isEmpty()) return false;
			}
		}
		return true;
	}

	private static Grid room(ServerLevel level, BlockPos middle, Function<Block, Scan.Count> counts, Reading traits) {
		BlockPos corner = middle.offset(-ROOM, -ROOM_UP, -ROOM);
		int across = 2 * ROOM + 1, up = 2 * ROOM_UP + 1;
		Grid.Outside world = (x, y, z) -> {
			BlockPos there = corner.offset(x, y, z);
			if (!Scan.ready(level, there)) return null;
			BlockState state = level.getBlockState(there);
			return traits.of(there, state, counts.apply(state.getBlock()));
		};
		int[] cells = new int[across * up * across];
		Trait[] read = new Trait[cells.length];
		for (int i = 0; i < cells.length; i++) {
			read[i] = world.at(i % across, i / (across * across), i / across % across);
			cells[i] = read[i] == null ? Grid.UNKNOWN : i;
		}
		return new Grid(across, up, across, cells, read, world);
	}

	/** Only the pillar the room was read for: another in the same room may run out of its side. */
	private static void keep(List<Findings.Group> groups, Grid room, BlockPos middle, List<Scan.Placed> kept, Set<BlockPos> seen) {
		BlockPos corner = middle.offset(-ROOM, -ROOM_UP, -ROOM);
		for (Findings.Group group : groups) {
			List<BlockPos> at = Arrays.stream(group.cells())
				.mapToObj(i -> corner.offset(room.x(i), room.y(i), room.z(i))).toList();
			if (!at.contains(middle)) continue;
			seen.addAll(at);
			kept.add(new Scan.Placed(group.one(), group.many(), at));
		}
	}
}
