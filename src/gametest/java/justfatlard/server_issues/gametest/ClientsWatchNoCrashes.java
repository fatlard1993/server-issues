package justfatlard.server_issues.gametest;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * A game on a desktop does not watch for crashes: this launch noted no run of its own. It used to,
 * and every quit from the title screen then read at the next launch as a run that was killed.
 * The file may be there from a run before the fix; only one written by this launch counts.
 */
public final class ClientsWatchNoCrashes implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Path run = FabricLoader.getInstance().getGameDir().resolve("server-issues-run.json");
		if (!Files.exists(run)) return;
		Instant launched = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
		try {
			var json = JsonParser.parseString(Files.readString(run)).getAsJsonObject();
			if (json.has("started") && !json.get("started").isJsonNull()
					&& Instant.parse(json.get("started").getAsString()).isAfter(launched)) {
				throw new AssertionError("the client noted a run for the crash watch, which only a dedicated server keeps");
			}
		} catch (IOException | RuntimeException e) {
			// Unreadable or half-written: not this launch's, which would have been whole.
		}
	}
}
