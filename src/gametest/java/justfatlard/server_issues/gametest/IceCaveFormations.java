package justfatlard.server_issues.gametest;

import java.util.Arrays;

import justfatlard.pandorical.gametest.ServerSmoke;
import justfatlard.server_issues.mess.Findings;
import justfatlard.server_issues.mess.Scan;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * /mess leaves an Ice Cave's icicles and ice crystals alone, as it does dripstone and amethyst, even
 * named and standing in a pillar; a named pillar of glowstone beside them is still cleaned, so the
 * scan is looking.
 */
public final class IceCaveFormations implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ServerSmoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.waitTicks(20);
			String cleaned = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos at = level.getRespawnData().pos();
				BlockPos ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at);
				Block[] pillars = {Blocks.ICICLE, Blocks.ICE_CRYSTAL, Blocks.GLOWSTONE};
				for (int p = 0; p < pillars.length; p++) {
					BlockPos base = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, ground.offset(3 * p - 3, 0, 3));
					for (int up = 0; up < 3; up++) {
						BlockPos pos = base.above(up);
						// No shape updates, so nothing breaks off for want of support before the scan reads it
						level.setBlock(pos, pillars[p].defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}
				}
				Scan.Result result = Scan.around(level, ground.above(), "a pillar of icicle, a pillar of ice crystal and a pillar of glowstone", "");
				StringBuilder names = new StringBuilder();
				for (Findings.Group group : result.findings().cleaned()) {
					Arrays.stream(group.cells()).mapToObj(cell -> result.grid().at(cell).id()).distinct()
						.forEach(id -> names.append(id).append(' '));
				}
				return names.toString();
			});
			if (!cleaned.contains("minecraft:glowstone")) {
				throw new AssertionError("a named glowstone pillar was not cleaned, so the scan saw nothing: " + cleaned);
			}
			if (cleaned.contains("minecraft:icicle") || cleaned.contains("minecraft:ice_crystal")) {
				throw new AssertionError("/mess would clean natural ice formations: " + cleaned);
			}
		}
		context.waitTicks(10);
	}
}
