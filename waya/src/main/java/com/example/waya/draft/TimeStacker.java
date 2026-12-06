package com.example.waya.draft;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.DraftBlock;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Category;
import com.example.waya.geo.TravelEstimate;
import com.example.waya.geo.TravelTimeEstimator;

/**
 * PRD 7.6/7.8/7.9: walks a day's TSP-ordered stops, stacking MOVE/PLACE blocks sequentially,
 * checking real restaurant stops (including the "현지에서 고르기" placeholder TripPlace that
 * {@link DraftGenerationService} always creates for an unassigned meal) against their window
 * (surfacing a delay warning rather than forcing a reorder — a documented simplification),
 * and inserting REST blocks via {@link RestInserter} based on accumulated fatigue. If fatigue
 * never crosses the threshold for the whole day, a still-unused registered cafe is force-inserted
 * once past the day's midpoint instead, so a wishlisted cafe never silently goes unvisited.
 * If the user deletes a meal's TripPlace (real restaurant or placeholder) entirely, that meal
 * simply has no block for the day — no synthetic stand-in is re-inserted behind their back.
 */
@Component
public class TimeStacker {

    private static final LocalTime LUNCH_START = LocalTime.of(11, 30);
    private static final LocalTime LUNCH_END = LocalTime.of(12, 30);
    private static final LocalTime DINNER_START = LocalTime.of(17, 30);
    private static final LocalTime DINNER_END = LocalTime.of(19, 0);

    private final TravelTimeEstimator travelTimeEstimator;
    private final RestInserter restInserter;

    public TimeStacker(TravelTimeEstimator travelTimeEstimator, RestInserter restInserter) {
        this.travelTimeEstimator = travelTimeEstimator;
        this.restInserter = restInserter;
    }

