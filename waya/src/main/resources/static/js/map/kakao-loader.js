// Deferred kakao.maps.load() init. No-ops gracefully when no app key is configured
// (the Kakao SDK <script> tag itself is only rendered by the template when a key exists).
const KakaoLoader = (() => {
  function ready(callback) {
    if (typeof kakao === "undefined" || !kakao.maps) {
      console.warn("[waya] Kakao Maps SDK가 로드되지 않았습니다 (API 키 미설정). 지도 기능이 비활성화됩니다.");
      return;
    }
    kakao.maps.load(callback);
  }

  return {ready};
})();
