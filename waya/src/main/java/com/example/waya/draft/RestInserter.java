package com.example.waya.draft;

import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.DraftBlock;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MoveMode;
import com.example.waya.entity.enums.Pace;
import com.example.waya.geo.FatigueTable;
import com.example.waya.geo.GeoUtils;
import com.example.waya.geo.PaceConfig;
import com.example.waya.geo.TravelTimeEstimator;

/**
 * PRD 7.8/7.10: tracks cumulative fatigue and decides when/what rest block to insert.
 * Fatigue floors at 0. Only ever inserts a REST block for a cafe the user actually registered
 * (walk &lt;=10min away) — never invents an unnamed "휴식" placeholder the user didn't ask for;
 * if no such cafe is nearby, fatigue simply keeps accumulating until one is (or the fallback
 * past-midpoint pick in {@link #nearestCafe} finds an unused one later in the day).
 */
@Component
public class RestInserter {

    private static final int WALK_BONUS_THRESHOLD_MINUTES = 10;
    /** "가까운 곳 위주로"만 끼워넣는다 — 폴백 삽입도 이 거리를 넘는 후보는 아예 쓰지 않는다. */
    private static final double FALLBACK_MAX_DISTANCE_KM = 1.5;

    private final TravelTimeEstimator travelTimeEstimator;

    public RestInserter(TravelTimeEstimator travelTimeEstimator) {
        this.travelTimeEstimator = travelTimeEstimator;
    }

    public static class FatigueState {
        double cumulative = 0;
        BlockType lastType;
    }

    public void applyBlock(FatigueState state, DraftBlock block) {
        Category category = block.getTripPlace() != null ? block.getTripPlace().getCategory() : null;
        double rate = FatigueTable.perHourRate(block.getType(), category, block.getMoveMode());
        double delta = rate * (block.getMinutes() / 60.0);
        state.cumulative = Math.max(0, state.cumulative + delta);
        state.lastType = block.getType();
    }

    public boolean shouldRest(FatigueState state, Pace pace) {
        return state.cumulative >= PaceConfig.threshold(pace);
    }

    /**
     * Picks the rest-stop cafe to insert at the given position, if a registered cafe is close
     * enough. Returns null when none is nearby. Fatigue is NOT reset here — the caller only
     * resets it once it actually commits the insertion (e.g. after also checking it won't push
     * the day past its end time), so a candidate that ends up being skipped doesn't cost the
     * day its one legitimate chance to rest later.
     */
    public DraftBlock buildRestBlock(FatigueState state, double currentLat, double currentLng,
                                      List<TripPlace> candidateCafes) {
        TripPlace chosenCafe = null;
        double bestWalkMin = Double.MAX_VALUE;
        for (TripPlace cafe : candidateCafes) {
            if (cafe.getLat() == null || cafe.getLng() == null) {
                continue; // 좌표 없는 자유 블록 카페는 거리 계산이 불가능해 자동 선택 대상에서 제외(드래그로만 배치 가능)
            }
            int walkMin = travelTimeEstimator.walkMinutes(currentLat, currentLng, cafe.getLat(), cafe.getLng());
            if (walkMin <= WALK_BONUS_THRESHOLD_MINUTES && walkMin < bestWalkMin) {
                bestWalkMin = walkMin;
                chosenCafe = cafe;
            }
        }
        if (chosenCafe == null) {
            return null;
        }
        int stay = chosenCafe.getStayMinutes() != null ? chosenCafe.getStayMinutes() : 30;
        return DraftBlock.rest(stay, chosenCafe);
    }

    /**
     * Fallback for when fatigue never crosses the rest threshold in a day: picks the geographically
     * nearest still-unused registered cafe, so a wishlisted cafe doesn't silently go unvisited for
     * the whole trip just because the day never felt "tiring enough". Capped to genuinely nearby
     * candidates (within {@link #FALLBACK_MAX_DISTANCE_KM}) — a far-off cafe would be a jarring
     * detour sprung on the day's schedule, so it's better left unvisited this way than forced in.
     */
    public TripPlace nearestCafe(double currentLat, double currentLng, List<TripPlace> candidateCafes) {
        TripPlace nearest = null;
        double bestDistanceKm = Double.MAX_VALUE;
        for (TripPlace cafe : candidateCafes) {
            if (cafe.getLat() == null || cafe.getLng() == null) {
                continue;
            }
            double distanceKm = GeoUtils.haversineKm(currentLat, currentLng, cafe.getLat(), cafe.getLng());
            if (distanceKm <= FALLBACK_MAX_DISTANCE_KM && distanceKm < bestDistanceKm) {
                bestDistanceKm = distanceKm;
                nearest = cafe;
            }
        }
        return nearest;
    }
}
