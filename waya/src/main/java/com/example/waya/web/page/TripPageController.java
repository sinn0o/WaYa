package com.example.waya.web.page;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import jakarta.servlet.http.HttpServletResponse;

import com.example.waya.repository.TripRepository;

/**
 * Serves token-scoped pages under both /t/{viewToken} and /e/{editToken} (PRD F1). The same
 * templates are used for both; page JS calls GET /api/trips/{token} and reads the `editable`
 * flag to decide whether to show edit affordances, rather than branching per URL prefix here.
 *
 * Every tokened visit also remembers the token in a cookie ("waya_last_trip") so the plain,
 * tokenless routes below (/settings, /places, /draft, /share, /today) can serve the same page
 * without the token showing in the address bar. This is a client-side convenience only — the
 * real API endpoints still require the token on every request, so security is unchanged.
 */
@Controller
public class TripPageController {

    private static final String LAST_TRIP_COOKIE = "waya_last_trip";

    private final TripRepository tripRepository;

    public TripPageController(TripRepository tripRepository) {
        this.tripRepository = tripRepository;
    }

    @GetMapping("/t/{token}")
    public String tripViewHome(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "draft";
    }

    @GetMapping("/e/{token}")
    public String tripEditHome(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "trip-settings";
    }

    @GetMapping({"/t/{token}/settings", "/e/{token}/settings"})
    public String settings(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "trip-settings";
    }

    @GetMapping({"/t/{token}/places", "/e/{token}/places"})
    public String places(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "places";
    }

    @GetMapping({"/t/{token}/draft", "/e/{token}/draft"})
    public String draft(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "draft";
    }

    @GetMapping({"/t/{token}/share", "/e/{token}/share"})
    public String share(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "share";
    }

    @GetMapping({"/t/{token}/today", "/e/{token}/today"})
    public String today(@PathVariable String token, Model model, HttpServletResponse response) {
        rememberToken(token, response);
        model.addAttribute("token", token);
        return "mobile-today";
    }

    // --- Tokenless convenience routes, backed by the "last opened trip" cookie ---

    @GetMapping("/settings")
    public String settingsNoToken(@CookieValue(name = LAST_TRIP_COOKIE, required = false) String token, Model model,
                                   HttpServletResponse response) {
        return withCookieToken(token, model, "trip-settings", response);
    }

    @GetMapping("/places")
    public String placesNoToken(@CookieValue(name = LAST_TRIP_COOKIE, required = false) String token, Model model,
                                 HttpServletResponse response) {
        return withCookieToken(token, model, "places", response);
    }

    @GetMapping("/draft")
    public String draftNoToken(@CookieValue(name = LAST_TRIP_COOKIE, required = false) String token, Model model,
                                HttpServletResponse response) {
        return withCookieToken(token, model, "draft", response);
    }

    @GetMapping("/share")
    public String shareNoToken(@CookieValue(name = LAST_TRIP_COOKIE, required = false) String token, Model model,
                                HttpServletResponse response) {
        return withCookieToken(token, model, "share", response);
    }

    @GetMapping("/today")
    public String todayNoToken(@CookieValue(name = LAST_TRIP_COOKIE, required = false) String token, Model model,
                                HttpServletResponse response) {
        return withCookieToken(token, model, "mobile-today", response);
    }

    /** Verifies the cookie-remembered token still points at a real trip before serving the page —
     *  otherwise the page would load fine but every API call underneath it would 404 with a
     *  cryptic "Trip not found", since this cookie is purely a client-side convenience that was
     *  never itself validated against the database. A deleted/stale token just bounces home,
     *  clearing the dead cookie so the redirect loop can't repeat on the next visit. */
    private String withCookieToken(String token, Model model, String view, HttpServletResponse response) {
        boolean exists = token != null && !token.isBlank()
                && (tripRepository.findByEditToken(token).isPresent() || tripRepository.findByViewToken(token).isPresent());
        if (!exists) {
            if (token != null) {
                forgetToken(response);
            }
            return "redirect:/";
        }
        model.addAttribute("token", token);
        return view;
    }

    private void rememberToken(String token, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(LAST_TRIP_COOKIE, token)
                .path("/")
                .maxAge(Duration.ofDays(30))
                .httpOnly(true)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void forgetToken(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(LAST_TRIP_COOKIE, "")
                .path("/")
                .maxAge(Duration.ZERO)
                .httpOnly(true)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
