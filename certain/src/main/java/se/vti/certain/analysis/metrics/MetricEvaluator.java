/**
 * se.vti.certain
 * 
 * Copyright (C) 2025, 2026 by Gunnar Flötteröd (VTI, LiU).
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
package se.vti.certain.analysis.metrics;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.math3.stat.descriptive.DescriptiveStatistics;

import de.vandermeer.asciitable.AsciiTable;
import de.vandermeer.asciitable.CWC_FixedWidth;
import se.vti.certain.analysis.ReplicationAnalyzer;
import se.vti.certain.simulation.missionimplementation.SystemState;

/**
 * @author GunnarF
 */
public class MetricEvaluator implements ReplicationAnalyzer {

	// -------------------- MEMBERS --------------------

	private final Map<String, MetricStatistics> metrics = new LinkedHashMap<>();

	// -------------------- CONSTRUCTION --------------------

	public MetricEvaluator() {
	}

	public MetricEvaluator add(Metric metric) {
		this.metrics.put(metric.name(), new MetricStatistics(metric));
		return this;
	}

	public Map<String, DescriptiveStatistics> getStatistics() {
		var result = new LinkedHashMap<String, DescriptiveStatistics>();
		this.metrics.forEach((name, metricStatistics) -> result.put(name, metricStatistics.getStatistics()));
		return result;
	}

	// --------------- IMPLEMENTATION OF ReplicationAnalyzer ---------------

	@Override
	public String getName() {
		return this.getClass().getSimpleName();
	}

//	public void addReplication(SystemState finalState) {
//		for (var entry : this.metrics.values()) {
//			double value = entry.metric().evaluate(finalState);
//			if (Double.isFinite(value)) {
//				entry.statistics().addValue(value);
//			}
//		}
//	}
//
//	public void addReplications(Collection<? extends SystemState> finalStates) {
//		finalStates.forEach(this::addReplication);
//	}

	@Override
	public void process(List<SystemState> systemStates) {
		for (var state : systemStates) {
			for (var metricStats : this.metrics.values()) {
				double value = metricStats.getMetric().evaluate(state);
//				if (Double.isFinite(value)) {
					metricStats.getStatistics().addValue(value);
//				}
			}
		}
	}

	// -------------------- OVERRIDING OF Object --------------------

	private String format(double number) {
		return String.format(Locale.US, "%.3f", number);
	}

	@Override
	public String toString() {
		final AsciiTable table = new AsciiTable();

		table.getRenderer().setCWC(new CWC_FixedWidth().add(30).add(10).add(10).add(10).add(10));

		table.addRule();
		table.addRow("Statistic", "Mean", "StdDev", "Min", "Max");
		table.addRule();

		for (var entry : this.metrics.entrySet()) {
			var statistics = entry.getValue().getStatistics();

			table.addRow(Arrays.asList(entry.getKey(), format(statistics.getMean()),
					format(statistics.getStandardDeviation()), format(statistics.getMin()),
					format(statistics.getMax())));
		}

		table.addRule();
		return table.render();
	}
}
