package ravex.cmd.cmds;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.server.MinecraftServer;
import ravex.RaveX;
import ravex.cmd.core.Cmd;
import ravex.cmd.core.CmdReg;
import ravex.manager.ModuleManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.client.Commands;
public class ConnectCmd extends Cmd {
    private static final int MAX_WAIT_FRAMES = 600;
    public ConnectCmd() {
        super("connect", "Connect to a server by address", "conn");
    }
    @Override
    public void execute(String[] args) {
        String pref = ModuleManager.get(Commands.class).prefix;
        if (args.length < 2) {
            CmdReg.print(this, "§cUsage: " + pref + "connect <address>");
            return;
        }
        String address = args[1];
        ServerAddress serverAddress;
        try {
            serverAddress = ServerAddress.parseString(address);
        } catch (Throwable t) {
            CmdReg.print(this, "§cInvalid address: §e" + address);
            return;
        }
        ServerData serverData = new ServerData(address, address, ServerData.Type.OTHER);
        var mc = MinecraftWrapper.getWrapper();
        CmdReg.print(this, "§aConnecting to §e" + address + "§a...");
        mc.execute(() -> leaveWorldAndConnect(mc, serverAddress, serverData));
    }
    private static void leaveWorldAndConnect(MinecraftWrapper mc, ServerAddress serverAddress, ServerData serverData) {
        try {
            MinecraftServer server = mc.getSingleplayerServer();
            if (server != null) {
                server.halt(true);
            }
            if (mc.getLevel() != null) {
                mc.getRaw().disconnectWithProgressScreen(false);
            }
        } catch (Throwable t) {
            RaveX.LOGGER.error("[RaveX] failed to leave world", t);
        }
        connectWhenReady(mc, serverAddress, serverData, 0);
    }
    private static void connectWhenReady(MinecraftWrapper mc, ServerAddress serverAddress, ServerData serverData, int frames) {
        if (mc.getLevel() != null) {
            if (frames < MAX_WAIT_FRAMES) {
                mc.execute(() -> connectWhenReady(mc, serverAddress, serverData, frames + 1));
            } else {
                CmdReg.print("§cTimed out while leaving the current world.");
            }
            return;
        }
        try {
            ConnectScreen.startConnecting(new TitleScreen(), mc.getRaw(), serverAddress, serverData, false, null);
        } catch (Throwable t) {
            RaveX.LOGGER.error("[RaveX] connect failed", t);
            CmdReg.print("§cFailed to connect: §e" + t.getMessage());
        }
    }
}