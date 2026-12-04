package com.example.waya.draft.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;

/** A region grouping of non-restaurant trip places (PRD 7.2). */
public class RegionCluster {

    private final List<TripPlace> members = new ArrayList<>();
    private double centerLat;
    private double centerLng;

    /** Shared across sub-clusters split from the same parent region; unique otherwise. */
    private String groupKey;
    /** Order within the group — split sub-clusters must land on consecutive days in this order. */
    private int siblingIndex;

    public void addMember(TripPlace place) {
        members.add(place);
    }

    public List<TripPlace> getMembers() {
        return members;
    }

    public int weightMinutes() {
        int total = 0;
        for (TripPlace p : members) {
            total += p.getStayMinutes() != null ? p.getStayMinutes() : 0;
        }
        return total;
    }

    public void recomputeCentroid() {
        if (members.isEmpty()) {
            return;
        }
        double sumLat = 0;
        double sumLng = 0;
        for (TripPlace p : members) {
            sumLat += p.getLat();
            sumLng += p.getLng();
        }
        centerLat = sumLat / members.size();
        centerLng = sumLng / members.size();
    }

    public double diameterKm() {
        double max = 0;
        for (int i = 0; i < members.size(); i++) {
            for (int j = i + 1; j < members.size(); j++) {
                double d = GeoUtils.haversineKm(members.get(i).getLat(), members.get(i).getLng(),
                        members.get(j).getLat(), members.get(j).getLng());
                max = Math.max(max, d);
            }
        }
        return max;
    }

    public String districtLabel() {
        Map<String, Integer> counts = new HashMap<>();
        for (TripPlace p : members) {
            if (p.getDistrict() != null) {
                counts.merge(p.getDistrict(), 1, Integer::sum);
            }
        }
        String best = counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
        return best != null ? best + " 일대" : "광주 일대";
    }

    public int requiredDays(int capacityMinutes) {
        if (capacityMinutes <= 0) {
            return 1;
        }
        return Math.max(1, (int) Math.ceil(weightMinutes() / (double) capacityMinutes));
    }

    public double getCenterLat() {
        return centerLat;
    }

    public double getCenterLng() {
        return centerLng;
    }

    public void setCenterLat(double centerLat) {
        this.centerLat = centerLat;
    }

    public void setCenterLng(double centerLng) {
        this.centerLng = centerLng;
    }

    public String getGroupKey() {
        return groupKey;
    }

    public void setGroupKey(String groupKey) {
        this.groupKey = groupKey;
    }

    public int getSiblingIndex() {
        return siblingIndex;
    }

    public void setSiblingIndex(int siblingIndex) {
        this.siblingIndex = siblingIndex;
    }
}
