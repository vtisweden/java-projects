/**
 * se.vti.samgods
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
package se.vti.samgods.preprocessing.loopgeneration;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.apache.commons.math3.stat.descriptive.DescriptiveStatistics;
import org.matsim.api.core.v01.Id;
import org.matsim.api.core.v01.network.Link;
import org.matsim.api.core.v01.network.Network;
import org.matsim.api.core.v01.network.Node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import se.vti.roundtrips.multi.MultiRoundTrip;
import se.vti.roundtrips.scenario.NodeWithCoords;
import se.vti.roundtrips.simulator.electrified.ChargingUtils;
import se.vti.samgods.common.OD;

/**
 * @author GunnarF
 */
class GeoJsonWriters {

	static void writeTerminals(Network network, Set<Id<Node>> transferNodeIds, String outputFile) throws IOException {
		ObjectMapper mapper = new ObjectMapper();
		ObjectNode root = mapper.createObjectNode();
		root.put("type", "FeatureCollection");

		ArrayNode features = mapper.createArrayNode();

		for (Id<Node> nodeId : transferNodeIds) {
			Node node = network.getNodes().get(nodeId);

			ObjectNode feature = mapper.createObjectNode();
			feature.put("type", "Feature");

			ObjectNode properties = mapper.createObjectNode();
			properties.put("id", node.getId().toString());
			feature.set("properties", properties);

			ObjectNode geometry = mapper.createObjectNode();
			geometry.put("type", "Point");

			ArrayNode coordinates = mapper.createArrayNode();
			coordinates.add(node.getCoord().getX());
			coordinates.add(node.getCoord().getY());

			geometry.set("coordinates", coordinates);
			feature.set("geometry", geometry);

			features.add(feature);
		}

		root.set("features", features);

		mapper.writerWithDefaultPrettyPrinter().writeValue(new File(outputFile), root);
	}

	static void writeLinks(Network network, String outputFile) throws IOException {
		ObjectMapper mapper = new ObjectMapper();
		ObjectNode root = mapper.createObjectNode();
		root.put("type", "FeatureCollection");

		ArrayNode features = mapper.createArrayNode();

		for (Link link : network.getLinks().values()) {
			ObjectNode feature = mapper.createObjectNode();
			feature.put("type", "Feature");

			ObjectNode properties = mapper.createObjectNode();
			properties.put("id", link.getId().toString());
			properties.put("from", link.getFromNode().getId().toString());
			properties.put("to", link.getToNode().getId().toString());
			feature.set("properties", properties);

			ObjectNode geometry = mapper.createObjectNode();
			geometry.put("type", "LineString");

			ArrayNode coordinates = mapper.createArrayNode();

			ArrayNode fromCoord = mapper.createArrayNode();
			fromCoord.add(link.getFromNode().getCoord().getX());
			fromCoord.add(link.getFromNode().getCoord().getY());

			ArrayNode toCoord = mapper.createArrayNode();
			toCoord.add(link.getToNode().getCoord().getX());
			toCoord.add(link.getToNode().getCoord().getY());

			coordinates.add(fromCoord);
			coordinates.add(toCoord);

			geometry.set("coordinates", coordinates);
			feature.set("geometry", geometry);

			features.add(feature);
		}

		root.set("features", features);

		mapper.writerWithDefaultPrettyPrinter().writeValue(new File(outputFile), root);
	}

