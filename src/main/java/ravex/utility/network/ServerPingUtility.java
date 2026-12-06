package ravex.utility.network;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import ravex.RaveX;
import org.jetbrains.annotations.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
public final class ServerPingUtility {
    private ServerPingUtility() {}
    public static final class Result {
        public boolean success;
        @Nullable public String error;
        public String host = "";
        public int port = 25565;
        public String versionName = "";
        public int protocol = -1;
        public int online = -1;
        public int max = -1;
        public String description = "";
        public long latencyMs = -1;
    }
    public static Result ping(String address) {
        Result result = new Result();
        ServerAddress serverAddress;
        try {
            serverAddress = ServerAddress.parseString(address);
        } catch (Throwable t) {
            result.success = false;
            result.error = "Invalid address";
            return result;
        }
        String host = serverAddress.getHost();
        int port = serverAddress.getPort();
        result.host = host;
        result.port = port;

        InetSocketAddress target;
        try {
            Optional<ResolvedServerAddress> resolved = ServerNameResolver.DEFAULT.resolveAddress(serverAddress);
            if (resolved.isEmpty()) {
                result.success = false;
                result.error = "Unknown host";
                return result;
            }
            target = resolved.get().asInetSocketAddress();
            result.host = resolved.get().getHostName();
            result.port = resolved.get().getPort();
        } catch (Throwable t) {
            result.success = false;
            result.error = t.getMessage() == null ? "Resolve failed" : t.getMessage();
            return result;
        }

        try (Socket socket = new Socket()) {
            socket.connect(target, 6000);
            socket.setSoTimeout(6000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            ByteArrayOutputStream body = new ByteArrayOutputStream();
            DataOutputStream d = new DataOutputStream(body);
            writeVarInt(d, 0x00);
            writeVarInt(d, SharedConstants.getCurrentVersion().protocolVersion());
            writeString(d, host);
            d.writeShort(port);
            writeVarInt(d, 1);
            writePacket(out, body);

            body = new ByteArrayOutputStream();
            d = new DataOutputStream(body);
            writeVarInt(d, 0x01);
            writePacket(out, body);

            DataInputStream status = readPacket(in);
            readVarInt(status);
            String json = readString(status);
            parseStatus(result, json);

            try {
                long payload = System.currentTimeMillis();
                body = new ByteArrayOutputStream();
                d = new DataOutputStream(body);
                writeVarInt(d, 0x01);
                d.writeLong(payload);
                writePacket(out, body);
                long sentAt = System.currentTimeMillis();
                DataInputStream pong = readPacket(in);
                readVarInt(pong);
                pong.readLong();
                result.latencyMs = System.currentTimeMillis() - sentAt;
            } catch (IOException ignored) {
                result.latencyMs = -1;
            }

            result.success = true;
        } catch (IOException e) {
            result.success = false;
            result.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        } catch (Throwable t) {
            result.success = false;
            result.error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        }
        return result;
    }
    private static void parseStatus(Result result, String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has("version") && root.get("version").isJsonObject()) {
                JsonObject v = root.getAsJsonObject("version");
                if (v.has("name")) result.versionName = v.get("name").getAsString();
                if (v.has("protocol")) result.protocol = v.get("protocol").getAsInt();
            }
            if (root.has("players") && root.get("players").isJsonObject()) {
                JsonObject p = root.getAsJsonObject("players");
                if (p.has("online")) result.online = p.get("online").getAsInt();
                if (p.has("max")) result.max = p.get("max").getAsInt();
            }
            if (root.has("description")) result.description = componentToText(root.get("description"));
        } catch (Throwable t) {
            RaveX.LOGGER.warn("[ServerPingUtility] failed to parse status json: {}", t.getMessage());
        }
    }
    private static String componentToText(JsonElement element) {
        if (element == null || element.isJsonNull()) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement e : element.getAsJsonArray()) sb.append(componentToText(e));
            return sb.toString();
        }
        if (element.isJsonObject()) {
            JsonObject o = element.getAsJsonObject();
            StringBuilder sb = new StringBuilder();
            if (o.has("text")) sb.append(o.get("text").getAsString());
            if (o.has("extra")) sb.append(componentToText(o.get("extra")));
            return sb.toString();
        }
        return "";
    }
    private static DataInputStream readPacket(DataInputStream in) throws IOException {
        int length = readVarInt(in);
        byte[] buffer = new byte[length];
        in.readFully(buffer);
        return new DataInputStream(new ByteArrayInputStream(buffer));
    }
    private static String readString(DataInputStream in) throws IOException {
        int length = readVarInt(in);
        byte[] buffer = new byte[length];
        in.readFully(buffer);
        return new String(buffer, StandardCharsets.UTF_8);
    }
    private static void writePacket(DataOutputStream out, ByteArrayOutputStream body) throws IOException {
        byte[] bytes = body.toByteArray();
        writeVarInt(out, bytes.length);
        out.write(bytes);
        out.flush();
    }
    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }
    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }
    private static int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        int shift = 0;
        byte current;
        do {
            current = in.readByte();
            value |= (current & 0x7F) << shift;
            shift += 7;
            if (shift > 35) throw new IOException("VarInt too big");
        } while ((current & 0x80) != 0);
        return value;
    }
}
