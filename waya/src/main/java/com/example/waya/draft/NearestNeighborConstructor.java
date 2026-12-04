package com.example.waya.draft;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;

@Component
public class NearestNeighborConstructor {

    public List<TripPlace> construct(List<TripPlace> stops, double[] startCoord) {
        List<TripPlace> remaining = new ArrayList<>(stops);
        List<TripPlace> order = new ArrayList<>();

        double curLat;
        double curLng;
        if (startCoord != null) {
            curLat = startCoord[0];
            curLng = startCoord[1];
        } else {
            TripPlace first = remaining.remove(0);
            order.add(first);
            curLat = first.getLat();
            curLng = first.getLng();
        }

        while (!remaining.isEmpty()) {
            TripPlace nearest = remaining.get(0);
            double bestDist = Double.MAX_VALUE;
            for (TripPlace p : remaining) {
                double d = GeoUtils.haversineKm(curLat, curLng, p.getLat(), p.getLng());
                if (d < bestDist) {
                    bestDist = d;
                    nearest = p;
                }
            }
            order.add(nearest);
            remaining.remove(nearest);
            curLat = nearest.getLat();
            curLng = nearest.getLng();
        }
        return order;
    }
}
