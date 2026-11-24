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
package se.vti.certain.analysis.observables;

import java.util.function.Function;

import se.vti.certain.datastructures.Mission;
import se.vti.certain.simulation.missionimplementation.SystemState;

/**
 * @author GunnarF
 */
public class ObservableUtils {

	public static final String VEH_DELAY_MIN = "Avg. veh. delay [min]";

	public static final String VEHS_OUT_OF_CHARGE = "Vehs. out of charge [%]";

	public static final String DEFICIT_SOC = "Avg. deficit SOC [kWh]";

	public static AverageOverVehiclesObservable createAverageVehicleDelay_min() {
		return new AverageOverVehiclesObservable(VEH_DELAY_MIN,
				l -> 60.0 * (l.arrivalAtSite_h() - l.vehicleRequestedEvent.getRequestTime_h()));
	}

	public static AverageOverVehiclesObservable createVehsOutOfChargeShare() {
		return new AverageOverVehiclesObservable(VEHS_OUT_OF_CHARGE,
				l -> l.finalStateOfCharge_kWh() < 0.0 ? 100.0 : 0.0);
	}

	public static AverageOverVehiclesObservable createAverageDeficitSOC() {
		return new AverageOverVehiclesObservable(DEFICIT_SOC, l -> 0.0 - l.finalStateOfCharge_kWh())
				.setIncludeVehicleLog(l -> l.finalStateOfCharge_kWh() < 0);
	}
	
	public static Observable createMissionSpecificObservable(Mission mission, String missionShortName,
			Observable delegate) {
		return new Observable() {
			{
				delegate.setIncludeMissions(m -> m == mission);
			}

			@Override
			public String getName() {
				return missionShortName + ":" + delegate.getName();
			}

			@Override
			public Observable setIncludeMissions(Function<Mission, Boolean> includeMission) {
				throw new UnsupportedOperationException("This is a mission-specific wrapper class.");
			}

			@Override
			public Double apply(SystemState state) {
				return delegate.apply(state);
			}
		};
	}
}
