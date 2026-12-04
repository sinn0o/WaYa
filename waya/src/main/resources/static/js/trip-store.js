// localStorage list of trips the browser created (F8). Per-viewer convenience only —
// never read back by the server, never treated as the source of truth.
const TripStore = (() => {
  const KEY = "waya.trips";

  function list() {
    try {
      const raw = localStorage.getItem(KEY);
      return raw ? JSON.parse(raw) : [];
    } catch (e) {
      return [];
    }
  }

  function add(trip) {
    try {
      const trips = list();
      trips.unshift(trip);
      localStorage.setItem(KEY, JSON.stringify(trips));
    } catch (e) {
      // localStorage unavailable (private window, blocked storage) — fail silently.
    }
  }

  function remove(tripId) {
    try {
      const trips = list().filter((t) => t.tripId !== tripId);
      localStorage.setItem(KEY, JSON.stringify(trips));
    } catch (e) {
      // ignore
    }
  }

  return {list, add, remove};
})();
