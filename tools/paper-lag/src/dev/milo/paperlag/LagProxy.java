package dev.milo.paperlag;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Random;
import java.util.concurrent.LinkedBlockingQueue;

/** Loopback TCP relay that delays data. Order is kept, as on a real TCP connection. */
public final class LagProxy {
	public volatile int delayMs = 40;
	public volatile int jitterMs;
	/** Until this System.nanoTime(), nothing is delivered in either direction: a network stall. */
	public volatile long holdUntil;

	private record Chunk(byte[] data, long due) {
	}

	public void start(int listenPort, int targetPort) throws IOException {
		InetAddress loopback = InetAddress.getLoopbackAddress();
		ServerSocket listener = new ServerSocket(listenPort, 5, loopback);
		daemon("rig-proxy", () -> {
			while (true) {
				Socket client = listener.accept();
				Socket server = new Socket(loopback, targetPort);
				client.setTcpNoDelay(true);
				server.setTcpNoDelay(true);
				relay(client, server, 1);
				relay(server, client, 2);
			}
		});
	}

	private void relay(Socket from, Socket to, long seed) {
		LinkedBlockingQueue<Chunk> queue = new LinkedBlockingQueue<>();
		Random random = new Random(seed);
		daemon("rig-proxy-read", () -> {
			try (InputStream in = from.getInputStream()) {
				byte[] buffer = new byte[65536];
				int read;
				while ((read = in.read(buffer)) >= 0) {
					int jitter = jitterMs;
					long delay = delayMs + (jitter > 0 ? random.nextInt(jitter) : 0);
					long due = Math.max(System.nanoTime() + delay * 1_000_000L, holdUntil);
					queue.add(new Chunk(java.util.Arrays.copyOf(buffer, read), due));
				}
			} finally {
				queue.add(new Chunk(null, 0));
			}
		});
		daemon("rig-proxy-write", () -> {
			try (OutputStream out = to.getOutputStream()) {
				Chunk chunk;
				while ((chunk = queue.take()).data != null) {
					long wait = chunk.due - System.nanoTime();
					if (wait > 0) {
						Thread.sleep(wait / 1_000_000L, (int) (wait % 1_000_000L));
					}
					out.write(chunk.data);
					out.flush();
				}
			}
		});
	}

	private interface Task {
		void run() throws Exception;
	}

	private static void daemon(String name, Task task) {
		Thread thread = new Thread(() -> {
			try {
				task.run();
			} catch (Exception e) {
				LagPanelPlugin.log("{} ended: {}", name, e.toString());
			}
		}, name);
		thread.setDaemon(true);
		thread.start();
	}
}
