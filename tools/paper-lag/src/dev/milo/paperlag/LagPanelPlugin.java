package dev.milo.paperlag;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Development tool for testing Milo against a real Paper server: a latency proxy on 127.0.0.1:25599 in front of the
 * server, a tick-rate limiter, and a web panel on 127.0.0.1:8765 to steer both. Not part of the Milo mod.
 */
public final class LagPanelPlugin extends JavaPlugin implements Listener {
	private static final int PROXY_PORT = 25599;
	private static final int PANEL_PORT = 8765;
	private static final double WALK_SPEED = 0.2;
	private static LagPanelPlugin instance;

	private final LagProxy proxy = new LagProxy();
	private HttpServer http;

	private volatile int tps = 20;
	private volatile boolean rejectBlocks;
	private volatile boolean walkerOn = true;
	private volatile int pendingFreezeMs;

	private long lastTickEnd;
	private final long[] tickEnds = new long[41];
	private int tickIndex;
	private int tickCount;

	private Pig walker;
	private Location walkerBase;
	private int walkTicks;
	private final List<Entity> wanderers = new ArrayList<>();

	static void log(String format, Object... args) {
		if (instance != null) {
			instance.getSLF4JLogger().info(format, args);
		}
	}

	@Override
	public void onEnable() {
		instance = this;
		proxy.delayMs = 0;
		try {
			proxy.start(PROXY_PORT, Bukkit.getPort());
			startPanel();
		} catch (IOException e) {
			getSLF4JLogger().error("Could not open the proxy or panel port", e);
			Bukkit.getPluginManager().disablePlugin(this);
			return;
		}
		Bukkit.getPluginManager().registerEvents(this, this);
		Bukkit.getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
		getSLF4JLogger().info("Join 127.0.0.1:{} for the lagged connection. Panel: http://127.0.0.1:{}/", PROXY_PORT, PANEL_PORT);
	}

	@Override
	public void onDisable() {
		if (http != null) {
			http.stop(0);
		}
	}

	/** Runs once per server tick on the main thread. */
	private void tick() {
		long now = System.nanoTime();
		synchronized (tickEnds) {
			tickEnds[tickIndex] = now;
			tickIndex = (tickIndex + 1) % tickEnds.length;
			tickCount = Math.min(tickCount + 1, tickEnds.length);
		}
		moveWalker();
		int freeze = pendingFreezeMs;
		if (freeze > 0) {
			pendingFreezeMs = 0;
			sleep(freeze);
		}
		// Stretch each tick to the chosen rate, like an overloaded server.
		int rate = tps;
		if (rate < 20 && lastTickEnd != 0) {
			long budget = 1_000_000_000L / rate;
			sleep((budget - (System.nanoTime() - lastTickEnd)) / 1_000_000L);
		}
		lastTickEnd = System.nanoTime();
	}

	private void moveWalker() {
		if (walker == null || !walker.isValid() || !walkerOn) {
			return;
		}
		int leg = walkTicks++ % 160;
		double dx = leg < 80 ? -8 + leg * WALK_SPEED : 8 - (leg - 80) * WALK_SPEED;
		walker.teleport(walkerBase.clone().add(dx, 0, 0));
	}