	static void writeCoverage(ScenarioContainer scenarioData, List<MultiRoundTrip<NodeWithCoords>> allRoundTrips) {

		boolean considerCharging = false;

		double totalTarget_kTon = scenarioData.getTotalDemand_kTon(); // total sent == total received

		/*
		 * Id<Node> is used in the samgods scenario to represent *physical* nodes.
		 * 
		 * Two NodeWithCoords instances with/without charging per physical node.
		 */
		Map<Id<Node>, DescriptiveStatistics> sender2FlowPerConnectionStats_kTon = new LinkedHashMap<>();
		Map<Id<Node>, DescriptiveStatistics> receiver2FlowPerConnectionStats_kTon = new LinkedHashMap<>();

		Map<Id<Node>, DescriptiveStatistics> sender2DisconnectedFlowStats_kTon = new LinkedHashMap<>();
		Map<Id<Node>, DescriptiveStatistics> receiver2DisconnectedFlowStats_kTon = new LinkedHashMap<>();

		Map<Id<Node>, Integer> node2chargings = considerCharging ? new LinkedHashMap<>() : null;
		Map<Id<Node>, Integer> node2visits = new LinkedHashMap<>();

		int i = 0;
		for (var roundTrips : allRoundTrips) {
			System.out.println("Processing sample " + (++i) + " / " + allRoundTrips.size());

			ODCoverage<NodeWithCoords> demandCoverage = roundTrips.getSummary(ODCoverage.class);
			int totalCoverage = scenarioData.getOD2Demand_kTon_View().keySet().stream()
					.mapToInt(od -> demandCoverage.getNumberOfConnectingRoundTrips(od)).sum();

			if (considerCharging) {
				for (var samplingNodeAndUsage : ChargingUtils.singleton().computeChargingNodeUsages(roundTrips)
						.entrySet()) {
					node2chargings.compute(scenarioData.getSamgodsNodeId(samplingNodeAndUsage.getKey()),
							(n, c) -> (c == null ? 0 : c) + samplingNodeAndUsage.getValue());
				}
			}

			for (var roundTrip : roundTrips) {
				for (int j = 0; j < roundTrip.size(); j++) {
					node2visits.compute(scenarioData.getSamgodsNodeId(roundTrip.getNode(j)),
							(n, v) -> (v == null ? 0 : v) + 1);
				}
			}

			if ((totalTarget_kTon >= 1e-3) && (totalCoverage >= 1)) {

				Map<Id<Node>, Double> sender2DisconnectedFlow_kTon = new LinkedHashMap<>();
				Map<Id<Node>, Double> receiver2DisconnectedFlow_kTon = new LinkedHashMap<>();

				for (var odEntry : scenarioData.getOD2Demand_kTon_View().entrySet()) {

					OD od = odEntry.getKey();
					double flow_kTon = odEntry.getValue();
					int connections = demandCoverage.getNumberOfConnectingRoundTrips(od);

					if (connections > 0) {
						/*
						 * We are interested, per node in the average coverage over all OD relations and
						 * over all solutions. We hence average one by one, over OD relations and
						 * solutions.
						 */
						double flowPerConnection_kTon = flow_kTon / connections;
						sender2FlowPerConnectionStats_kTon.computeIfAbsent(od.origin, s -> new DescriptiveStatistics())
								.addValue(flowPerConnection_kTon);
						receiver2FlowPerConnectionStats_kTon
								.computeIfAbsent(od.destination, r -> new DescriptiveStatistics())
								.addValue(flowPerConnection_kTon);
					} else {
						/*
						 * We are interested, per node in the total disconnected flow, on average over
						 * all solutions. We hence sum up values within one solution and average later
						 * over solutions.
						 */
						sender2DisconnectedFlow_kTon.compute(od.origin, (s, f) -> (f == null ? 0.0 : f) + flow_kTon);
						receiver2DisconnectedFlow_kTon.compute(od.destination,
								(r, f) -> (f == null ? 0.0 : f) + flow_kTon);
					}
				}

				/*
				 * Now we update the average disconnected flow over solutions.
				 */
				for (Id<Node> samgodsNodeId : scenarioData.getSamgodsNodeId2SamplingNodesView().keySet()) {
					sender2DisconnectedFlowStats_kTon.computeIfAbsent(samgodsNodeId, n -> new DescriptiveStatistics())
							.addValue(sender2DisconnectedFlow_kTon.getOrDefault(samgodsNodeId, 0.0));
					receiver2DisconnectedFlowStats_kTon.computeIfAbsent(samgodsNodeId, n -> new DescriptiveStatistics())
							.addValue(receiver2DisconnectedFlow_kTon.getOrDefault(samgodsNodeId, 0.0));
				}
			}
		}

		List<String> labels = new ArrayList<>();
		List<Function<Id<Node>, String>> extractors = new ArrayList<>();

		// MEANS

		labels.add("MeanConnected(sender)");
		extractors.add(sender -> {
			var stat = sender2FlowPerConnectionStats_kTon.get(sender);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getMean();
		});

		labels.add("MeanConnected(receiver)");
		extractors.add(receiver -> {
			var stat = receiver2FlowPerConnectionStats_kTon.get(receiver);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getMean();
		});

		labels.add("Disconnected(sender)");
		extractors.add(sender -> {
			var stat = sender2DisconnectedFlowStats_kTon.get(sender);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getMean();
		});

		labels.add("Disconnected(receiver)");
		extractors.add(receiver -> {
			var stat = receiver2DisconnectedFlowStats_kTon.get(receiver);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getMean();
		});

		// MEDIANS

		labels.add("MedianMeanConnected(sender)");
		extractors.add(sender -> {
			var stat = sender2FlowPerConnectionStats_kTon.get(sender);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getPercentile(50.0);
		});

		labels.add("MedianMeanConnected(receiver)");
		extractors.add(receiver -> {
			var stat = receiver2FlowPerConnectionStats_kTon.get(receiver);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getPercentile(50.0);
		});

		labels.add("MedianDisconnected(sender)");
		extractors.add(sender -> {
			var stat = sender2DisconnectedFlowStats_kTon.get(sender);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getPercentile(50.0);
		});

		labels.add("MedianDisconnected(receiver)");
		extractors.add(receiver -> {
			var stat = receiver2DisconnectedFlowStats_kTon.get(receiver);
			return (stat == null || stat.getN() == 0) ? "null" : "" + stat.getPercentile(50.0);
		});

		if (considerCharging) {
			labels.add("ChargingStationUsage");
			extractors.add(node -> {
				return "" + ((double) node2chargings.getOrDefault(node, 0)) / allRoundTrips.size();
			});
		}

		labels.add("Visits");
		extractors.add(node -> {
			return "" + ((double) node2visits.getOrDefault(node, 0)) / allRoundTrips.size();
		});

		Set<Id<Node>> allSamgodNodeIds = new LinkedHashSet<>(sender2FlowPerConnectionStats_kTon.keySet());
		allSamgodNodeIds.addAll(receiver2FlowPerConnectionStats_kTon.keySet());
		allSamgodNodeIds.addAll(sender2DisconnectedFlowStats_kTon.keySet());
		allSamgodNodeIds.addAll(receiver2DisconnectedFlowStats_kTon.keySet());

		writeNodeValues("coverageStats.json", labels, extractors, allSamgodNodeIds, scenarioData);

		if (considerCharging) {
			try {
				PrintWriter writer = new PrintWriter("stationUsageOverVolume.tsv");
				writer.println("Throughput[kTon]\tChargingUsages");
				for (Id<Node> samgodsNodeId : scenarioData.getSamgodsNodeId2SamplingNodesView().keySet()) {
					writer.print(scenarioData.getTotalSent_kTon(samgodsNodeId)
							+ scenarioData.getTotalReceived_kTon(samgodsNodeId));
					writer.print("\t");
					writer.println(node2chargings.getOrDefault(samgodsNodeId, 0));
				}
				writer.flush();
				writer.close();
			} catch (FileNotFoundException e) {
				throw new RuntimeException(e);
			}

			try {
				PrintWriter writer = new PrintWriter("stationUsageOverVisits.tsv");
				writer.println("Visits\tChargingUsages");
				for (Id<Node> samgodsNodeId : scenarioData.getSamgodsNodeId2SamplingNodesView().keySet()) {
					writer.print(node2visits.getOrDefault(samgodsNodeId, 0));
					writer.print("\t");
					writer.println(node2chargings.getOrDefault(samgodsNodeId, 0));
				}
				writer.flush();
				writer.close();
			} catch (FileNotFoundException e) {
				throw new RuntimeException(e);
			}
		}
	}

