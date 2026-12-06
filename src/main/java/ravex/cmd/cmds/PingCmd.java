package ravex.cmd.cmds;
import ravex.cmd.core.Cmd;
import ravex.cmd.core.CmdReg;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.client.FastLatency;
import ravex.utility.network.ServerPingUtility;
import ravex.utility.network.ServerStatusPingTask;
public class PingCmd extends Cmd {
    public PingCmd() {
        super("ping", "Show your ping or ping a server", "latency");
    }
    @Override
    public void execute(String[] args) {
        if (args.length >= 2) {
            pingServer(args[1]);
            return;
        }
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null || mc.getConnection() == null) {
            CmdReg.print(this, "§cYou are not connected to a server.");
            return;
        }
        int ping = -1;
        var info = mc.getConnection().getPlayerInfo(mc.getPlayer().getUUID());
        if (info != null) ping = info.getLatency();
        if (ping < 0 && Modules.enabled(FastLatency.class)) {
            FastLatency fl = Modules.get(FastLatency.class);
            if (fl != null && fl.getMeasuredPing() >= 0) ping = fl.getMeasuredPing();
        }
        if (ping < 0) {
            CmdReg.print(this, "§cPing is not available yet.");
            return;
        }
        CmdReg.print(this, "§9[§bRaveX§9] §7Ping: " + pingColor(ping) + ping + " §7ms");
    }
    private static void pingServer(String address) {
        CmdReg.print("§7Pinging §e" + address + "§7...");
        ServerStatusPingTask task = new ServerStatusPingTask(address, address, 25565, result -> {
            if (result.success) {
                printSuccess(result);
            } else {
                ServerPingUtility.Result raw = ServerPingUtility.ping(address);
                if (raw.success) printRaw(raw);
                else printFail(result.error, raw.error);
            }
        });
        task.start();
    }
    private static void printSuccess(ServerStatusPingTask.Result result) {
        CmdReg.print("§9[§bRaveX§9] §7Server: §e" + result.host + " §7(§e" + result.port + "§7)");
        if (result.version != null && !result.version.getString().isEmpty()) {
            CmdReg.print(" §7Version: §e" + result.version.getString());
        }
        if (result.online >= 0 || result.max >= 0) {
            CmdReg.print(" §7Players: §e" + Math.max(0, result.online) + " §7/ §e" + Math.max(0, result.max));
        }
        if (result.latencyMs >= 0) {
            CmdReg.print(" §7Latency: " + pingColor((int) result.latencyMs) + result.latencyMs + " §7ms");
        }
        if (result.motd != null && !result.motd.getString().isEmpty()) {
            CmdReg.print(" §7MOTD: §f" + result.motd.getString());
        }
    }
    private static void printRaw(ServerPingUtility.Result result) {
        CmdReg.print("§9[§bRaveX§9] §7Server: §e" + result.host + " §7(§e" + result.port + "§7)");
        if (!result.versionName.isEmpty()) {
            CmdReg.print(" §7Version: §e" + result.versionName + (result.protocol >= 0 ? " §7(protocol §e" + result.protocol + "§7)" : ""));
        }
        if (result.online >= 0 || result.max >= 0) {
            CmdReg.print(" §7Players: §e" + Math.max(0, result.online) + " §7/ §e" + Math.max(0, result.max));
        }
        if (result.latencyMs >= 0) {
            CmdReg.print(" §7Latency: " + pingColor((int) result.latencyMs) + result.latencyMs + " §7ms");
        }
        if (!result.description.isEmpty()) {
            CmdReg.print(" §7MOTD: §f" + result.description);
        }
    }
    private static void printFail(String taskError, String rawError) {
        String reason = taskError != null && !taskError.isEmpty() ? taskError : rawError;
        CmdReg.print("§cFailed to ping. §7(§c" + reason + "§7)");
    }
    private static String pingColor(int ping) {
        return ping < 100 ? "§a" : ping < 200 ? "§e" : "§c";
    }
}