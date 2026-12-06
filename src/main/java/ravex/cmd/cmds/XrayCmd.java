package ravex.cmd.cmds;
import net.minecraft.resources.Identifier;
import ravex.cmd.core.Cmd;
import ravex.cmd.core.CmdReg;
import ravex.manager.ModuleManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.client.Commands;
import ravex.modules.player.Xray;
import ravex.utility.misc.block.BlockUtility;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
public class XrayCmd extends Cmd {
    public XrayCmd() {
        super("xray", "Manage the Xray module and its block list", "xr");
    }
    @Override
    public List<String> getSubcommandSuggestions(String[] args) {
        if (args.length == 2) {
            return List.of("toggle", "add", "remove", "list", "reset");
        }
        return List.of();
    }
    @Override
    public void execute(String[] args) {
        String pref = ModuleManager.get(Commands.class).prefix;
        Xray xray = ModuleManager.get(Xray.class);
        if (xray == null) {
            CmdReg.print(this, "§cXray module is not available.");
            return;
        }
        String sub = args.length < 2 ? "toggle" : args[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "toggle": {
                boolean now = !Modules.enabled(Xray.class);
                Modules.setEnabled(Xray.class, now);
                CmdReg.print(this, "§9[§bRaveX§9] §7Xray " + (now ? "§aenabled" : "§cdisabled") + "§7.");
                break;
            }
            case "add": case "remove": {
                if (args.length < 3) {
                    CmdReg.print(this, "§cUsage: " + pref + "xray " + sub + " <block>");
                    return;
                }
                String raw = args[2].toLowerCase(Locale.ROOT);
                if (!raw.contains(":")) raw = "minecraft:" + raw;
                Identifier id = Identifier.tryParse(raw);
                if (id == null) {
                    CmdReg.print(this, "§cInvalid block id: §e" + args[2]);
                    return;
                }
                boolean add = sub.equals("add");
                if (add) xray.getSelectedBlocks().add(id);
                else xray.getSelectedBlocks().remove(id);
                refresh();
                CmdReg.print(this, "§9[§bRaveX§9] §7" + (add ? "Added" : "Removed") + " §e" + id + " §7" + (add ? "to" : "from") + " the Xray list.");
                break;
            }
            case "list": {
                var blocks = new ArrayList<>(xray.getSelectedBlocks());
                if (blocks.isEmpty()) { CmdReg.print(this, "§eXray block list is empty."); return; }
                CmdReg.print(this, "§5Xray blocks: §7(" + blocks.size() + ")");
                for (Identifier id : blocks) CmdReg.print(" §e" + id);
                break;
            }
            case "reset": {
                xray.getSelectedBlocks().clear();
                xray.getSelectedBlocks().addAll(BlockUtility.getDefaultXrayBlocks());
                refresh();
                CmdReg.print(this, "§aXray block list reset to defaults §7(" + xray.getSelectedBlocks().size() + "§7).");
                break;
            }
            default:
                CmdReg.print(this, "§cUnknown subcommand. Use toggle, add, remove, list, or reset.");
        }
    }
    private static void refresh() {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getLevelRenderer() != null) mc.getLevelRenderer().allChanged();
    }
}