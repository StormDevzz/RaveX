package ravex.utility.network;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import ravex.RaveX;
import ravex.mcwrapper.MinecraftWrapper;
import org.jetbrains.annotations.Nullable;
public final class ServerStatusPingTask {
    public interface Callback {
        void onResult(Result result);
    }
    public static final class Result {
        public boolean success;
        @Nullable public String error;
        public String host = "";
        public int port = 25565;
        @Nullable public Component motd;
        @Nullable public Component version;
        public int online = -1;
        public int max = -1;
        public long latencyMs = -1;
    }
    private static final long TIMEOUT_MS = 6000L;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final String address;
    private final String host;
    private final int port;
    private final Callback callback;
    private final MinecraftWrapper mc = MinecraftWrapper.getWrapper();
    private ServerData data;
    private volatile boolean finished;
    private long start;
    public ServerStatusPingTask(String address, String host, int port, Callback callback) {
        this.address = address;
        this.host = host;
        this.port = port;
        this.callback = callback;
    }
    public void start() {
        start = System.currentTimeMillis();
        data = new ServerData(address, address, ServerData.Type.OTHER);
        try {
            EventLoopGroupHolder holder = EventLoopGroupHolder.remote(mc.getOptions().useNativeTransport());
            pinger.pingServer(data, this::onData, this::onPong, holder);
        } catch (Throwable t) {
            finish(false, t.getMessage() == null ? "Ping failed" : t.getMessage());
            return;
        }
        mc.execute(this::loop);
    }
    private void loop() {
        if (finished) return;
        try {
            pinger.tick();
        } catch (Throwable t) {
            finish(false, t.getMessage() == null ? "Ping failed" : t.getMessage());
            return;
        }
        if (finished) return;
        if (System.currentTimeMillis() - start > TIMEOUT_MS) {
            if (data != null && data.motd != null) {
                finish(true, null);
            } else {
                finish(false, "Timeout");
            }
            return;
        }
        mc.execute(this::loop);
    }
    private void onData() {
    }
    private void onPong() {
        finish(true, null);
    }
    private void finish(boolean success, @Nullable String error) {
        if (finished) return;
        finished = true;
        Result result = new Result();
        result.success = success;
        result.error = error;
        result.host = host;
        result.port = port;
        if (success && data != null) {
            result.motd = data.motd;
            result.version = data.version;
            if (data.players != null) {
                result.online = data.players.online();
                result.max = data.players.max();
            }
            result.latencyMs = System.currentTimeMillis() - start;
        }
        try {
            pinger.removeAll();
        } catch (Throwable t) {
            RaveX.LOGGER.warn("[ServerStatusPingTask] removeAll failed: {}", t.getMessage());
        }
        mc.execute(() -> callback.onResult(result));
    }
}