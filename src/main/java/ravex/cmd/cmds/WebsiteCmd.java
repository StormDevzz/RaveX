package ravex.cmd.cmds;
import net.minecraft.util.Util;
import ravex.cmd.core.Cmd;
import ravex.cmd.core.CmdReg;
public class WebsiteCmd extends Cmd {
    private static final String WEBSITE = "https://ravex-community.vercel.app/";
    public WebsiteCmd() {
        super("website", "Open the RaveX website", "site", "web");
    }
    @Override
    public void execute(String[] args) {
        try {
            Util.getPlatform().openUri(WEBSITE);
            CmdReg.print(this, "§aOpening §e" + WEBSITE);
        } catch (Throwable t) {
            CmdReg.print(this, "§cFailed to open the website: §e" + t.getMessage());
        }
    }
}