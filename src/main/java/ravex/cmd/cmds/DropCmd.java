package ravex.cmd.cmds;

import net.minecraft.world.inventory.Slot;
import ravex.cmd.core.Cmd;
import ravex.cmd.core.CmdReg;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.utility.player.ContainerUtility;

import java.util.ArrayList;
import java.util.List;

public class DropCmd extends Cmd {
    public DropCmd() {
        super("drop", "Drop all items from your inventory and hotbar", "dropall");
    }

    @Override
    public void execute(String[] args) {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null || mc.getRaw().gameMode == null) return;
        var player = mc.getPlayer();

        if (args.length >= 2 && !args[1].equalsIgnoreCase("all")) {
            CmdReg.print("§9[§bRaveX§9] §cUsage: §e^drop all");
            return;
        }

        // keep only the player's own inventory slots: the main inventory
        // (container slots 9-35) and the hotbar (0-8). the crafting grid,
        // armour (36-39) and offhand (40) live in the same menu but are
        // filtered out by container slot index.
        var inv = player.getInventory();
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container == inv && slot.getContainerSlot() < 36) {
                slots.add(slot);
            }
        }

        int stacks = 0;
        for (Slot slot : slots) if (slot.hasItem()) stacks++;

        ContainerUtility.throwAll(mc, player, slots);
        CmdReg.print("§9[§bRaveX§9] §aDropped §e" + stacks + " §astack" + (stacks == 1 ? "" : "s") + ".");
    }
}