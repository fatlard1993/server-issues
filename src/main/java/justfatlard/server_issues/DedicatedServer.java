package justfatlard.server_issues;

import net.fabricmc.api.DedicatedServerModInitializer;

/**
 * What only a dedicated server does: look for the crash its last run ended in.
 *
 * <p>A game on a desktop loads this mod too, for its own worlds' reports, and quitting it from the
 * title screen opens no server to shut down. Watched there, every such quit read at the next launch
 * as a run that died hard (killed, out of memory) and was reported as one, to a Claude session if
 * one was set up. Fabric runs this entrypoint only on a dedicated server, and right after
 * {@link Main}, so it still looks before the world loads.
 */
public final class DedicatedServer implements DedicatedServerModInitializer {
	@Override
	public void onInitializeServer() {
		Crashes.init();
	}
}