    /**
     * @param includeTravel when false (DRAFT stage), skips MOVE block generation and fatigue-based
     *                      REST/cafe auto-insertion entirely — blocks are stacked back-to-back by
     *                      stay duration only. Meal-slot placement/window checks still run either way.
     * @param stayOverridesByTripPlaceId a user-edited stay duration (minutes) to use instead of
     *                                   {@code TripPlace.stayMinutes} for a given place, so a prior
     *                                   SET_STAY_MINUTES edit survives a later reorder/confirm restack.
     * @param autoPlaceMeals when true (initial /draft generation only), repositions the lunch/dinner
     *                       restaurant into its meal window regardless of requested order. When false
     *                       (any user-driven restack: reorder/confirm/unconfirm), the user's exact
     *                       order is honored as-is — a restaurant landing outside its window just gets
     *                       a warning message instead of being silently moved.
     * @param minStartTimeByTripPlaceId a floor (never-earlier-than) start time for a given place,
     *                                  carried over from a prior MOVE_TO_TIME free-placement edit —
     *                                  real travel time can still push it later, just never earlier.
     */
    public List<DraftBlock> stack(Trip trip, List<TripPlace> orderedStops, TripPlace accommodation,
                                   TripPlace lunchRestaurant, TripPlace dinnerRestaurant,
                                   List<TripPlace> availableCafes, boolean includeTravel,
                                   Map<Long, Integer> stayOverridesByTripPlaceId, boolean autoPlaceMeals,
                                   Map<Long, LocalTime> minStartTimeByTripPlaceId) {
        List<DraftBlock> blocks = new ArrayList<>();

        if (accommodation != null) {
            DraftBlock startBookend = DraftBlock.accommodation(accommodation);
            startBookend.setStartTime(trip.getDayStartTime());
            startBookend.setEndTime(trip.getDayStartTime());
            blocks.add(startBookend);
        }

        List<TripPlace> stops;
        // 좌표 없는 "현지에서 고르기" 플레이스홀더는 실제 동선에 끼워 넣을 위치가 없으니(갈 곳이 아직
        // 안 정해졌으므로) bestIndexForWindow로 "가장 그럴듯한 자리"를 추정할 필요가 없다 — 그냥 점심/
        // 저녁 시간대 시작 시각에 고정으로 꽂는다(아래 메인 루프에서 처리). 좌표가 있는 실제 식당만
        // 기존처럼 TSP 순서 안에서 적절한 위치를 추정해 끼워 넣는다.
        TripPlace lunchPlaceholder = null;
        TripPlace dinnerPlaceholder = null;
        // autoPlaceMeals일 때 실제(좌표 있는) 식당에 적용할 "이 시각 이전엔 시작 안 함" 보강 —
        // bestIndexForWindow는 TSP 순서 안에서 "가장 그럴듯한 자리"를 추정만 할 뿐, 그 앞에 쌓인
        // 체류시간 합이 짧으면(쇼핑 위주 등) 추정 도착 시각이 식사 시간대보다 훨씬 이를 수 있다.
        // placeholder(현지에서 고르기)는 이미 placeFixedMeal에서 시각을 기다렸다가 꽂지만, 실제
        // 식당은 메인 루프에서 그냥 다른 스탑처럼 쌓이므로 같은 방식으로 최소 시작 시각을 걸어준다.
        Map<Long, LocalTime> effectiveMinStart = minStartTimeByTripPlaceId;
        if (autoPlaceMeals) {
            stops = new ArrayList<>(orderedStops);
            stops.remove(lunchRestaurant);
            stops.remove(dinnerRestaurant);

            boolean lunchIsPlaceholder = lunchRestaurant != null && lunchRestaurant.getLat() == null;
            boolean dinnerIsPlaceholder = dinnerRestaurant != null && dinnerRestaurant.getLat() == null;

            // Local repair pass (documented approximation, see plan 7.7): the pure travel-time
            // TSP has no notion of meal windows, so a real (coordinate) restaurant can land
            // anywhere in the order. Both are pulled out of the base order first, then reinserted
            // against a STABLE base list (dinner first, then lunch constrained to land before
            // dinner) — repositioning them independently against a list that still contained the
            // other one would let a later move silently undo the earlier one's placement.
            int dinnerIdx = -1;
            if (dinnerRestaurant != null && !dinnerIsPlaceholder) {
                dinnerIdx = bestIndexForWindow(stops, trip.getDayStartTime(), DINNER_START, DINNER_END, 0, stops.size());
                stops.add(dinnerIdx, dinnerRestaurant);
            }
            if (lunchRestaurant != null && !lunchIsPlaceholder) {
                int maxIndex = (dinnerRestaurant != null && !dinnerIsPlaceholder) ? dinnerIdx : stops.size();
                int lunchIdx = bestIndexForWindow(stops, trip.getDayStartTime(), LUNCH_START, LUNCH_END, 0, maxIndex);
                stops.add(lunchIdx, lunchRestaurant);
            }
            lunchPlaceholder = lunchIsPlaceholder ? lunchRestaurant : null;
            dinnerPlaceholder = dinnerIsPlaceholder ? dinnerRestaurant : null;

            if (!minStartTimeByTripPlaceId.isEmpty() || !lunchIsPlaceholder || !dinnerIsPlaceholder) {
                effectiveMinStart = new java.util.HashMap<>(minStartTimeByTripPlaceId);
            }
            if (dinnerRestaurant != null && !dinnerIsPlaceholder) {
                effectiveMinStart.put(dinnerRestaurant.getId(), DINNER_START);
            }
            if (lunchRestaurant != null && !lunchIsPlaceholder) {
                effectiveMinStart.put(lunchRestaurant.getId(), LUNCH_START);
            }
        } else {
            // User already chose an exact order (drag reorder / confirm / unconfirm) — leave it alone.
            stops = new ArrayList<>(orderedStops);
        }

        LinkedList<TripPlace> pending = new LinkedList<>(stops);
        // Consumed as rests are inserted (fatigue-triggered or fallback) so the same cafe isn't
        // double-booked within one day.
        List<TripPlace> remainingCafes = new ArrayList<>(availableCafes);

        LocalTime current = trip.getDayStartTime();
        RestInserter.FatigueState fatigue = new RestInserter.FatigueState();

        Double curLat = accommodation != null ? accommodation.getLat() : null;
        Double curLng = accommodation != null ? accommodation.getLng() : null;

        int guard = 0;
        int stopIndex = 0;
        int totalStops = stops.size();
        boolean restInserted = false;

        while (!pending.isEmpty() && guard++ < orderedStops.size() + 10) {
            if (lunchPlaceholder != null && !current.isBefore(LUNCH_START)) {
                current = placeFixedMeal(blocks, current, lunchPlaceholder, LUNCH_START, stayOverridesByTripPlaceId, fatigue);
                lunchPlaceholder = null;
            }
            if (dinnerPlaceholder != null && !current.isBefore(DINNER_START)) {
                current = placeFixedMeal(blocks, current, dinnerPlaceholder, DINNER_START, stayOverridesByTripPlaceId, fatigue);
                dinnerPlaceholder = null;
            }

            TripPlace stop = pending.poll();
            stopIndex++;

            // 좌표 없는 "자유 블록"은 이동 구간 없이 그 자리에 끼워진다 — curLat/curLng는 마지막으로
            // 알려진 실좌표를 그대로 유지해서, 다음 실좌표 스탑의 이동시간 계산이 깨지지 않게 한다.
            if (includeTravel && curLat != null && stop.getLat() != null) {
                TravelEstimate est = travelTimeEstimator.estimate(curLat, curLng, stop.getLat(), stop.getLng());
                DraftBlock move = DraftBlock.move(est.mode(), est.minutes(), curLat, curLng, stop.getLat(), stop.getLng());
                move.setStartTime(current);
                current = current.plusMinutes(est.minutes());
                move.setEndTime(current);
                blocks.add(move);
                restInserter.applyBlock(fatigue, move);
            }
            if (stop.getLat() != null) {
                curLat = stop.getLat();
                curLng = stop.getLng();
            }

            // 자유 배치로 손봐둔 시각이 있으면, 실제로 그보다 일찍 도착했더라도 그 시각까지는
            // 기다렸다가 시작한다(= 그 전까지는 빈 시간으로 남는다). 이동시간 때문에 자연스레 그
            // 시각보다 늦어지는 건 그대로 둔다 — "최소한 이 시각 이후"만 지키면 된다.
            LocalTime minStart = effectiveMinStart.get(stop.getId());
            if (minStart != null && current.isBefore(minStart)) {
                current = minStart;
            }

            Integer override = stayOverridesByTripPlaceId.get(stop.getId());
            int stayMinutes = override != null ? override : (stop.getStayMinutes() != null ? stop.getStayMinutes() : 0);
            DraftBlock placeBlock = DraftBlock.place(stop, stayMinutes);
            placeBlock.setStartTime(current);

            current = current.plusMinutes(stayMinutes);
            placeBlock.setEndTime(current);
            blocks.add(placeBlock);
            restInserter.applyBlock(fatigue, placeBlock);

            // 식당 바로 뒤에는 피로도가 아직 안 쌓였어도 카페를 먼저 시도한다("식후 커피") — 가까운
            // 등록 카페가 없으면 buildRestBlock이 null을 돌려주니 그냥 넘어가고, 피로도 트리거가
            // 나중에 다시 기회를 준다.
            boolean justAteAtRealRestaurant = stop.getCategory() == Category.RESTAURANT && stop.getLat() != null;
            boolean fatigueTriggered = includeTravel && !pending.isEmpty()
                    && (justAteAtRealRestaurant || restInserter.shouldRest(fatigue, trip.getPace()));
            // Fallback: fatigue never crossed the threshold this day (or DRAFT has no fatigue at all),
            // but a registered cafe is still unused — force it in past the day's midpoint rather than
            // let it silently go unvisited. Runs in DRAFT too (no travel leg, just stacked by duration)
            // so a wishlisted cafe shows up before the user ever confirms, not only after.
            boolean fallbackCandidate = !pending.isEmpty() && !restInserted
                    && !remainingCafes.isEmpty() && stopIndex >= (totalStops + 1) / 2;
            // 남은 카페 후보가 전부 좌표 없는 자유 블록이면 nearestCafe가 null을 돌려준다 — 그 경우
            // 이 날에는 자동 삽입을 건너뛰고(사용자가 직접 드래그해야 함) NPE 없이 넘어간다.
            TripPlace fallbackCafe = fallbackCandidate ? restInserter.nearestCafe(curLat, curLng, remainingCafes) : null;
            boolean fallbackDue = fallbackCafe != null;

            // 피로도가 넘어도 걸어서 10분 이내에 등록된 카페가 없으면 이름 없는 '휴식' 블록을 만들지 않는다
            // (buildRestBlock은 null을 돌려준다) — 그 경우 아래 fallbackDue(자정 지나 미사용 카페 강제 배치)로 넘어간다.
            DraftBlock rest = fatigueTriggered ? restInserter.buildRestBlock(fatigue, curLat, curLng, remainingCafes) : null;
            // 끼워넣으면 하루 활동 시간을 넘기게 될 경우, 자동으로는 끼워넣지 않고 그냥 넘어간다 —
            // 여기서 억지로 넣기보다는 그 카페는 못 간 채로 두는 게 더 자연스럽다.
            if (rest != null && exceedsDayEnd(current.plusMinutes(rest.getMinutes()), trip)) {
                rest = null;
            }
            if (rest != null) {
                fatigue.cumulative = 0; // 실제로 커밋하는 경우에만 피로도를 리셋한다
                rest.setStartTime(current);
                current = current.plusMinutes(rest.getMinutes());
                rest.setEndTime(current);
                blocks.add(rest);
                restInserter.applyBlock(fatigue, rest);
                restInserted = true;
                if (rest.getTripPlace() != null) {
                    remainingCafes.remove(rest.getTripPlace());
                    curLat = rest.getTripPlace().getLat();
                    curLng = rest.getTripPlace().getLng();
                }
            } else if (fallbackDue) {
                TripPlace cafe = fallbackCafe;
                TravelEstimate cafeEst = includeTravel
                        ? travelTimeEstimator.estimate(curLat, curLng, cafe.getLat(), cafe.getLng()) : null;
                int stay = cafe.getStayMinutes() != null ? cafe.getStayMinutes() : 30;
                int travelMinutes = cafeEst != null ? cafeEst.minutes() : 0;
                if (exceedsDayEnd(current.plusMinutes(travelMinutes).plusMinutes(stay), trip)) {
                    // 넣으면 하루를 넘기므로 이 카페는 오늘은 건너뛴다(끼워넣지 않음).
                } else {
                    if (cafeEst != null) {
                        DraftBlock cafeMove = DraftBlock.move(cafeEst.mode(), cafeEst.minutes(), curLat, curLng,
                                cafe.getLat(), cafe.getLng());
                        cafeMove.setStartTime(current);
                        current = current.plusMinutes(cafeEst.minutes());
                        cafeMove.setEndTime(current);
                        blocks.add(cafeMove);
                        restInserter.applyBlock(fatigue, cafeMove);
                    }

                    DraftBlock cafeRest = DraftBlock.rest(stay, cafe);
                    cafeRest.setStartTime(current);
                    current = current.plusMinutes(stay);
                    cafeRest.setEndTime(current);
                    blocks.add(cafeRest);
                    restInserter.applyBlock(fatigue, cafeRest);

                    restInserted = true;
                    remainingCafes.remove(cafe);
                    curLat = cafe.getLat();
                    curLng = cafe.getLng();
                }
            }
        }

        // 하루 일정이 일찍 끝나 루프 안에서 식사 시간대를 못 지나친 경우(가벼운 날) — 그래도 고정
        // 시각에는 꽂아준다.
        if (lunchPlaceholder != null) {
            current = placeFixedMeal(blocks, current, lunchPlaceholder, LUNCH_START, stayOverridesByTripPlaceId, fatigue);
        }
        if (dinnerPlaceholder != null) {
            current = placeFixedMeal(blocks, current, dinnerPlaceholder, DINNER_START, stayOverridesByTripPlaceId, fatigue);
        }

        if (accommodation != null) {
            boolean wentSomewhere = curLat != null
                    && (!curLat.equals(accommodation.getLat()) || !curLng.equals(accommodation.getLng()));
            if (includeTravel && wentSomewhere) {
                TravelEstimate est = travelTimeEstimator.estimate(curLat, curLng, accommodation.getLat(), accommodation.getLng());
                DraftBlock returnMove = DraftBlock.move(est.mode(), est.minutes(), curLat, curLng,
                        accommodation.getLat(), accommodation.getLng());
                returnMove.setStartTime(current);
                current = current.plusMinutes(est.minutes());
                returnMove.setEndTime(current);
                blocks.add(returnMove);
            }
            DraftBlock endBookend = DraftBlock.accommodation(accommodation);
            endBookend.setStartTime(current);
            endBookend.setEndTime(current);
            // includeTravel(확정/재배치)일 때만 실제 이동시간이 반영되므로, 그 결과 하루 활동 시간을
            // 넘기면 여기서 경고를 남긴다. (자동 끼워넣기는 이 한도를 넘지 않도록 이미 막고 있지만,
            // 원래 일정 자체가 넘치는 경우까지 막지는 않으므로 최종적으로 한 번 더 확인한다.)
            if (includeTravel && overflowMinutes(current, trip) > 0) {
                endBookend.setWarningMessage("예정 시간보다 일정이 늦어질 것 같아요");
            }
            blocks.add(endBookend);
        }
        return blocks;
    }

