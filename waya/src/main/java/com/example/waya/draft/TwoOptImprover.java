package com.example.waya.draft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;

@Component
public class TwoOptImprover {

    private static final int MAX_ITERATIONS = 200;

    public List<TripPlace> improve(List<TripPlace> order, double[] startCoord) {
        List<TripPlace> best = new ArrayList<>(order);
        double bestCost = pathCost(best, startCoord);
        boolean improved = true;
        int iterations = 0;

        while (improved && iterations < MAX_ITERATIONS) {
            improved = false;
            for (int i = 0; i < best.size() - 1 && !improved; i++) {
                for (int j = i + 1; j < best.size(); j++) {
                    List<TripPlace> candidate = twoOptSwap(best, i, j);
                    double cost = pathCost(candidate, startCoord);
                    if (cost < bestCost) {
                        best = candidate;
                        bestCost = cost;
                        improved = true;
                        break;
                    }
                }
                iterations++;
            }
        }
        return best;
    }

    private List<TripPlace> twoOptSwap(List<TripPlace> order, int i, int j) {
        List<TripPlace> result = new ArrayList<>(order.subList(0, i));
        List<TripPlace> middle = new ArrayList<>(order.subList(i, j + 1));
        Collections.reverse(middle);
        result.addAll(middle);
        result.addAll(order.subList(j + 1, order.size()));
        return result;
    }

    private double pathCost(List<TripPlace> order, double[] startCoord) {
        double cost = 0;
        double curLat;
        double curLng;
        int startIdx;
        if (startCoord != null) {
            curLat = startCoord[0];
            curLng = startCoord[1];
            startIdx = 0;
        } else {
            curLat = order.get(0).getLat();
            curLng = order.get(0).getLng();
            startIdx = 1;
        }
        for (int i = startIdx; i < order.size(); i++) {
            TripPlace p = order.get(i);
            cost += GeoUtils.haversineKm(curLat, curLng, p.getLat(), p.getLng());
            curLat = p.getLat();
            curLng = p.getLng();
        }
        return cost;
    }
}
