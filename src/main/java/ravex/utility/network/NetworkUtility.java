package ravex.utility.network;

import net.minecraft.core.BlockPos;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import ravex.mixin.network.AccessorClientIntentionPacket;
import ravex.mixin.network.AccessorServerboundMovePlayerPacket;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

public class NetworkUtility {
    private static MinecraftWrapper mc() { return MinecraftWrapper.getWrapper(); }

    public static void sendStartDestroy(BlockPos pos, Direction dir, int seq) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, dir, seq));
    }

    public static void sendStopDestroy(BlockPos pos, Direction dir, int seq) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, pos, dir, seq));
    }

    public static void sendDropAll(BlockPos pos, Direction dir) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS, pos, dir, 0));
    }

    public static void sendDropStack() {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.DROP_ITEM, BlockPos.ZERO, Direction.DOWN, 0));
    }

    public static void sendSetCarriedItem(int slot) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundSetCarriedItemPacket(slot));
    }

    @Nullable
    public static net.minecraft.client.multiplayer.PlayerInfo getPlayerInfo(java.util.UUID uuid) {
        var c = mc().getConnection();
        return c != null ? c.getPlayerInfo(uuid) : null;
    }

    public static void sendTeleportConfirm(int teleportId) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundAcceptTeleportationPacket(teleportId));
    }

    public static void sendMovePacket(Vec3 pos, boolean onGround, boolean horizontalCollision) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundMovePlayerPacket.Pos(pos.x, pos.y, pos.z, onGround, horizontalCollision));
    }

    public static void sendSwing(InteractionHand hand) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundSwingPacket(hand));
    }

    public static void sendMoveRelative(double x, double y, double z, boolean onGround, boolean horizontalCollision) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundMovePlayerPacket.Pos(x, y, z, onGround, horizontalCollision));
    }

    public static void sendPosRot(double x, double y, double z, float yRot, float xRot, boolean onGround, boolean horizontalCollision) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundMovePlayerPacket.PosRot(x, y, z, yRot, xRot, onGround, horizontalCollision));
    }

    public static void sendRot(float yRot, float xRot, boolean onGround, boolean horizontalCollision) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundMovePlayerPacket.Rot(yRot, xRot, onGround, horizontalCollision));
    }

    public static void sendInteractAttack(Entity target, boolean isShiftKeyDown) {
        var c = mc().getConnection();
        if (c != null)
            c.send(ServerboundInteractPacket.createAttackPacket(target, isShiftKeyDown));
    }

    public static void sendInteract(Entity target, boolean isShiftKeyDown, InteractionHand hand) {
        var c = mc().getConnection();
        if (c != null)
            c.send(ServerboundInteractPacket.createInteractionPacket(target, isShiftKeyDown, hand));
    }

    public static void sendUseItem(InteractionHand hand, float yRot, float xRot) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundUseItemPacket(hand, 0, yRot, xRot));
    }

    public static void sendUseItemOn(InteractionHand hand, BlockHitResult hitResult) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundUseItemOnPacket(hand, hitResult, 0));
    }

    public static void sendReleaseUseItem() {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM, BlockPos.ZERO, Direction.DOWN, 0));
    }

    public static void sendSwapWithOffhand() {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
    }

    public static void sendRespawn() {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
    }

    // drop the connection right away, IllegalDisconnect Quit mode
    public static void disconnect(String reason) {
        var c = mc().getConnection();
        if (c == null) return;
        c.getConnection().disconnect(Component.literal(reason));
    }

    public static void sendPlayerCommand(ServerboundPlayerCommandPacket.Action action) {
        var c = mc().getConnection();
        if (c != null)
            c.send(new ServerboundPlayerCommandPacket(mc().getPlayer(), action));
    }

    public static void sendPacket(Packet<?> packet) {
        var c = mc().getConnection();
        if (c != null)
            c.send(packet);
    }

    public static void sendCommand(String command) {
        var c = mc().getConnection();
        if (c != null)
            c.sendCommand(command);
    }

    public static void sendChat(String message) {
        var p = mc().getPlayer();
        if (p != null)
            p.connection.sendChat(message);
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isMovePacket(Packet<?> packet) {
        return packet instanceof ServerboundMovePlayerPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isInteractPacket(Packet<?> packet) {
        return packet instanceof ServerboundInteractPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isSwingPacket(Packet<?> packet) {
        return packet instanceof ServerboundSwingPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isUsePacket(Packet<?> packet) {
        return packet instanceof ServerboundUseItemPacket
            || packet instanceof ServerboundUseItemOnPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isUseItemPacket(Packet<?> packet) {
        return packet instanceof ServerboundUseItemPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isChatPacket(Packet<?> packet) {
        return packet instanceof ServerboundChatPacket
            || packet instanceof ServerboundChatCommandPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isInputPacket(Packet<?> packet) {
        return packet instanceof ServerboundPlayerInputPacket;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isCommandPacket(Packet<?> packet) {
        return packet instanceof ServerboundPlayerCommandPacket;
    }

    @Contract(pure = true)
    public static String packetName(Packet<?> packet) {
        String name = packet.getClass().getSimpleName();
        if (name.startsWith("Serverbound")) name = name.substring(11);
        else if (name.startsWith("Clientbound")) name = name.substring(11);
        if (name.endsWith("Packet")) name = name.substring(0, name.length() - 6);
        return name;
    }

    public static void displayClientMessage(String message) {
        var mc = mc();
        if (mc.getPlayer() != null) {
            mc.getPlayer().displayClientMessage(ravex.utility.client.ClientAlertUtility.formatChatComponent(message), false);
        }
    }

    @Contract(pure = true)
    public static boolean isAdMessage(String msg) {
        String lower = msg.toLowerCase();
        if (lower.contains("discord.gg/") || lower.contains("discord.com/invite/")) return true;
        if (lower.contains("discordapp.com/invite/")) return true;
        if (lower.matches(".*\\b(?:buy|sell|cheap|op|dupe|hack|exploit|bypass|donate|raid|free|wins|rank|vouch|trusted)\\b.*")) return true;
        if (lower.contains(".ru/") || lower.endsWith(".ru") || lower.contains(".рф") || lower.contains(".su") || lower.contains(".cfd") || lower.contains(".gdn") || lower.contains(".click") || lower.contains(".top") || lower.contains(".xyz") || lower.contains(".best")) return true;
        if (lower.contains("тг:") || lower.contains("телеграм") || lower.contains("t.me/") || lower.contains("t.me")) return true;
        if (lower.contains("вк.") || lower.contains(".vk.") || lower.contains("vk.com") || lower.contains("vkontakte")) return true;
        if (lower.contains("купить") || lower.contains("продать") || lower.contains("дюп") || lower.contains("дуп") || lower.contains("чита") || lower.contains("хак") || lower.contains("читер") || lower.contains("раздача") || lower.contains("бесплатно") || lower.contains("подарок") || lower.contains("халява")) return true;
        if (lower.contains("заходи") || lower.contains("зайди") || lower.contains("играй")) {
            if (lower.contains("сервер") || lower.contains("сервак") || lower.contains("проект") || lower.contains("топ")) return true;
        }
        if (lower.contains("топ ") && (lower.contains("проект") || lower.contains("сервер") || lower.contains("игра"))) return true;
        if (lower.contains("набор") && (lower.contains("staff") || lower.contains("админ") || lower.contains("модер") || lower.contains("хелп") || lower.contains("helper"))) return true;
        if (lower.contains("донат") || lower.contains("привилеги") || lower.contains("кейс") || lower.contains("case") || lower.contains("бан") || lower.contains("разбан")) return true;
        if (lower.contains("ип:") || lower.contains("ip:") || lower.contains("ip ")) {
            if (lower.contains(".") && (lower.contains("mc") || lower.contains("play") || lower.contains("game") || lower.contains("server"))) return true;
        }
        return false;
    }

    @Contract(pure = true)
    public static String formatComponents(ItemStack stack) {
        StringBuilder sb = new StringBuilder();
        if (stack.isEmpty()) return sb.toString();

        var components = stack.getComponents();
        boolean first = true;
        for (var entry : components) {
            if (!first) sb.append("\n");
            first = false;
            var type = entry.type();
            String typeName = type.toString();
            if (typeName.startsWith("minecraft:")) typeName = typeName.substring(10);
            Object value = entry.value();
            sb.append("§e").append(typeName).append("§7: ");
            if (value == null) {
                sb.append("§7null");
            } else {
                sb.append("§b").append(value.toString());
            }
        }
        return sb.toString();
    }

    @Nullable
    public static InteractionHand useItemHand(Packet<?> packet) {
        if (packet instanceof ServerboundUseItemPacket use) return use.getHand();
        if (packet instanceof ServerboundUseItemOnPacket use) return use.getHand();
        return null;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isPositionMove(Packet<?> packet) {
        return packet instanceof ServerboundMovePlayerPacket move && move.hasPosition();
    }

    public static Packet<?> makeMovePos(double x, double y, double z, boolean onGround, boolean hCollision) {
        return new ServerboundMovePlayerPacket.Pos(x, y, z, onGround, hCollision);
    }

    public static void setMoveOnGround(Packet<?> packet, boolean onGround) {
        if (packet instanceof ServerboundMovePlayerPacket)
            ((AccessorServerboundMovePlayerPacket) packet).setOnGround(onGround);
    }

    public static double movePacketY(Packet<?> packet) {
        if (!(packet instanceof ServerboundMovePlayerPacket)) return Double.NaN;
        return ((AccessorServerboundMovePlayerPacket) packet).getY();
    }

    public static void setMovePacketY(Packet<?> packet, double y) {
        if (packet instanceof ServerboundMovePlayerPacket)
            ((AccessorServerboundMovePlayerPacket) packet).setY(y);
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isPlayerPositionPacket(Packet<?> packet) {
        return packet instanceof ClientboundPlayerPositionPacket;
    }

    public static int playerPositionId(Packet<?> packet) {
        return packet instanceof ClientboundPlayerPositionPacket pos ? pos.id() : -1;
    }

    @Nullable
    public static Vec3 playerPosition(Packet<?> packet) {
        return packet instanceof ClientboundPlayerPositionPacket pos ? pos.change().position() : null;
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isSprintCommand(Packet<?> packet) {
        if (!(packet instanceof ServerboundPlayerCommandPacket command)) return false;
        var action = command.getAction();
        return action == ServerboundPlayerCommandPacket.Action.START_SPRINTING
            || action == ServerboundPlayerCommandPacket.Action.STOP_SPRINTING;
    }

    public static void sendStartFallFlying() {
        sendPlayerCommand(ServerboundPlayerCommandPacket.Action.START_FALL_FLYING);
    }

    public static Component literal(String text) {
        return Component.literal(text);
    }

    @Contract(value = "null -> false", pure = true)
    public static boolean isHandshakePacket(Packet<?> packet) {
        return packet instanceof ClientIntentionPacket;
    }

    @Nullable
    public static String handshakeHost(Packet<?> packet) {
        return packet instanceof ClientIntentionPacket p ? p.hostName() : null;
    }

    public static int handshakeProtocol(Packet<?> packet) {
        return packet instanceof ClientIntentionPacket p ? p.protocolVersion() : -1;
    }

    public static void setHandshakeHost(Packet<?> packet, String host) {
        if (packet instanceof ClientIntentionPacket p)
            ((AccessorClientIntentionPacket) (Object) p).setHostName(host);
    }

    public static void setHandshakeProtocol(Packet<?> packet, int protocol) {
        if (packet instanceof ClientIntentionPacket p)
            ((AccessorClientIntentionPacket) (Object) p).setProtocolVersion(protocol);
    }

    // movement the server already knows about, used for shot inheritance
    @NotNull
    public static Vector3d knownMovement(@Nullable Object entity) {
        if (!(entity instanceof Entity e)) return new Vector3d();
        Vec3 motion = e.getKnownMovement();
        return new Vector3d(motion.x, motion.y, motion.z);
    }
}
