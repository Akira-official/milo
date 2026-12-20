package dev.milo.features.clock;

/** Marks an environment attribute sampler as drawing-only, so it may read the smoothed sky time. */
public interface VisualSampler {
	void milo$markVisual();
}
