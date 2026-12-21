package dev.milo.features.instant;

import dev.milo.core.Feature;
import dev.milo.core.PredictionLog;
import dev.milo.mixin.AbstractArrowInvoker;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client-only stand-ins ("ghosts") for things the server is about to spawn because of the player: thrown
 * projectiles, tossed items and block drops. A ghost appears at once and flies with vanilla's own physics. When the
 * server's real entity arrives, it is hidden while it retraces the ghost's flight one round trip later, and shown
 * again (the ghost gliding onto it) once both have landed, or at once if it went somewhere else.
 *
 * <p>Ghosts live only in the client's world under negative ids the server never uses. They cannot be targeted or
 * picked up, and nothing about them is ever sent to the server.
 */
public final class Ghosts {
	/** Ghost ids count down from here; server entity ids are never negative. */
	private static final int FIRST_ID = -1_000_000;
	private static final double LINK_DISTANCE = 2.5;
	private static final int SLIDE_TICKS = 3;
	private static final long MAX_LINKED_NANOS = 6_000_000_000L;

	private static final class Ghost {
		final Entity entity;
		final Feature feature;
		final GhostPath path = new GhostPath();
		final long born;
		final long window;
		final Vec3 spawn;
		final double limit;
		final @Nullable ItemStack expected;
		final @Nullable BlockPos origin;
		final @Nullable BlockState originState;
		int realId = Integer.MIN_VALUE;
		long linkedAt;
		int slide = -1;
		boolean alive = true;

		Ghost(Entity entity, Feature feature, double limit, @Nullable ItemStack expected, @Nullable BlockPos origin, @Nullable BlockState originState) {
			this.entity = entity;
			this.feature = feature;
			this.limit = limit;
			this.expected = expected;
			this.origin = origin;
			this.originState = originState;
			this.born = System.nanoTime();
			this.window = Instant.replyNanos();
			this.spawn = entity.position();
			path.record(entity.getX(), entity.getY(), entity.getZ());
		}
	}

	private static final List<Ghost> GHOSTS = new ArrayList<>();
	private static final IntSet HIDDEN = new IntOpenHashSet();
	private static int nextId = FIRST_ID;

	private Ghosts() {
	}

