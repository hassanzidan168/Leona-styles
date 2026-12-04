package leona.styles;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public class LeonaStyles implements ClientModInitializer {
    private static boolean open;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            for (String name : new String[]{"Leona", "leona"}) {
                dispatcher.register(ClientCommandManager.literal(name).executes(c -> {
                    open = true;
                    return 1;
                }));
            }
        });
        // erst im naechsten Tick oeffnen, sonst schliesst der Chat das Menue wieder
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (open) {
                open = false;
                mc.setScreen(new LeonaScreen());
            }
        });
    }
}
