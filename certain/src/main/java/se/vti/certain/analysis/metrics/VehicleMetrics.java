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
package se.vti.certain.analysis.metrics;

import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import se.vti.certain.datastructures.Mission;
import se.vti.certain.simulation.missionimplementation.SystemState;
import se.vti.certain.simulation.missionimplementation.VehicleMissionLog;

/**
 * @author GunnarF
 */
public class VehicleMetrics {

	private VehicleMetrics() {
	}

	public static Metric createAverageMetric(String name, Predicate<Mission> missionFilter,
			Predicate<VehicleMissionLog> logFilter, ToDoubleFunction<VehicleMissionLog> valueFunction) {
		return new Metric() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public double evaluate(SystemState state) {
				double sum = 0.0;
				int count = 0;
				for (var entry : state.getMission2VehicleMissionLogs().entrySet()) {
					if (missionFilter.test(entry.getKey())) {
						for (var log : entry.getValue()) {
							if (logFilter.test(log)) {
								sum += valueFunction.applyAsDouble(log);
								count++;
							}
						}
					}
				}
				return (count == 0) ? 0.0 : (sum / count);
			}
		};
	}

	public static final String VEH_DELAY_MIN = "Avg. veh. delay [min]";

	public static final String VEHS_OUT_OF_CHARGE = "Vehs. out of charge [%]";

	public static final String DEFICIT_SOC = "Avg. deficit SOC [kWh]";

	public static Metric createAverageVehicleDelay_min() {
		return VehicleMetrics.createAverageMetric(VEH_DELAY_MIN, mission -> true, log -> true,
				log -> 60.0 * (log.arrivalAtSite_h() - log.vehicleRequestedEvent.getRequestTime_h()));
	}

	public static Metric createVehsOutOfChargeShare() {
		return VehicleMetrics.createAverageMetric(VEHS_OUT_OF_CHARGE, mission -> true, log -> true,
				log -> log.finalStateOfCharge_kWh() < 0.0 ? 100.0 : 0.0);
	}

	public static Metric createAverageDeficitSOC() {
		return VehicleMetrics.createAverageMetric(DEFICIT_SOC, mission -> true,
				log -> log.finalStateOfCharge_kWh() < 0.0, log -> -log.finalStateOfCharge_kWh());
	}

	public static Metric createAverageVehicleDelay_min(Mission mission, String missionShortName) {
		return VehicleMetrics.createAverageMetric(missionShortName + ":" + VEH_DELAY_MIN, m -> (m == mission),
				log -> true, log -> 60.0 * (log.arrivalAtSite_h() - log.vehicleRequestedEvent.getRequestTime_h()));
	}

	public static Metric createVehsOutOfChargeShare(Mission mission, String missionShortName) {
		return VehicleMetrics.createAverageMetric(missionShortName + ":" + VEHS_OUT_OF_CHARGE, (m -> m == mission),
				log -> true, log -> log.finalStateOfCharge_kWh() < 0.0 ? 100.0 : 0.0);
	}

	public static Metric createAverageDeficitSOC(Mission mission, String missionShortName) {
		return VehicleMetrics.createAverageMetric(missionShortName + ":" + DEFICIT_SOC, m -> (m == mission),
				log -> log.finalStateOfCharge_kWh() < 0.0, log -> -log.finalStateOfCharge_kWh());
	}
}