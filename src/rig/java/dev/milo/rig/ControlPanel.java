package dev.milo.rig;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Web page for steering the play server by hand: tick rate, latency, jitter, one-off stalls and test scenery.
 * Listens on loopback only. Development tool; it is not part of the Milo mod.
 */
public final class ControlPanel {
	public static final int PORT = 8765;

	/** Live settings, read by the server tick and the proxy. */
	public volatile int tps = 20;
	public volatile boolean rejectBlocks;
	public volatile boolean walker = true;
	/** A one-off server freeze to apply on the next tick, in milliseconds. */
	public volatile int pendingFreezeMs;

	private final LagProxy proxy;
	private final MinecraftServer server;
	private final Consumer<String> actions;
	private final long[] tickEnds = new long[41];
	private int tickIndex;
	private int tickCount;

	public ControlPanel(MinecraftServer server, LagProxy proxy, Consumer<String> actions) {
		this.server = server;
		this.proxy = proxy;
		this.actions = actions;
	}

	private HttpServer http;

	/** The web server's dispatcher thread keeps the JVM alive, so it must be stopped with the game server. */
	public void stop() {
		if (http != null) {
			http.stop(0);
		}
	}

	public void start() throws IOException {
		http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 0);
		http.createContext("/", this::page);
		http.createContext("/state", exchange -> send(exchange, 200, "application/json", state()));
		http.createContext("/set", this::set);
		http.createContext("/action", this::action);
		http.setExecutor(null);
		http.start();
		RigServer.LOGGER.info("RIG PANEL http://127.0.0.1:{}/", PORT);
	}

	/** Called at the end of every server tick, to measure the real tick rate. */
	public synchronized void onTickEnd(long now) {
		tickEnds[tickIndex] = now;
		tickIndex = (tickIndex + 1) % tickEnds.length;
		tickCount = Math.min(tickCount + 1, tickEnds.length);
	}

	private synchronized double measuredTps() {
		if (tickCount < 2) {
			return 0.0;
		}
		int newest = (tickIndex - 1 + tickEnds.length) % tickEnds.length;
		int oldest = (tickIndex - tickCount + tickEnds.length) % tickEnds.length;
		double seconds = (System.nanoTime() - tickEnds[oldest]) / 1.0e9;
		// Include the time since the last tick, so a frozen server reads as slow at once.
		return seconds > 0.0 ? (tickCount - 1) / seconds : 0.0;
	}

	private String state() {
		long stall = Math.max(0L, proxy.holdUntil - System.nanoTime()) / 1_000_000L;
		return String.format(Locale.ROOT,
				"{\"tps\":%d,\"delayMs\":%d,\"jitterMs\":%d,\"rejectBlocks\":%b,\"walker\":%b,"
						+ "\"measuredTps\":%.1f,\"mspt\":%.1f,\"players\":%d,\"stallLeftMs\":%d}",
				tps, proxy.delayMs, proxy.jitterMs, rejectBlocks, walker, measuredTps(),
				server.getAverageTickTimeNanos() / 1.0e6, server.getPlayerCount(), stall);
	}

	private void set(HttpExchange exchange) throws IOException {
		Map<String, String> query = query(exchange);
		if (query.containsKey("tps")) {
			tps = Math.clamp(parse(query.get("tps"), 20), 1, 20);
		}
		if (query.containsKey("delayMs")) {
			proxy.delayMs = Math.clamp(parse(query.get("delayMs"), 0), 0, 1000);
		}
		if (query.containsKey("jitterMs")) {
			proxy.jitterMs = Math.clamp(parse(query.get("jitterMs"), 0), 0, 1000);
		}
		if (query.containsKey("rejectBlocks")) {
			rejectBlocks = Boolean.parseBoolean(query.get("rejectBlocks"));
		}
		if (query.containsKey("walker")) {
			walker = Boolean.parseBoolean(query.get("walker"));
		}
		send(exchange, 200, "application/json", state());
	}

	private void action(HttpExchange exchange) throws IOException {
		Map<String, String> query = query(exchange);
		String name = query.getOrDefault("name", "");
		int ms = Math.clamp(parse(query.get("ms"), 1000), 50, 10_000);
		switch (name) {
			case "freeze" -> pendingFreezeMs = ms;
			case "stall" -> proxy.holdUntil = System.nanoTime() + ms * 1_000_000L;
			case "mobs", "clear", "chest", "survival", "creative", "reset" -> server.execute(() -> actions.accept(name));
			case "stop" -> server.execute(() -> server.halt(false));
			default -> {
				send(exchange, 400, "text/plain", "unknown action");
				return;
			}
		}
		send(exchange, 200, "application/json", state());
	}

	private void page(HttpExchange exchange) throws IOException {
		if (!exchange.getRequestURI().getPath().equals("/")) {
			send(exchange, 404, "text/plain", "not found");
			return;
		}
		try (InputStream in = ControlPanel.class.getResourceAsStream("/milo_rig/panel.html")) {
			send(exchange, 200, "text/html; charset=utf-8", new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
	}

	private static Map<String, String> query(HttpExchange exchange) {
		Map<String, String> result = new HashMap<>();
		String raw = exchange.getRequestURI().getRawQuery();
		if (raw == null) {
			return result;
		}
		for (String pair : raw.split("&")) {
			int eq = pair.indexOf('=');
			if (eq > 0) {
				result.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
						URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
			}
		}
		return result;
	}

	private static int parse(String value, int fallback) {
		try {
			return value == null ? fallback : Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static void send(HttpExchange exchange, int status, String type, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", type);
		exchange.getResponseHeaders().set("Cache-Control", "no-store");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}
}
