/**
 * se.vti.utils
 * 
 * Copyright (C) 2023-2026 by Gunnar Flötteröd (VTI, LiU).
 * 
 * VTI = Swedish National Road and Transport Institute
 * LiU = Linköping University, Sweden
 * 
 * This program is free software: you can redistribute it and/or modify it under the terms
 * of the GNU General Public License as published by the Free Software Foundation, either 
 * version 3 of the License, or (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License along with this program.
 * If not, see <https://www.gnu.org/licenses/>. See also COPYING and WARRANTY file.
 */
package se.vti.utils.misc.metropolishastings.terminationcriteria;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.ToDoubleFunction;

import se.vti.utils.misc.fileio.FileAppender;

/**
 * @author GunnarF
 * 
 * @param <X>
 */
public class BlockAverageTerminationCriterion<X> implements TerminationCriterion<X> {

	// -------------------- CONFIGURATION PARAMETERS --------------------

	private ToDoubleFunction<X> extractor = null;

	private long minSamples = 10 * 1000;

	private double standardizedMeanTolerance = 0.1;

	private double relativeVarianceTolerance = 0.1;

	private long checkInterval = 1000;

	private FileAppender statsLogger = null;

	private boolean runIndefinitely = false;

	private long minNumberOfStableIterations = 0;

	// --------------- INTERNAL STATES, PACKAGE PRIVATE FOR TESTING ---------------

	long iterations;

//	final List<Double> samples = new ArrayList<>();
	final List<Double> sampleSum = new ArrayList<>();
	final List<Double> sampleSquareSum = new ArrayList<>();

	boolean stabilized = false;

	Integer burnInIteration;
	Double stabilizationMeanRange;
	Double stabilizationVarianceRange;
	Double threeWindowMeanRange;
	Double threeWindowVarianceRange;
	Double stabilizedMean;

	// -------------------- CONSTRUCTION AND CONFIGURATION --------------------

	public BlockAverageTerminationCriterion() {
	}

	public BlockAverageTerminationCriterion<X> setExtractor(ToDoubleFunction<X> extractor) {
		this.extractor = extractor;
		return this;
	}

	public BlockAverageTerminationCriterion<X> setMinSamples(long minSamples) {
		if (minSamples % 10 != 0) {
			throw new IllegalArgumentException("minSamples must be a multiple of ten.");
		}
		this.minSamples = minSamples;
		return this;
	}

	public BlockAverageTerminationCriterion<X> setStandardizedMeanTolerance(double tol) {
		this.standardizedMeanTolerance = tol;
		return this;
	}

	public BlockAverageTerminationCriterion<X> setRelativeVarianceTolerance(double tol) {
		this.relativeVarianceTolerance = tol;
		return this;
	}

	public BlockAverageTerminationCriterion<X> setCheckInterval(long interval) {
		if (interval % 10 != 0) {
			throw new IllegalArgumentException("checkInterval must be a multiple of ten.");
		}
		this.checkInterval = interval;
		return this;
	}