    /** "현지에서 고르기" 플레이스홀더를 고정 시각(또는 이미 그 시각을 지났다면 지금)에 꽂는다 —
     *  좌표가 없어 이동 구간도, bestIndexForWindow의 위치 추정도 필요 없다. */
    private LocalTime placeFixedMeal(List<DraftBlock> blocks, LocalTime current, TripPlace placeholder,
                                      LocalTime fixedStart, Map<Long, Integer> stayOverridesByTripPlaceId,
                                      RestInserter.FatigueState fatigue) {
        LocalTime start = current.isBefore(fixedStart) ? fixedStart : current;
        Integer override = stayOverridesByTripPlaceId.get(placeholder.getId());
        int stayMinutes = override != null ? override
                : (placeholder.getStayMinutes() != null ? placeholder.getStayMinutes() : 0);
        DraftBlock placeBlock = DraftBlock.place(placeholder, stayMinutes);
        placeBlock.setStartTime(start);
        LocalTime end = start.plusMinutes(stayMinutes);
        placeBlock.setEndTime(end);
        blocks.add(placeBlock);
        restInserter.applyBlock(fatigue, placeBlock);
        return end;
    }

    /** LocalTime은 자정을 넘기면 값이 다시 작아지므로(예: 00:35), "하루 시작 시각부터 지난 분" 기준으로
     *  비교해야 자정 넘김도 올바르게 잡힌다. 양수면 그만큼 하루 활동 시간을 초과했다는 뜻. */
    private long overflowMinutes(LocalTime projected, Trip trip) {
        int dayStartMin = (int) Duration.between(LocalTime.MIN, trip.getDayStartTime()).toMinutes();
        int projectedMin = (int) Duration.between(LocalTime.MIN, projected).toMinutes();
        int elapsedMinutes = projectedMin - dayStartMin;
        if (elapsedMinutes < 0) {
            elapsedMinutes += 24 * 60;
        }
        int capacityMinutes = (int) Duration.between(trip.getDayStartTime(), trip.getDayEndTime()).toMinutes();
        if (capacityMinutes < 0) {
            capacityMinutes += 24 * 60;
        }
        return elapsedMinutes - capacityMinutes;
    }