	/**
	 * Adds a ghost to the client's world.
	 *
	 * @param limit how far the real entity may stray from the ghost's flight and still count as the same one
	 * @param expected for items: the stack the real item must carry, or the ghost is dropped as soon as it differs
	 * @param origin for block drops: the broken block, whose return means the break was refused
	 */
	public static void spawn(Entity ghost, Feature feature, double limit, @Nullable ItemStack expected, @Nullable BlockPos origin,
			@Nullable BlockState originState) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		ghost.setId(nextId--);
		if (nextId > 0 || nextId < FIRST_ID - 100_000_000) {
			nextId = FIRST_ID;
		}
		level.addEntity(ghost);
		GHOSTS.add(new Ghost(ghost, feature, limit, expected, origin, originState));
		PredictionLog.made(feature);
	}

	public static boolean isGhost(Entity entity) {
		return entity.getId() <= FIRST_ID;
	}

	/** Whether this real entity is being stood in for by a ghost, and must not be drawn. */
	public static boolean hidden(Entity entity) {
		return !HIDDEN.isEmpty() && HIDDEN.contains(entity.getId());
	}

	/** A ghost projectile hit something: it is gone, as the real one will be when it gets there. */
	public static void impact(Entity ghost) {
		for (Ghost g : GHOSTS) {
			if (g.entity == ghost) {
				g.path.end();
				removeEntity(g);
				return;
			}
		}
	}

	/** Called for every entity the client adds. Pairs a newly arrived server entity with the ghost it matches. */
	public static void onEntityLoad(Entity real) {
		if (GHOSTS.isEmpty() || real.getId() < 0) {
			return;
		}
		long now = System.nanoTime();
		Ghost best = null;
		double bestDistance = LINK_DISTANCE;
		for (Ghost g : GHOSTS) {
			if (g.realId != Integer.MIN_VALUE || g.slide >= 0 || g.entity.getType() != real.getType() || now - g.born > g.window) {
				continue;
			}
			if (real instanceof Projectile projectile && projectile.getOwner() != Minecraft.getInstance().player) {
				continue;
			}
			double distance = real.position().distanceTo(g.spawn);
			if (distance <= bestDistance) {
				best = g;
				bestDistance = distance;
			}
		}
		if (best != null) {
			best.realId = real.getId();
			best.linkedAt = now;
			HIDDEN.add(real.getId());
		}
	}

	/** Called once per client tick, after the world has ticked. */
	public static void tick() {
		if (GHOSTS.isEmpty()) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			clear();
			return;
		}
		long now = System.nanoTime();
		Iterator<Ghost> iterator = GHOSTS.iterator();
		while (iterator.hasNext()) {
			Ghost g = iterator.next();
			try {
				if (!g.feature.active()) {
					finish(g);
					iterator.remove();
					continue;
				}
				if (update(level, g, now)) {
					iterator.remove();
				}
			} catch (Throwable t) {
				finish(g);
				iterator.remove();
				g.feature.fail(t);
			}
		}
	}

	/** Returns true when the ghost is done. */
	private static boolean update(ClientLevel level, Ghost g, long now) {
		Entity ghost = g.entity;
		if (g.alive && ghost.isRemoved()) {
			g.alive = false;
			g.path.end();
		}
		if (g.alive && g.slide < 0) {
			g.path.record(ghost.getX(), ghost.getY(), ghost.getZ());
			if (resting(ghost)) {
				g.path.end();
			}
		}

		Entity real = g.realId == Integer.MIN_VALUE ? null : level.getEntity(g.realId);

		if (g.slide >= 0) {
			if (real == null || real.isRemoved() || g.slide == 0 || !g.alive) {
				finish(g);
				return true;
			}
			// Glide the ghost onto the real entity, then swap.
			Vec3 to = real.position();
			Vec3 from = ghost.position();
			ghost.setDeltaMovement(Vec3.ZERO);
			ghost.setPos(from.lerp(to, 1.0 / (g.slide + 1)));
			g.slide--;
			return false;
		}

		if (g.realId == Integer.MIN_VALUE) {
			boolean refused = g.origin != null && level.getBlockState(g.origin) == g.originState;
			if (refused || now - g.born > g.window) {
				PredictionLog.rejected(g.feature, refused ? "break refused for ghost" : "nothing arrived for ghost", null);
				finish(g);
				return true;
			}
			return false;
		}

		if (real == null || real.isRemoved()) {
			finish(g); // the real one already hit or was picked up
			return true;
		}
		if (g.expected != null && real instanceof ItemEntity item && !item.getItem().isEmpty() && !ItemStack.matches(item.getItem(), g.expected)) {
			PredictionLog.rejected(g.feature, "server dropped something else for ghost", null);
			finish(g);
			return true;
		}
		GhostPath.Verdict verdict = g.path.judge(real.tickCount, real.getX(), real.getY(), real.getZ(), resting(real), g.limit);
		if (verdict == GhostPath.Verdict.RELEASE || now - g.linkedAt > MAX_LINKED_NANOS) {
			if (g.alive) {
				g.slide = SLIDE_TICKS;
				return false;
			}
			finish(g);
			return true;
		}
		return false;
	}

	private static boolean resting(Entity entity) {
		if (entity instanceof AbstractArrow arrow) {
			return ((AbstractArrowInvoker) arrow).milo$isInGround();
		}
		return entity instanceof ItemEntity && entity.onGround() && entity.getDeltaMovement().lengthSqr() < 1.0e-4;
	}

	/** Shows the real entity again and takes the ghost out of the world. */
	private static void finish(Ghost g) {
		if (g.realId != Integer.MIN_VALUE) {
			HIDDEN.remove(g.realId);
		}
		removeEntity(g);
	}

	private static void removeEntity(Ghost g) {
		if (g.alive) {
			g.alive = false;
			ClientLevel level = Minecraft.getInstance().level;
			if (level != null && !g.entity.isRemoved()) {
				level.removeEntity(g.entity.getId(), Entity.RemovalReason.DISCARDED);
			}
		}
	}

	public static int count() {
		return GHOSTS.size();
	}

	public static void clear() {
		GHOSTS.clear();
		HIDDEN.clear();
	}
}
