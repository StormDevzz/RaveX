package ravex.cmd.cmds;
import ravex.cmd.core.Cmd;
import ravex.cmd.core.CmdReg;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
public class UptimeCmd extends Cmd {
    public UptimeCmd() {
        super("uptime", "Show how long the game has been running", "up");
    }
    @Override
    public void execute(String[] args) {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        long totalSeconds = runtime.getUptime() / 1000L;
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append("§e").append(days).append("d ");
        sb.append("§e").append(hours).append("h §e").append(minutes).append("m §e").append(seconds).append("s");
        CmdReg.print(this, sb.toString());
    }
}