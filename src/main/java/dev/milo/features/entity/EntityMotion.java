package dev.milo.features.entity;

/** Per-entity state, created the first time the server moves an entity. */
public final class EntityMotion {
	final EntityTrack track = new EntityTrack();

	/** Leftover correction for entities the client simulates itself, such as arrows. */
	double errorX;
	double errorY;
	double errorZ;
	long errorSince;
	int errorTick;

	public EntityTrack track() {
		return track;
	}

	/** Attached to every entity by mixin. */
	public interface Holder {
		EntityMotion milo$motion();

		void milo$setMotion(EntityMotion motion);
	}
}
