// Thin fetch wrapper: JSON headers, 409 (optimistic-lock conflict) handling.
const ApiClient = (() => {
  async function request(method, url, body) {
    const res = await fetch(url, {
      method,
      headers: body ? {"Content-Type": "application/json"} : undefined,
      body: body ? JSON.stringify(body) : undefined,
    });

    if (res.status === 409) {
      const data = await safeJson(res);
      window.dispatchEvent(new CustomEvent("waya:version-conflict", {detail: data}));
      throw new Error("VERSION_CONFLICT");
    }
    if (!res.ok) {
      const data = await safeJson(res);
      throw new Error((data && (data.message || data.error)) || ("HTTP " + res.status));
    }
    if (res.status === 204) {
      return null;
    }
    return safeJson(res);
  }

  async function safeJson(res) {
    try {
      return await res.json();
    } catch (e) {
      return null;
    }
  }

  return {
    get: (url) => request("GET", url),
    post: (url, body) => request("POST", url, body),
    patch: (url, body) => request("PATCH", url, body),
    put: (url, body) => request("PUT", url, body),
    del: (url) => request("DELETE", url),
  };
})();

window.addEventListener("waya:version-conflict", () => {
  alert("다른 곳에서 이 여행이 먼저 수정되었습니다. 최신 내용을 다시 불러옵니다.");
  location.reload();
});