	private static void writeNodeValues(String fileName, List<String> listOfFieldNames,
			List<Function<Id<Node>, String>> listOfExtractors, Set<Id<Node>> allSamgodsNodeIds,
			ScenarioContainer scenarioData) {

		ObjectMapper mapper = new ObjectMapper();
		ObjectNode root = mapper.createObjectNode();
		root.put("type", "FeatureCollection");

		ArrayNode features = mapper.createArrayNode();
		root.set("features", features);

		for (Id<Node> samgodsNodeId : allSamgodsNodeIds) {

			ObjectNode feature = mapper.createObjectNode();
			feature.put("type", "Feature");

			// properties
			ObjectNode props = mapper.createObjectNode();
			props.put("Name", samgodsNodeId.toString());

			for (int i = 0; i < listOfFieldNames.size(); i++) {
				String fieldName = listOfFieldNames.get(i);
				String value = listOfExtractors.get(i).apply(samgodsNodeId);

				if ("null".equals(value)) {
					props.putNull(fieldName);
				} else {
					props.put(fieldName, Double.parseDouble(value));
				}
			}

			feature.set("properties", props);

			// geometry
			ObjectNode geom = mapper.createObjectNode();
			geom.put("type", "Point");

			ArrayNode coords = mapper.createArrayNode();
//			coords.add(node.x);
//			coords.add(node.y);
			coords.add(scenarioData.getXCoord(samgodsNodeId));
			coords.add(scenarioData.getYCoord(samgodsNodeId));

			geom.set("coordinates", coords);
			feature.set("geometry", geom);

			features.add(feature);
		}

		// write file
		try {
			mapper.writerWithDefaultPrettyPrinter().writeValue(new File(fileName), root);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

}
