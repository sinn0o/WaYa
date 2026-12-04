package com.example.waya.geo;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Approximate district label for a coordinate, by nearest known district-center point.
 * Good enough for cluster/day labeling ("동구 일대") — not a real reverse-geocoder.
 */
public final class DistrictLookup {

    private static final Map<String, double[]> CENTERS = new LinkedHashMap<>();

    static {
        CENTERS.put("동구", new double[]{35.1456, 126.9234});
        CENTERS.put("서구", new double[]{35.1518, 126.8526});
        CENTERS.put("남구", new double[]{35.1328, 126.9023});
        CENTERS.put("북구", new double[]{35.1740, 126.9120});
        CENTERS.put("광산구", new double[]{35.1395, 126.7936});
    }

    private DistrictLookup() {
    }

    public static String nearest(double lat, double lng) {
        String best = null;
        double bestDist = Double.MAX_VALUE;
        for (Map.Entry<String, double[]> entry : CENTERS.entrySet()) {
            double d = GeoUtils.haversineKm(lat, lng, entry.getValue()[0], entry.getValue()[1]);
            if (d < bestDist) {
                bestDist = d;
                best = entry.getKey();
            }
        }
        return best;
    }
}
