package dev.milo.features.block;

import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Eases a block in or out when the server rejects a predicted break or place. The world itself is corrected at
 * once, exactly as in vanilla. Only the drawing of that one block is delayed for the length of the animation.
 */
public final class BlockRevert {
	private static final int MAX_GHOSTS = 32;
	/** Keeps a returning block drawn while its section mesh is rebuilt in the background. */
	private static final long REBUILD_GRACE_NANOS = 120_000_000L;

	private static final class Ghost {
		final BlockPos pos;
		final MovingBlockRenderState render = new MovingBlockRenderState();
		final boolean appearing;
		final long start;
		boolean released;

		Ghost(BlockPos pos, boolean appearing, long start) {
			this.pos = pos;
			this.appearing = appearing;
			this.start = start;
		}
	}

	private static final List<Ghost> GHOSTS = new ArrayList<>();
	private static @Nullable BlockPos deferring;

	private BlockRevert() {
	}

	/** Called around vanilla's rollback. Returns whether the change was taken over. */
	public static void beforeRollback(ClientLevel level, BlockPos pos, BlockState predicted, BlockState server) {
		boolean wasDrawn = predicted.getRenderShape() == RenderShape.MODEL;
		boolean willBeDrawn = server.getRenderShape() == RenderShape.MODEL;
		PredictionLog.rejected(Feature.BLOCK_REVERT, predicted + " -> " + server, pos);
		if (wasDrawn == willBeDrawn || GHOSTS.size() >= MAX_GHOSTS) {
			return; // a shape change or a swap between blocks: the vanilla update is clearer than any animation
		}
		Ghost ghost = new Ghost(pos.immutable(), willBeDrawn, System.nanoTime());
		ghost.render.blockPos = ghost.pos;
		ghost.render.randomSeedPos = ghost.pos;
		ghost.render.blockState = willBeDrawn ? server : predicted;
		ghost.render.biome = level.getBiome(pos);
		ghost.render.cardinalLighting = level.cardinalLighting();
		ghost.render.lightEngine = level.getLightEngine();
		removeAt(ghost.pos);
		GHOSTS.add(ghost);
		if (willBeDrawn) {
			deferring = ghost.pos;
		}
	}

	public static void afterRollback() {
		deferring = null;
	}

	/** While a block is being rolled back into view, its section is not rebuilt. */
	public static boolean isDeferred(BlockPos pos) {
		return deferring != null && deferring.equals(pos);
	}

	/** Whether a block at this position is currently easing back into view. Cheap when nothing is animating. */
	public static boolean isGrowing(BlockPos pos) {
		for (int i = 0; i < GHOSTS.size(); i++) {
			Ghost ghost = GHOSTS.get(i);
			if (ghost.appearing && ghost.pos.equals(pos)) {
				return true;
			}
		}
		return false;
	}

	public static void collectSubmits(LevelSubmitContext context) {
		if (GHOSTS.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		long duration = Milo.config().blockRevert.durationMs * 1_000_000L;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		for (int i = GHOSTS.size() - 1; i >= 0; i--) {
			Ghost ghost = GHOSTS.get(i);
			double t = (now - ghost.start) / (double) duration;
			if (ghost.appearing && t >= 1.0 && !ghost.released) {
				release(ghost);
			}
			if (t >= 1.0 && (!ghost.appearing || now - ghost.start > duration + REBUILD_GRACE_NANOS)) {
				GHOSTS.remove(i);
				continue;
			}
			double eased = 1.0 - Math.pow(1.0 - Math.min(t, 1.0), 3);
			// Just short of full size, so it never fights the real block for the same pixels.
			float scale = (float) (ghost.appearing ? eased * 0.998 : (1.0 - eased) * 0.998);
			if (scale <= 0.0F) {
				continue;
			}
			pose.pushPose();
			pose.translate(ghost.pos.getX() - camera.x + 0.5, ghost.pos.getY() - camera.y + 0.5, ghost.pos.getZ() - camera.z + 0.5);
			pose.scale(scale, scale, scale);
			pose.translate(-0.5F, -0.5F, -0.5F);
			context.submitNodeCollector().submitMovingBlock(pose, ghost.render, 0);
			pose.popPose();
		}
	}

	private static void release(Ghost ghost) {
		ghost.released = true;
		Minecraft.getInstance().levelExtractor.blockChanged(ghost.pos, 2);
	}

	private static void removeAt(BlockPos pos) {
		for (int i = GHOSTS.size() - 1; i >= 0; i--) {
			if (GHOSTS.get(i).pos.equals(pos)) {
				Ghost old = GHOSTS.remove(i);
				if (old.appearing && !old.released) {
					release(old);
				}
			}
		}
	}

	/** Makes sure no block is left undrawn, whatever happened. Safe to call at any time. */
	public static void releaseAll() {
		deferring = null;
		for (Ghost ghost : GHOSTS) {
			if (ghost.appearing && !ghost.released) {
				try {
					release(ghost);
				} catch (Throwable ignored) {
					// the level is already gone
				}
			}
		}
		GHOSTS.clear();
	}
}
