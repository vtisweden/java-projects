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

import se.vti.certain.simulation.missionimplementation.SystemState;

/**
 * @author GunnarF
 */
public class NumberOfMissions implements Metric {

	public static final String NAME = "No. of missions";

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public double evaluate(SystemState state) {
		return state.getMission2VehicleMissionLogs().size();
	}
}