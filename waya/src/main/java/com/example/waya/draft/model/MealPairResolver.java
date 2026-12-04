package com.example.waya.draft.model;

import java.util.ArrayList;
import java.util.List;

import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.MealPreference;

/** Picks a day's lunch/dinner restaurant out of its assigned restaurant pool: places with an
 *  explicit LUNCH/DINNER preference win their slot first, then EITHER-preference places fill
 *  whichever slot is still open. Shared by {@code DraftDayBuilder} and
 *  {@code ScheduleService}/{@code TripExtensionService}'s day restacks so the rule never drifts
 *  between the initial generation path and the restack/extension paths. */
public final class MealPairResolver {

    private MealPairResolver() {
    }

    public static TripPlace[] resolveLunchDinner(List<TripPlace> restaurants) {
        TripPlace lunch = null;
        TripPlace dinner = null;
        List<TripPlace> flexible = new ArrayList<>();
        for (TripPlace r : restaurants) {
            if (r.getMealPreference() == MealPreference.LUNCH && lunch == null) {
                lunch = r;
            } else if (r.getMealPreference() == MealPreference.DINNER && dinner == null) {
                dinner = r;
            } else {
                flexible.add(r);
            }
        }
        for (TripPlace r : flexible) {
            if (lunch == null) {
                lunch = r;
            } else if (dinner == null) {
                dinner = r;
            }
        }
        return new TripPlace[]{lunch, dinner};
    }
}