	public BlockAverageTerminationCriterion<X> setConvergenceStatsFileName(String file) {
		if (file == null) {
			this.statsLogger = null;
		} else {
			try {
				this.statsLogger = new FileAppender(file);
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		}
		return this;
	}

	public BlockAverageTerminationCriterion<X> setRunIndefinitely(boolean runIndefinitely) {
		this.runIndefinitely = runIndefinitely;
		return this;
	}

	public BlockAverageTerminationCriterion<X> setMinNumberOfStableIterations(long minNumberOfStableIterations) {
		this.minNumberOfStableIterations = minNumberOfStableIterations;
		return this;
	}

	// --------------- IMPLEMENTATION OF TerminationCriterion ---------------

	@Override
	public void start() {
		this.iterations = 0;
//		this.samples.clear();

		this.sampleSum.clear();
		this.sampleSquareSum.clear();

		this.stabilized = false;
		if (this.statsLogger != null) {
			this.statsLogger.appendLine(
					"iteration\tburnInIteration\tstabilizationMeanRange\tstabilizationVarianceRange\tthreeWindowMeanRange"
							+ "\tthreeWindowVarianceRange\tmeanTolerance\tvarianceTolerance\tstabilized\tstableMean");
		}
	}

	@Override
	public void processState(X state, double logWeight) {

		this.iterations++;
		double sample = (this.extractor == null) ? logWeight : this.extractor.applyAsDouble(state);

//		this.samples.add(sample);
		this.accumulate(this.sampleSum, sample);
		this.accumulate(this.sampleSquareSum, sample * sample);

		if ((this.sampleSum.size() >= this.minSamples) && (this.sampleSum.size() % this.checkInterval == 0)) {
			checkStabilization();
			if (this.statsLogger != null) {
				this.statsLogger.appendLine(this.iterations + "\t" + this.nullToNothing(this.burnInIteration) + "\t"
						+ this.stabilizationMeanRange + "\t" + this.stabilizationVarianceRange + "\t"
						+ this.nullToNothing(this.threeWindowMeanRange) + "\t"
						+ this.nullToNothing(this.threeWindowVarianceRange) + "\t" + this.standardizedMeanTolerance
						+ "\t" + this.relativeVarianceTolerance + "\t" + this.stabilized + "\t"
						+ this.nullToNothing(this.stabilizedMean));
			}
		}
	}

	@Override
	public void end() {
	}

	@Override
	public boolean terminate() {
		return this.stabilized && !this.runIndefinitely;
	}

	private void checkStabilization() {

		int _N = this.sampleSum.size();

		List<Double> stabilizationCheckMeans = new ArrayList<>();
		List<Double> stabilizationCheckVariances = new ArrayList<>();
		List<Integer> cutIndices = new ArrayList<>();

		for (int initialPercent = 0; initialPercent <= 60; initialPercent += 10) {
			int start = (int) (0.01 * initialPercent * _N);
			Stats stats = computeStats(start, _N);
			stabilizationCheckMeans.add(stats.mean);
			stabilizationCheckVariances.add(stats.variance);
			cutIndices.add(start);
		}

		double smallestToleranceViolation = Double.POSITIVE_INFINITY;

		this.stabilized = false;

		this.burnInIteration = null;
		this.stabilizedMean = null;
		this.stabilizationMeanRange = null;
		this.stabilizationVarianceRange = null;
		this.threeWindowMeanRange = null;
		this.threeWindowVarianceRange = null;

		for (int i = 0; (i < stabilizationCheckMeans.size() - 2) && !this.stabilized; i++) {

			int burnInIndex = cutIndices.get(i + 1);

			// extract stabilization statistics

			final double stabilizationMeanRange;
			final double stabilizationVarianceRange;
			{
				double stabilizationMeanVariance = mean(stabilizationCheckVariances.get(i),
						stabilizationCheckVariances.get(i + 1), stabilizationCheckVariances.get(i + 2));
				stabilizationMeanRange = (max(stabilizationCheckMeans.get(i), stabilizationCheckMeans.get(i + 1),
						stabilizationCheckMeans.get(i + 2))
						- min(stabilizationCheckMeans.get(i), stabilizationCheckMeans.get(i + 1),
								stabilizationCheckMeans.get(i + 2)))
						/ (Math.sqrt(stabilizationMeanVariance) + 1e-8);
				stabilizationVarianceRange = (max(stabilizationCheckVariances.get(i),
						stabilizationCheckVariances.get(i + 1), stabilizationCheckVariances.get(i + 2))
						- min(stabilizationCheckVariances.get(i), stabilizationCheckVariances.get(i + 1),
								stabilizationCheckVariances.get(i + 2)))
						/ (stabilizationMeanVariance + 1e-8);
			}

			// extract three window statistics

			final double threeWindowMeanRange;
			final double threeWindowVarianceRange;
			{
				int start = burnInIndex;
				int remaining = _N - start;
				int _L = remaining / 3;

				Stats w1 = this.computeStats(start, start + _L);
				Stats w2 = this.computeStats(start + _L, start + 2 * _L);
				Stats w3 = this.computeStats(start + 2 * _L, _N);

				double threeWindowMeanVariance = mean(w1.variance, w2.variance, w3.variance);
				threeWindowMeanRange = (this.max(w1.mean, w2.mean, w3.mean) - this.min(w1.mean, w2.mean, w3.mean))
						/ (Math.sqrt(threeWindowMeanVariance) + 1e-8);
				threeWindowVarianceRange = (this.max(w1.variance, w2.variance, w3.variance)
						- this.min(w1.variance, w2.variance, w3.variance)) / (threeWindowMeanVariance + 1e-8);
			}

			// book-keep smallest tolerance violation independently of stabilization

			double toleranceViolation = this.max(stabilizationMeanRange - this.standardizedMeanTolerance,
					stabilizationVarianceRange - this.relativeVarianceTolerance,
					threeWindowMeanRange - this.standardizedMeanTolerance,
					threeWindowVarianceRange - this.relativeVarianceTolerance);

			if (toleranceViolation < smallestToleranceViolation) {
				this.burnInIteration = burnInIndex;
				this.stabilizedMean = stabilizationCheckMeans.get(i + 1);
				this.stabilizationMeanRange = stabilizationMeanRange;
				this.stabilizationVarianceRange = stabilizationVarianceRange;
				this.threeWindowMeanRange = threeWindowMeanRange;
				this.threeWindowVarianceRange = threeWindowVarianceRange;
				smallestToleranceViolation = toleranceViolation;
			}

			// check stabilization

			this.stabilized = (toleranceViolation <= 0.0)
					&& (this.sampleSum.size() - burnInIndex >= this.minNumberOfStableIterations);
		}
	}

	// -------------------- INTERNALS --------------------

	private void accumulate(List<Double> target, double addend) {
		if (target.size() > 0) {
			target.add(target.getLast() + addend);
		} else {
			target.add(addend);
		}
	}

	private double getCumulative(List<Double> data, int toIndexExcluded) {
		if (toIndexExcluded > 0) {
			return data.get(toIndexExcluded - 1);
		} else {
			return 0.0;
		}

	}

	private String nullToNothing(Object obj) {
		return (obj == null) ? "" : obj.toString();
	}

	private static class Stats {
		final double mean;
		final double variance;

		Stats(double mean, double variance) {
			this.mean = mean;
			this.variance = variance;
		}
	}

	private Stats computeStats(int from, int to) {
		int n = to - from;

//		double sum = 0.0;
//		for (int i = from; i < to; i++) {
//			sum += this.samples.get(i);
//		}
//		double mean = sum / n;
		double sum = this.getCumulative(this.sampleSum, to) - this.getCumulative(this.sampleSum, from);
		double mean = sum / n;
//		if (Math.abs(secondMean - mean) / (secondMean + mean) > 1e-8) {
//			throw new RuntimeException(
//					"Too large error in recursive mean calculation: " + (secondMean - mean) / (secondMean + mean));
//		}
//		System.out.print(Math.abs(secondMean - mean) + "\t");

//		double varSum = 0.0;
//		for (int i = from; i < to; i++) {
//			double d = this.samples.get(i) - mean;
//			varSum += d * d;
//		}
//		double variance = varSum / Math.max(n - 1, 1);
		double variance = ((this.getCumulative(this.sampleSquareSum, to)
				- this.getCumulative(this.sampleSquareSum, from)) - sum * sum / n) / Math.max(n - 1, 1);
		variance = Math.max(0.0, variance); // hedge against numerical problems
		// if (Math.abs(secondVariance - variance) / (secondVariance + variance) > 1e-8)
		// {
//			throw new RuntimeException("Too large error in recursive mean calculation: "
//					+ (secondVariance - variance) / (secondVariance + variance));
//		}
//		System.out.println(Math.abs(secondVariance - variance));

		return new Stats(mean, variance);
	}

	private double max(double a, double b, double c) {
		return Math.max(a, Math.max(b, c));
	}

	private double max(double a, double b, double c, double d) {
		return Math.max(Math.max(a, b), Math.max(c, d));
	}

	private double min(double a, double b, double c) {
		return Math.min(a, Math.min(b, c));
	}

	private double mean(double... values) {
		return Arrays.stream(values).average().getAsDouble();
	}

	// -------------------- TESTING/EXPLORATION --------------------

	private static class Process {

		final double scale;
		final double offset;
		final double rate;
		final Random rnd;

		int k = 0;

		Process(double scale, double offset, double rate, Random rnd) {
			this.scale = scale;
			this.offset = offset;
			this.rate = rate;
			this.rnd = rnd;
		}

		double next() {
			return this.scale * Math.exp(-this.rate * this.k++) + this.offset + this.rnd.nextGaussian();
		}
	}

	public static void main(String[] args) throws IOException {
		var rnd = new Random();

		var allXLists = new ArrayList<List<Double>>();
		System.out.println("stabilizationMean\tstabilizationVar\tthreeWindowMean\tthreeWindowVar");
		for (int r = 0; r < 20; r++) {
			double scale = rnd.nextDouble(-10, 10);
			double offset = rnd.nextDouble(-10, 10);
			double rate = 1.0 / rnd.nextDouble(10, 10_000);
			var process = new Process(scale, offset, rate, rnd);
			var criterion = new BlockAverageTerminationCriterion<Double>().setCheckInterval(1000)
					.setExtractor(x -> x.doubleValue()).setMinSamples(10_000).setRelativeVarianceTolerance(0.1)
					.setStandardizedMeanTolerance(0.1)
					.setConvergenceStatsFileName("./convergenceStats/" + r + ".convergenceStats.tsv");
			int k = 0;
			var xList = new ArrayList<Double>();
			criterion.start();
			while (!criterion.terminate() && k < 1_000_000) {
				double x = process.next();
				xList.add(x);
				criterion.processState(x, x);
				if (criterion.terminate()) {
					System.out.println(criterion.stabilizationMeanRange + "\t" + criterion.stabilizationVarianceRange
							+ "\t" + criterion.threeWindowMeanRange + "\t" + criterion.threeWindowVarianceRange);
				}
				k++;
			}
			allXLists.add(xList);
		}

		var writer = new PrintWriter("data.tsv");
		int maxK = allXLists.stream().mapToInt(l -> l.size()).max().getAsInt();
		for (int k = 0; k < maxK; k++) {
			writer.print(k + "\t");
			for (var xList : allXLists) {
				if (xList.size() > k) {
					writer.print(xList.get(k));
				}
				writer.print("\t");
			}
			writer.println();
		}
		writer.flush();
		writer.close();
	}
}