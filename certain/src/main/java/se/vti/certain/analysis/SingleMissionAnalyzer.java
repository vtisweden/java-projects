/**
 * se.vti.certain
 * 
 * Copyright (C) 2026 by Gunnar Flötteröd (VTI, LiU).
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
package se.vti.certain.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.math3.stat.descriptive.DescriptiveStatistics;

import de.vandermeer.asciitable.AsciiTable;
import de.vandermeer.asciitable.CWC_FixedWidth;
import se.vti.certain.datastructures.Mission;
import se.vti.certain.datastructures.Station;
import se.vti.certain.datastructures.Vehicle;
import se.vti.certain.simulation.missionimplementation.SystemState;
import se.vti.certain.simulation.missionimplementation.VehicleMissionLog;

/**
 * @author GunnarF
 */
public class SingleMissionAnalyzer implements ReplicationAnalyzer {

	// -------------------- TYPES --------------------
//	
//	record TourStats(Vehicle vehicle, double delay_min, double chargeDeficit_kWh) implements Comparable<TourStats> {
//
//		boolean isCritical() {
//			return (this.delay_min > 0) || (this.chargeDeficit_kWh > 0);
//		}
//
//		@Override
//		public int compareTo(TourStats other) {
//			int result = Double.compare(other.chargeDeficit_kWh, this.chargeDeficit_kWh);
//			if (result == 0) {
//				result = Double.compare(other.delay_min, this.delay_min);
//			}
//			if (result == 0) {
//				result = this.vehicle.getId().compareTo(other.vehicle.getId());
//			}
//			return result;
//		};
//	}

	// -------------------- MEMBERS --------------------

//	private Set<TourStats> sortedStats = new TreeSet<>();

	private Map<Vehicle, DescriptiveStatistics> veh2delay_min = new LinkedHashMap<>();

	private Map<Vehicle, DescriptiveStatistics> veh2deficit_kWh = new LinkedHashMap<>();

	private final Mission mission;

	private final String missionAbbreviation;

	// -------------------- CONSTRUCTION --------------------

	public SingleMissionAnalyzer(Mission mission, String missionAbbreviation) {
		this.mission = mission;
		this.missionAbbreviation = missionAbbreviation;
	}

	// --------------- IMPLEMENTATION OF ReplicationAnalyzer ---------------

	@Override
	public String getName() {
		return this.getClass().getSimpleName() + "(" + this.missionAbbreviation + ")";
	}

	@Override
	public void process(List<SystemState> systemStates) {
		for (var state : systemStates) {
			for (var missionAndVehLog : state.getMission2VehicleMissionLogs().entrySet()) {
				if (this.mission.equals(missionAndVehLog.getKey())) {
					for (VehicleMissionLog log : missionAndVehLog.getValue()) {
						double delay_min = 60.0
								* ((log.arrivalAtSite_h() - log.vehicleRequestedEvent.getRequestTime_h())
										- log.drivingTimeToSite_h);
						double deficit_kWh = Math.max(0.0, -log.finalStateOfCharge_kWh());
//						var tourStats = new TourStats(log.vehicle(), delay_min, deficit_kWh);
//						if (tourStats.isCritical()) {
//							this.sortedStats.add(tourStats);
//						}
						this.veh2delay_min.computeIfAbsent(log.vehicle(), v -> new DescriptiveStatistics())
								.addValue(delay_min);
						this.veh2deficit_kWh.computeIfAbsent(log.vehicle(), v -> new DescriptiveStatistics())
								.addValue(deficit_kWh);
					}
				}
			}
		}
	}

	// -------------------- OVERRIDING OF String --------------------

	String format(double number) {
		return String.format(Locale.US, "%.3f", number);
	}

	@Override
	public String toString() {

		var vehicleSet = new LinkedHashSet<>(this.veh2delay_min.keySet());
		vehicleSet.addAll(this.veh2deficit_kWh.keySet());

		var vehicleList = new ArrayList<>(vehicleSet);
		Collections.sort(vehicleList, new Comparator<>() {
			@Override
			public int compare(Vehicle v1, Vehicle v2) {
				int result = Double.compare(veh2deficit_kWh.get(v2).getMean(), veh2deficit_kWh.get(v1).getMean());
				if (result == 0) {
					result = Double.compare(veh2delay_min.get(v2).getMean(), veh2delay_min.get(v1).getMean());
				}
				if (result == 0) {
					result = v1.getId().compareTo(v2.getId());
				}
				return result;
			}
		});

		final AsciiTable table = new AsciiTable();
		table.getRenderer().setCWC(new CWC_FixedWidth().add(25).add(25).add(25).add(25));
		table.addRule();
		table.addRow("Vehicle", "Station", "MeanDeficit[kWh]", "MeanDelay[min]");
		table.addRule();
		for (var vehicle : vehicleList) {
			table.addRow(Arrays.asList(vehicle.getId(), vehicle.getStation().getId(),
					this.format(this.veh2deficit_kWh.get(vehicle).getMean()),
					this.format(this.veh2delay_min.get(vehicle).getMean())));
		}
		table.addRule();
		StringBuffer result = new StringBuffer(table.render());

		double delayThreshold_m = 15.0;
		Set<String> outOfChargeStations = new TreeSet<>();
		Set<String> tooDelayedStations = new TreeSet<>();
		for (var vehicle : vehicleSet) {
			if (this.veh2deficit_kWh.get(vehicle).getMean() > 0.0) {
				outOfChargeStations.add(vehicle.getStation().getId());
			}
			if (this.veh2delay_min.get(vehicle).getMean() >= delayThreshold_m) {
				tooDelayedStations.add(vehicle.getStation().getId());
			}
		}
		result.append("\nout of charge stations: " + outOfChargeStations);
		result.append("\ntoo delayed stations: " + tooDelayedStations);

		return result.toString();
	}

}
