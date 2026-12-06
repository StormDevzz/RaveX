package ravex.cmd.core;
import net.minecraft.network.chat.Component;
import ravex.modules.client.Commands;
import java.util.LinkedHashMap;
import java.util.Map;
import ravex.manager.ModuleManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
public class CmdReg {
    public static final CmdReg INSTANCE = new CmdReg();
    private final Map<String, Cmd> commands = new LinkedHashMap<>();

    private CmdReg() {}

    public void register(Cmd cmd) {
        commands.put(cmd.getName().toLowerCase(), cmd);
        for (String alias : cmd.getAliases()) {
            commands.put(alias.toLowerCase(), cmd);
        }
    }

    public static boolean process(String message) {
        return INSTANCE.process0(message);
    }

    public boolean process0(String message) {
        if (!Modules.enabled(Commands.class)) return false;
        String pref = ModuleManager.get(Commands.class).prefix;
        if (!message.startsWith(pref)) return false;
        String raw = message.substring(pref.length()).trim();
        if (raw.isEmpty()) return true;
        String[] args = raw.split("\\s+");
        String name = args[0].toLowerCase();
        Cmd cmd = commands.get(name);
        if (cmd == null) {
            print("§9[§bRaveX§9] §cUnknown command. Type §e" + pref + "help §cfor a list of commands.");
            return true;
        }
        cmd.execute(args);
        return true;
    }

    public Map<String, Cmd> getCommands() { return commands; }

    public static void print(String text) {
        if (!ModuleManager.get(Commands.class).showFeedback) {
            if (!text.contains("§c") && !text.contains("§5") && !text.contains("Help")) return;
        }
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() != null) {
            mc.getPlayer().displayClientMessage(ravex.utility.client.ClientAlertUtility.formatChatComponent(text), false);
        }
    }

    public static void print(Cmd cmd, String text) {
        print(text);
    }

    static {

        INSTANCE.register(new ravex.cmd.cmds.HelpCmd());
        INSTANCE.register(new ravex.cmd.cmds.ConfigCmd());
        INSTANCE.register(new ravex.cmd.cmds.CalcCmd());
        INSTANCE.register(new ravex.cmd.cmds.ToggleCmd());
        INSTANCE.register(new ravex.cmd.cmds.BindCmd());
        INSTANCE.register(new ravex.cmd.cmds.SayCmd());
        INSTANCE.register(new ravex.cmd.cmds.TimeCmd());
        INSTANCE.register(new ravex.cmd.cmds.ModulesCmd());
        INSTANCE.register(new ravex.cmd.cmds.CoordsCmd());
        INSTANCE.register(new ravex.cmd.cmds.WaypointCmd());
        INSTANCE.register(new ravex.cmd.cmds.GpsCmd());
        INSTANCE.register(new ravex.cmd.cmds.FriendCmd());
        INSTANCE.register(new ravex.cmd.cmds.PluginsCmd());
        INSTANCE.register(new ravex.cmd.cmds.ClearCmd());
        INSTANCE.register(new ravex.cmd.cmds.UUIDCmd());
        INSTANCE.register(new ravex.cmd.cmds.NbtCmd());
        INSTANCE.register(new ravex.cmd.cmds.ClipCmd());
        INSTANCE.register(new ravex.cmd.cmds.VClipCmd());
        INSTANCE.register(new ravex.cmd.cmds.DropCmd());
        INSTANCE.register(new ravex.cmd.cmds.PingCmd());
        INSTANCE.register(new ravex.cmd.cmds.UptimeCmd());
        INSTANCE.register(new ravex.cmd.cmds.XrayCmd());
        INSTANCE.register(new ravex.cmd.cmds.ConnectCmd());
        INSTANCE.register(new ravex.cmd.cmds.WebsiteCmd());
    }
}
