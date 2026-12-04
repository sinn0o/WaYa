package com.example.waya.geo;

import org.locationtech.proj4j.CRSFactory;
import org.locationtech.proj4j.CoordinateReferenceSystem;
import org.locationtech.proj4j.CoordinateTransform;
import org.locationtech.proj4j.CoordinateTransformFactory;
import org.locationtech.proj4j.ProjCoordinate;
import org.springframework.stereotype.Component;

/**
 * Converts Korea TM coordinates (as some public geocoders return) to WGS84 lat/lng.
 * The exact EPSG code returned by the Juso API must be confirmed against a live response
 * (PRD open item) — EPSG:5174 (Bessel, central belt) is used as the default assumption.
 */
@Component
public class CoordinateTransformer {

    private final CRSFactory crsFactory = new CRSFactory();
    private final CoordinateTransformFactory transformFactory = new CoordinateTransformFactory();
    private final CoordinateReferenceSystem wgs84 = crsFactory.createFromName("EPSG:4326");

    public GeoPoint toWgs84(double x, double y, String sourceEpsg) {
        CoordinateReferenceSystem source = crsFactory.createFromName(sourceEpsg);
        CoordinateTransform transform = transformFactory.createTransform(source, wgs84);
        ProjCoordinate result = new ProjCoordinate();
        transform.transform(new ProjCoordinate(x, y), result);
        // proj4j returns (lng, lat) ordering in ProjCoordinate (x=lng, y=lat) for WGS84 target.
        return new GeoPoint(result.y, result.x);
    }

    public record GeoPoint(double lat, double lng) {
    }
}
