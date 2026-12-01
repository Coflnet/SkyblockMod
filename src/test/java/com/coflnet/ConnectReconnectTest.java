package com.coflnet;

import CoflCore.CoflCore;
import CoflCore.CoflSkyCommand;
import CoflCore.misc.SessionManager;
import CoflCore.network.WSClientWrapper;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ConnectReconnectTest {
    private static final String RESULT = "connections after drop: ";

    /** Forked because Knot, which applies the mixins to the core, can only be started once per JVM. */
    @Test void droppedConnectionIsReopenedAfterConnectCommand(@TempDir Path dir) throws Exception {
        Path log = dir.resolve("probe.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dfabric.development=true", KnotLauncher.class.getName(), dir.toString());
        builder.environment().put("CLASSPATH", System.getProperty("java.class.path"));
        Process process = builder.directory(dir.toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile()).start();
        try {
            assertTrue(process.waitFor(90, TimeUnit.SECONDS), "probe did not finish");
        } finally {
            process.destroyForcibly().waitFor();
        }
        String output = Files.readString(log);
        assertTrue(output.contains(RESULT), output);
        assertTrue(output.contains(RESULT + "1"), "the core never reconnected after /cofl connect\n" + output);
    }

    public static final class KnotLauncher {
        public static void main(String[] args) throws Exception {
            ClassLoader loader = new Knot(EnvType.CLIENT).init(new String[]{"--gameDir", args[0]});
            Thread.currentThread().setContextClassLoader(loader);
            loader.loadClass(Probe.class.getName()).getMethod("run", String.class).invoke(null, args[0]);
            System.exit(0);
        }
    }

    public static final class Probe {
        public static void run(String dir) throws Exception {
            SessionManager.setMainPath(Path.of(dir, "sessions"));
            CoflCore.Wrapper = new WSClientWrapper(new String[0]);
            LoopbackServer server = new LoopbackServer();
            server.start();
            if (!server.started.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("server not started");

            CoflSkyCommand.connect(
                    new String[]{"connect", "ws://127.0.0.1:" + server.getPort() + "/modsocket"}, "Player");
            WebSocket first = server.opened.poll(10, TimeUnit.SECONDS);
            if (first == null) throw new IllegalStateException("connect did not reach the server");
            first.closeConnection(1006, "dropped without a close frame");

            System.out.println(RESULT + (server.opened.poll(10, TimeUnit.SECONDS) == null ? 0 : 1));
        }
    }

    private static final class LoopbackServer extends WebSocketServer {
        final CountDownLatch started = new CountDownLatch(1);
        final BlockingQueue<WebSocket> opened = new LinkedBlockingQueue<>();

        LoopbackServer() {
            super(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
        }

        @Override public void onStart() { started.countDown(); }
        @Override public void onOpen(WebSocket socket, ClientHandshake handshake) { opened.add(socket); }
        @Override public void onClose(WebSocket socket, int code, String reason, boolean remote) { }
        @Override public void onMessage(WebSocket socket, String message) { }
        @Override public void onError(WebSocket socket, Exception error) { error.printStackTrace(); }
    }
}
