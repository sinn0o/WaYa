// 보기 링크(viewToken)로 들어온 경우, 하단 탭바에서 편집 전용 화면(설정/장소) 탭을 숨긴다 —
// 실제 수정 API는 editToken 전용이라 서버에서 이미 막혀 있지만, 눌러도 실패하는 탭을 아예 안
// 보이게 해서 혼선을 없앤다. 초안/공유와 상단 "오늘" 버튼은 그대로 둔다.
const TabGate = {
  apply(editable) {
    if (editable) return;
    document.querySelectorAll('.tabbar a[href="/settings"], .tabbar a[href="/places"]')
        .forEach((el) => { el.style.display = "none"; });
  },
};
