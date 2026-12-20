package dev.milo.util;

/** Fixed-size rolling mean that never allocates after construction. */
public final class RollingAverage {
	private final double[] samples;
	private int count;
	private int next;
	private double sum;

	public RollingAverage(int size) {
		samples = new double[size];
	}

	public void add(double value) {
		if (count == samples.length) {
			sum -= samples[next];
		} else {
			count++;
		}
		samples[next] = value;
		sum += value;
		next = (next + 1) % samples.length;
	}

	public void clear() {
		count = 0;
		next = 0;
		sum = 0.0;
	}

	public boolean isEmpty() {
		return count == 0;
	}

	public double get() {
		return count == 0 ? 0.0 : sum / count;
	}
}
