package dev.milo.hud;

/** The last {@code capacity} samples of one value, oldest first. NaN marks a moment with no measurement. */
public final class History {
	private final double[] values;
	private int next;
	private int size;

	public History(int capacity) {
		values = new double[capacity];
	}

	public void add(double value) {
		values[next] = value;
		next = (next + 1) % values.length;
		size = Math.min(size + 1, values.length);
	}

	public int size() {
		return size;
	}

	public int capacity() {
		return values.length;
	}

	/** @param index 0 for the oldest sample kept, {@code size() - 1} for the newest */
	public double get(int index) {
		if (index < 0 || index >= size) {
			throw new IndexOutOfBoundsException(index);
		}
		return values[(next - size + index + values.length) % values.length];
	}

	/** The largest measured value, or 0 when there is none. */
	public double max() {
		double max = 0.0;
		for (int i = 0; i < size; i++) {
			double value = get(i);
			if (value > max) {
				max = value;
			}
		}
		return max;
	}

	public void clear() {
		next = 0;
		size = 0;
	}
}