    private boolean exceedsDayEnd(LocalTime projected, Trip trip) {
        return overflowMinutes(projected, trip) > 0;
    }

    private static final int ROUGH_TRAVEL_MINUTES = 15;

    /** Rough elapsed-minutes-of-day estimate if `target` were inserted at `index` — used only to pick a slot. */
    private int estimateArrivalMinutes(List<TripPlace> stops, int index, LocalTime dayStart) {
        int minutes = (int) Duration.between(LocalTime.MIN, dayStart).toMinutes();
        for (int i = 0; i < index; i++) {
            int stay = stops.get(i).getStayMinutes() != null ? stops.get(i).getStayMinutes() : 0;
            minutes += stay + ROUGH_TRAVEL_MINUTES;
        }
        minutes += ROUGH_TRAVEL_MINUTES;
        return minutes;
    }

    /** Finds the insertion index in [minIndex, maxIndex] whose estimated arrival best matches the window. */
    private int bestIndexForWindow(List<TripPlace> stops, LocalTime dayStart,
                                    LocalTime windowStart, LocalTime windowEnd, int minIndex, int maxIndex) {
        int windowStartMin = (int) Duration.between(LocalTime.MIN, windowStart).toMinutes();
        int windowEndMin = (int) Duration.between(LocalTime.MIN, windowEnd).toMinutes();

        int lo = Math.max(minIndex, 0);
        int hi = Math.min(maxIndex, stops.size());
        int bestIdx = lo;
        long bestScore = Long.MAX_VALUE;
        for (int i = lo; i <= hi; i++) {
            int arrival = estimateArrivalMinutes(stops, i, dayStart);
            long score;
            if (arrival < windowStartMin) {
                score = windowStartMin - arrival;
            } else if (arrival > windowEndMin) {
                score = (arrival - windowEndMin) * 2L;
            } else {
                score = 0;
            }
            if (score < bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }
        return bestIdx;
    }
}