	private static void sleep(long ms) {
		if (ms <= 0) {
			return;
		}
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private double measuredTps() {
		synchronized (tickEnds) {
			if (tickCount < 2) {
				return 0.0;
			}
			int oldest = (tickIndex - tickCount + tickEnds.length) % tickEnds.length;
			double seconds = (System.nanoTime() - tickEnds[oldest]) / 1.0e9;
			return seconds > 0.0 ? (tickCount - 1) / seconds : 0.0;
		}
	}

	// --- test scenery, always on the main thread ---

	private Player player() {
		return Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
	}

	private void action(String name) {
		Player player = player();
		if (player == null) {
			return;
		}
		World world = player.getWorld();
		switch (name) {
			case "mobs" -> {
				EntityType[] kinds = {EntityType.PIG, EntityType.SHEEP, EntityType.COW, EntityType.CHICKEN};
				Location base = player.getLocation();
				for (int i = 0; i < 20; i++) {
					Location at = base.clone().add(-10 + (i % 10) * 2, 0, -6 - (i / 10) * 3);
					wanderers.add(world.spawnEntity(at, kinds[i % kinds.length]));
				}
			}
			case "clear" -> {
				wanderers.forEach(Entity::remove);
				wanderers.clear();
			}
			case "chest" -> openStubbornChest(player);
			case "survival" -> player.setGameMode(GameMode.SURVIVAL);
			case "creative" -> player.setGameMode(GameMode.CREATIVE);
			case "reset" -> setUpScene(player);
			case "stop" -> Bukkit.shutdown();
			default -> {
			}
		}
	}

	private void setUpScene(Player player) {
		if (walker != null) {
			walker.remove();
		}
		Location base = player.getLocation().getBlock().getLocation();
		walkerBase = base.clone().add(0.5, 0, 10.5);
		World world = player.getWorld();
		for (int x = -12; x <= 12; x++) {
			world.getBlockAt(base.clone().add(x, 0, 14)).setType(Material.SMOOTH_STONE);
		}
		world.getBlockAt(base.clone().add(0, 1, 3)).setType(Material.GOLD_BLOCK);
		walker = (Pig) world.spawnEntity(walkerBase, EntityType.PIG);
		walker.setAI(false);
		walker.setPersistent(false);
		Mob cow = (Mob) world.spawnEntity(base.clone().add(2.5, 0, 2.5), EntityType.COW);
		cow.setAI(false);
		wanderers.add(cow);
		player.getInventory().setItem(0, new ItemStack(Material.STONE, 64));
		player.sendMessage(Component.text("Milo test area ready. Panel: http://127.0.0.1:" + PANEL_PORT + "/"));
	}

	@EventHandler
	public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
		Bukkit.getScheduler().runTaskLater(this, () -> setUpScene(event.getPlayer()), 20L);
	}

	@EventHandler(ignoreCancelled = true)
	public void onBreak(BlockBreakEvent event) {
		if (rejectBlocks) {
			event.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onPlace(BlockPlaceEvent event) {
		if (rejectBlocks) {
			event.setCancelled(true);
		}
	}

	/** A chest that never lets anything out, as a protection plugin would. */
	private static final class StubbornChest implements InventoryHolder {
		private Inventory inventory;

		@Override
		public Inventory getInventory() {
			return inventory;
		}
	}

	private void openStubbornChest(Player player) {
		StubbornChest holder = new StubbornChest();
		holder.inventory = Bukkit.createInventory(holder, 27, Component.text("Chest that refuses clicks"));
		holder.inventory.setItem(13, new ItemStack(Material.DIAMOND, 5));
		player.openInventory(holder.inventory);
	}

	@EventHandler
	public void onClick(InventoryClickEvent event) {
		if (event.getInventory().getHolder() instanceof StubbornChest) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onDrag(InventoryDragEvent event) {
		if (event.getInventory().getHolder() instanceof StubbornChest) {
			event.setCancelled(true);
		}
	}

	// --- web panel ---

	private void startPanel() throws IOException {
		http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), PANEL_PORT), 0);
		http.createContext("/", this::page);
		http.createContext("/state", exchange -> send(exchange, 200, "application/json", state()));
		http.createContext("/set", this::set);
		http.createContext("/action", this::actionRequest);
		http.start();
	}

	private String state() {
		long stall = Math.max(0L, proxy.holdUntil - System.nanoTime()) / 1_000_000L;
		return String.format(Locale.ROOT,
				"{\"tps\":%d,\"delayMs\":%d,\"jitterMs\":%d,\"rejectBlocks\":%b,\"walker\":%b,"
						+ "\"measuredTps\":%.1f,\"mspt\":%.1f,\"players\":%d,\"stallLeftMs\":%d}",
				tps, proxy.delayMs, proxy.jitterMs, rejectBlocks, walkerOn, measuredTps(),
				Bukkit.getAverageTickTime(), Bukkit.getOnlinePlayers().size(), stall);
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
			walkerOn = Boolean.parseBoolean(query.get("walker"));
		}
		send(exchange, 200, "application/json", state());
	}

	private void actionRequest(HttpExchange exchange) throws IOException {
		Map<String, String> query = query(exchange);
		String name = query.getOrDefault("name", "");
		int ms = Math.clamp(parse(query.get("ms"), 1000), 50, 10_000);
		switch (name) {
			case "freeze" -> pendingFreezeMs = ms;
			case "stall" -> proxy.holdUntil = System.nanoTime() + ms * 1_000_000L;
			case "mobs", "clear", "chest", "survival", "creative", "reset", "stop" ->
					Bukkit.getScheduler().runTask(this, () -> action(name));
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
		try (InputStream in = getResource("panel.html")) {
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
