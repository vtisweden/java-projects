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

import se.vti.certain.datastructures.Mission;
import se.vti.certain.simulation.missionimplementation.SystemState;
import se.vti.certain.simulation.missionimplementation.VehicleMissionLog;

/**
 * @author GunnarF
 */
public class ShareOfIncompleteMissions implements Metric {

	public static final String NAME = "Incomplete missions [%]";

	private final String name;
	private final Predicate<Mission> includeMission;

	public ShareOfIncompleteMissions() {
		this(NAME, mission -> true);
	}

	public ShareOfIncompleteMissions(Predicate<Mission> includeMission) {
		this(NAME, includeMission);
	}

	public ShareOfIncompleteMissions(String name, Predicate<Mission> includeMission) {
		this.name = name;
		this.includeMission = includeMission;
	}

	@Override
	public String name() {
		return this.name;
	}

	@Override
	public double evaluate(SystemState state) {
		double failedNumber = 0.0;
		double totalNumber = 0.0;
		for (var missionAndVehLogs : state.getMission2VehicleMissionLogs().entrySet()) {
			if (this.includeMission.test(missionAndVehLogs.getKey())) {
				boolean failed = false;
				for (VehicleMissionLog log : missionAndVehLogs.getValue()) {
					if (log.finalStateOfCharge_kWh() < 0.0) {
						failed = true;
						break;
					}
				}
				if (failed) {
					failedNumber++;
				}
				totalNumber++;
			}
		}
		return (totalNumber == 0.0) ? 0.0 : (100.0 * failedNumber / totalNumber);
	}
}