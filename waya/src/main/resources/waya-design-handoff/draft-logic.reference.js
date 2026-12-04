// 초안 화면 로직 참고본 (DCLogic 클래스 형식). state/타임테이블 계산/스크롤 연동 로직을 이식할 때 참고하세요.
class Component extends DCLogic {
  constructor(props) {
    super(props);
    this.state = {
      screen: 'draft', dur: 1, pace: 1, st: 2, en: 3, dateOpen: false, addTab: 0,
      title: '광주 겨울 미식 여행', d1: '2026-12-12', d2: '2026-12-13', addr: '', pname: '',
      cat: 0, pri: 1, meal: 2, dayTab: 0, shareTab: 0, tm: {}, md: {}, openT: null,
      places: [
        { name: '국립아시아문화전당', cat: 1, pri: 0, meal: 2 },
        { name: '양림동 역사문화마을', cat: 0, pri: 1, meal: 2 },
        { name: '송정 떡갈비 거리', cat: 2, pri: 1, meal: 0 },
        { name: '무등산 국립공원', cat: 0, pri: 2, meal: 2 },
        { name: '동명동 카페거리', cat: 3, pri: 2, meal: 2 }
      ]
    };
  }
  focusDraft() {
    if (this.state.screen !== 'draft') return;
    setTimeout(() => {
      const g = document.querySelector('.tgrid'), m = document.querySelector('.main');
      if (g && m && g.offsetParent !== null) m.scrollTop += g.getBoundingClientRect().top - m.getBoundingClientRect().top  - 96;
    }, 0);
  }
  scrollToDay(i) {
    const m = document.querySelector('.main'), el = document.querySelector('.mday[data-day="' + i + '"]');
    if (!m || !el || el.offsetParent === null) return;
    this._lock = Date.now() + 800;
    m.scrollTo({ top: m.scrollTop + el.getBoundingClientRect().top - m.getBoundingClientRect().top - 136, behavior: 'smooth' });
  }
  onSpy() {
    if (this._lock && Date.now() < this._lock) return;
    const m = document.querySelector('.main'), els = document.querySelectorAll('.mday');
    if (!m || !els.length || els[0].offsetParent === null) return;
    const line = m.getBoundingClientRect().top + 150;
    let idx = 0;
    els.forEach((el, i) => { if (el.getBoundingClientRect().top <= line) idx = i; });
    if (m.scrollTop + m.clientHeight >= m.scrollHeight - 4) idx = els.length - 1;
    if (idx !== this.state.dayTab) this.setState({ dayTab: idx });
  }
  componentDidMount() {
    this.focusDraft();
    const m = document.querySelector('.main');
    if (m) { this._spy = () => this.onSpy(); m.addEventListener('scroll', this._spy, { passive: true }); }
  }
  componentWillUnmount() { const m = document.querySelector('.main'); if (m && this._spy) m.removeEventListener('scroll', this._spy); }
  componentDidUpdate(p, ps) { if (ps.screen !== this.state.screen || ps.dayTab !== this.state.dayTab) this.focusDraft(); }
  renderVals() {
    const s = this.state;
    const go = (screen) => () => this.setState({ screen });
    const CATS = ['관광지', '전시', '식당', '카페', '쇼핑', '숙소'];
    const PRIS = ['꼭 가야해요', '가고 싶어요', '시간 되면요'];
    const MEALS = ['점심', '저녁', '아무때나'];
    const DURS = ['당일치기', '1박 2일', '2박 3일', '3박 4일'];
    const PACES = ['여유', '보통', '빡빡'];
    const PACE_HINT = ['하루 3곳 안팎으로, 쉬는 시간을 넉넉히 넣어요.', '하루 4~5곳, 이동과 휴식을 균형 있게 짜요.', '하루 6곳까지, 빈틈없이 꽉 채워요.'];
    const STARTS = ['07:00', '08:00', '09:00', '10:00', '11:00'];
    const ENDS = ['18:00', '19:00', '20:00', '21:00', '22:00'];
    const STAY = [120, 90, 60, 45, 60, 0];
    const WD = ['일', '월', '화', '수', '목', '금', '토'];
    const grp = (list, cur, key) => list.map((label, i) => ({ label, on: cur === i ? 'on' : '', pressed: cur === i, pick: () => this.setState({ [key]: i }) }));
    const dayDate = (off) => { const d = new Date(s.d1 + 'T00:00:00'); d.setDate(d.getDate() + off); return d; };
    const fmt = (m) => String(Math.floor(m / 60)).padStart(2, '0') + ':' + String(m % 60).padStart(2, '0');
    const days = s.dur + 1;
    const dayIdx = Math.min(s.dayTab, days - 1);
    const d0 = dayDate(0);

    const places = s.places.map((p, pi) => {
      const upd = (k, v) => () => this.setState({ places: s.places.map((q, qi) => (qi === pi ? Object.assign({}, q, { [k]: v }) : q)) });
      const g = (list, cur, k) => list.map((label, i) => ({ label, on: cur === i ? 'on' : '', pressed: cur === i, pick: upd(k, i) }));
      return { name: p.name, catLabel: CATS[p.cat], stay: p.cat === 5 ? '숙박' : '체류 ' + STAY[p.cat] + '분', isMeal: p.cat === 2, cats: g(CATS, p.cat, 'cat'), pris: g(PRIS, p.pri, 'pri'), meals: g(MEALS, p.meal, 'meal') };
    });

    const DAYS = [
      [['국립아시아문화전당', 'place', 150, 0, '도보'], ['송정 떡갈비 거리', 'meal', 60, 22, '택시'], ['양림동 역사문화마을', 'place', 150, 18, '버스'], ['동명동 카페거리', 'rest', 60, 12, '택시'], ['대인시장', 'meal', 90, 8, '도보']],
      [['무등산 국립공원', 'place', 210, 0, '택시'], ['오리탕 거리', 'meal', 60, 25, '택시'], ['광주비엔날레 전시관', 'place', 120, 20, '버스'], ['양동시장', 'meal', 60, 15, '버스']],
      [['펭귄마을', 'place', 120, 0, '도보'], ['1913송정역시장', 'meal', 60, 20, '버스'], ['광주호 호수생태원', 'place', 120, 25, '택시']],
      [['무각사', 'place', 90, 0, '택시'], ['충장로 카페', 'rest', 60, 15, '버스']]
    ];
    const TYPE = { place: '장소', meal: '식사', rest: '휴식' };
    const dur = (m) => (m < 60 ? m + '분' : Math.floor(m / 60) + '시간' + (m % 60 ? ' ' + (m % 60) + '분' : ''));
    const buildDay = (dayIdx) => {
    let cur = 7 * 60 + s.st * 60;
    const blocks = DAYS[dayIdx].map((b, i) => {
      const id = dayIdx + '-' + i;
      const tv = s.tm[id] !== undefined ? s.tm[id] : b[3];
      const mode = s.md[id] || b[4];
      const start = cur + (i > 0 ? tv : 0);
      cur = start + b[2];
      return {
        name: b[0], type: b[1], typeLabel: TYPE[b[1]], time: fmt(start) + ' – ' + fmt(cur) + ' · ' + b[2] + '분',
        start: fmt(start), h: Math.max(Math.round(b[2] * 50 / 60), 30), top: Math.round((start - 300) * 50 / 60), id, mode, sub: TYPE[b[1]] + ' · ' + dur(b[2]), dot: b[1] === 'rest' ? 'rest' : '', isOpenT: s.openT === id, toggleT: () => this.setState({ openT: s.openT === id ? null : id }), hasTravel: i > 0, tLabel: mode + ' ' + tv + '분', popOpen: i > 0 && s.openT === id, openCls: s.openT === id ? 'open' : '', sel: (e) => e.target.select(), tv,
        dec: () => this.setState({ tm: Object.assign({}, s.tm, { [id]: Math.max(0, tv - 5) }) }),
        setTv: (e) => { const v = parseInt(String(e.target.value).replace(/[^0-9]/g, ''), 10); this.setState({ tm: Object.assign({}, s.tm, { [id]: isNaN(v) ? tv : Math.min(90, Math.max(0, v)) }) }); },
        inc: () => this.setState({ tm: Object.assign({}, s.tm, { [id]: Math.min(90, tv + 5) }) }),
        modes: ['도보', '택시', '버스'].map((l) => ({ label: l, on: mode === l ? 'on' : '', pressed: mode === l, pick: () => this.setState({ md: Object.assign({}, s.md, { [id]: l }) }) }))
      };
    });

    blocks.forEach((b, i) => { const n = blocks[i + 1]; b.hasNext = !!n; if (n) { b.nLabel = n.mode + ' 약 ' + n.tv + '분 (추정)'; b.nOpen = n.isOpenT; b.nToggle = n.toggleT; b.nDec = n.dec; b.nSet = n.setTv; b.nSel = (e) => e.target.select(); b.nInc = n.inc; b.nTv = n.tv; b.nModes = n.modes; } });
    return blocks; };
    const blocks = buildDay(dayIdx);
    const allDays = Array.from({ length: days }, (_, i) => { const dd = dayDate(i); return { i, label: (i + 1) + '일차', date: (dd.getMonth() + 1) + '/' + dd.getDate() + '(' + WD[dd.getDay()] + ')', blocks: buildDay(i) }; });
    const dayTabs = Array.from({ length: days }, (_, i) => {
      const d = dayDate(i);
      return { label: (i + 1) + '일차', sub: (d.getMonth() + 1) + '/' + d.getDate(), on: dayIdx === i ? 'on' : '', pressed: dayIdx === i, pick: () => { this.setState({ dayTab: i }); this.scrollToDay(i); } };
    });

    const nv = (k) => ({ cls: s.screen === k ? 'on' : '', go: go(k) });
    return {
      s: { home: s.screen === 'home', settings: s.screen === 'settings', places: s.screen === 'places', draft: s.screen === 'draft', share: s.screen === 'share', today: s.screen === 'today', dateOpen: s.dateOpen },
      f: { title: s.title, d1: s.d1, d2: s.d2, addr: s.addr, pname: s.pname },
      onTitle: (e) => this.setState({ title: e.target.value }),
      onD1: (e) => this.setState({ d1: e.target.value }),
      onD2: (e) => this.setState({ d2: e.target.value }),
      onAddr: (e) => this.setState({ addr: e.target.value }),
      onPname: (e) => this.setState({ pname: e.target.value }),
      goHome: go('home'), goSettings: go('settings'), goPlaces: go('places'), goDraft: go('draft'), goShare: go('share'), goToday: go('today'),
      navSettings: nv('settings'), navPlaces: nv('places'), navDraft: nv('draft'), navShare: nv('share'),
      todayCls: s.screen === 'today' ? 'on' : '',
      trips: [
        { title: '광주 겨울 미식 여행', dates: '2026.12.12 – 12.13 · 1박 2일', pace: '보통', open: go('settings') },
        { title: '양림동 당일 산책', dates: '2026.12.20 · 당일치기', pace: '여유', open: go('settings') },
        { title: '무등산 가족 여행', dates: '2027.01.09 – 01.11 · 2박 3일', pace: '빡빡', open: go('settings') }
      ],
      durs: grp(DURS, s.dur, 'dur'),
      paces: grp(PACES, s.pace, 'pace'),
      paceHint: PACE_HINT[s.pace],
      starts: grp(STARTS, s.st, 'st'), ends: grp(ENDS, s.en, 'en'),
      stLabel: STARTS[s.st], enLabel: ENDS[s.en],
      tripLabel: s.dur === 0 ? '당일치기 일정' : s.dur + '박 ' + days + '일 일정',
      tripSub: (d0.getMonth() + 1) + '월 ' + d0.getDate() + '일 (' + WD[d0.getDay()] + ') 출발',
      toggleDate: () => this.setState({ dateOpen: !s.dateOpen }),
      addr: { isA: s.addTab === 0, isB: s.addTab === 1, tabA: s.addTab === 0 ? 'on' : '', tabB: s.addTab === 1 ? 'on' : '', goA: () => this.setState({ addTab: 0 }), goB: () => this.setState({ addTab: 1 }) },
      cats: grp(CATS, s.cat, 'cat'), pris: grp(PRIS, s.pri, 'pri'), meals: grp(MEALS, s.meal, 'meal'),
      isMeal: s.cat === 2,
      register: () => { if (!s.pname.trim()) return; this.setState({ places: s.places.concat([{ name: s.pname.trim(), cat: s.cat, pri: s.pri, meal: s.meal }]), pname: '', addr: '' }); },
      plist: places, placeCount: s.places.length,
      dayTabs, blocks, allDays, paceLabel: PACES[s.pace], dayLabel: (dayIdx + 1) + '일차', gridH: 19 * 50 + 16, hours: Array.from({ length: 20 }, (_, i) => ({ label: String(i + 5).padStart(2, '0') + ':00', top: i * 50 })),
      sh: {
        isA: s.shareTab === 0, isB: s.shareTab === 1, tabA: s.shareTab === 0 ? 'on' : '', tabB: s.shareTab === 1 ? 'on' : '',
        goA: () => this.setState({ shareTab: 0 }), goB: () => this.setState({ shareTab: 1 }),
        label: s.shareTab === 0 ? '보기 링크' : '편집 링크',
        desc: s.shareTab === 0 ? '받은 사람은 일정을 볼 수만 있어요.' : '받은 사람도 장소와 순서를 함께 고칠 수 있어요.',
        link: s.shareTab === 0 ? 'waya.app/v/gj-sample' : 'waya.app/e/gj-sample'
      }
    };
  }
}
