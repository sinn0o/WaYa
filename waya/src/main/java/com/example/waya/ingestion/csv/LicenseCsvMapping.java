package com.example.waya.ingestion.csv;

import java.util.List;

/**
 * Per-file column mapping for the 6 restaurant CSVs. Column names differ across
 * districts (e.g. 동구/북구 use "소재지(도로명)", others use "소재지도로명주소"), so each
 * file is declared individually rather than assuming one universal schema.
 */
public record LicenseCsvMapping(
        String classpathResource,
        String district,
        String nameColumn,
        String roadAddressColumn,
        String lotAddressColumn
) {

    public static final List<LicenseCsvMapping> ALL = List.of(
            new LicenseCsvMapping("data/gwangju/dongu_restaurants.csv", "동구",
                    "업소명", "소재지(도로명)", "소재지(지번)"),
            new LicenseCsvMapping("data/gwangju/bukgu_restaurants.csv", "북구",
                    "업소명", "소재지(도로명)", "소재지(지번)"),
            new LicenseCsvMapping("data/gwangju/seogu_restaurants.csv", "서구",
                    "업소명", "소재지도로명주소", "소재지지번주소"),
            new LicenseCsvMapping("data/gwangju/namgu_restaurants.csv", "남구",
                    "업소명", "소재지도로명주소", "소재지지번주소"),
            new LicenseCsvMapping("data/gwangju/gwangsangu_restaurants.csv", "광산구",
                    "업소명", "소재지도로명주소", "소재지지번주소"),
            new LicenseCsvMapping("data/gwangju/gwangju_matjip.csv", null,
                    "상호명", "소재지 도로명주소", null)
    );
}
