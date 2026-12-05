/* 가계부 화면 로직 (C안: 달력 다이어리형) */
(function () {
  'use strict';
  const C = window.Core, P = window.Parser, X = window.XLSX, I = window.Importer;
  const $ = id => document.getElementById(id);
  const HAS_NATIVE = !!window.Native;

  // ---------- 네이티브 브리지 ----------
  const cbs = {}; let cbSeq = 0;
  function nativeAsync(method, ...args) {
    return new Promise(resolve => {
      if (!HAS_NATIVE || typeof window.Native[method] !== 'function') return resolve({ ok: false, error: 'unsupported' });
      const id = 'c' + (++cbSeq); cbs[id] = resolve;
      try { window.Native[method](id, ...args); } catch (e) { delete cbs[id]; resolve({ ok: false, error: String(e) }); }
    });
  }
  function nativeSync(method, ...args) {
    if (!HAS_NATIVE || typeof window.Native[method] !== 'function') return null;
    try { return window.Native[method](...args); } catch (e) { return null; }
  }

  // ---------- 저장 ----------
  let S;
  function load() {
    let raw = null;
    try {
      const txt = HAS_NATIVE ? nativeSync('load') : localStorage.getItem('ledger2');
      if (txt) raw = JSON.parse(txt);
    } catch (e) { raw = null; }
    if (!raw) { // v0.1(WebView localStorage) 데이터가 있으면 이전
      try { const old = localStorage.getItem('ledger'); if (old) { raw = JSON.parse(old); } } catch (e) { /* 없음 */ }
    }
    S = raw ? C.migrate(raw) : C.defaults();
    if (!raw && !HAS_NATIVE) seedDemo(); // 브라우저 미리보기 전용 예시 데이터
  }
  function save() {
    const txt = JSON.stringify(S);
    if (HAS_NATIVE) nativeSync('save', txt); else { try { localStorage.setItem('ledger2', txt); } catch (e) { /* 저장 불가 환경 */ } }
    updateWidget();
  }

  // ---------- 포맷 ----------
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const won = n => Math.round(Number(n) || 0).toLocaleString('ko-KR');
  const sgn = n => (n > 0 ? '+' : n < 0 ? '−' : '') + won(Math.abs(n));
  const pct = (r, d = 1) => (r > 0 ? '+' : r < 0 ? '−' : '') + Math.abs(r * 100).toFixed(d) + '%';
  const pc = n => n > 0.0000001 ? 'up' : n < -0.0000001 ? 'dn' : '';
  const man = n => { const v = Math.abs(n) / 10000; const s = v >= 100 ? Math.round(v).toLocaleString('ko-KR') : v >= 10 ? v.toFixed(0) : v.toFixed(1).replace(/\.0$/, ''); return (n < 0 ? '−' : '') + s + '만'; };
  const short = n => Math.abs(n) >= 10000 ? man(n) : won(n);
  const num = v => Number(String(v == null ? '' : v).replace(/[^\d.\-]/g, '')) || 0;
  const today = () => C.todayStr();
  const WD = ['일', '월', '화', '수', '목', '금', '토'];
  const dLabel = d => { const x = C.parseDate(d); return (x.getMonth() + 1) + '월 ' + x.getDate() + '일 (' + WD[x.getDay()] + ')'; };
  const PALETTE = ['#e07a3f', '#3f7fbf', '#2f9e8f', '#8a63c9', '#d4508a', '#7d8f2e', '#c9813a', '#4a8fd4', '#b0533d', '#5f6fd1', '#2d8a5a', '#a35fa8'];
  const catColor = c => { let h = 0; for (const ch of String(c)) h = (h * 31 + ch.charCodeAt(0)) >>> 0; return PALETTE[h % PALETTE.length]; };
  const acc = id => S.accounts.find(a => a.id === id);
  // 카드사·은행 (값은 문자 파서가 돌려주는 이름과 같아야 함)
  const ISSUERS = [['신한', '신한'], ['국민', 'KB국민'], ['삼성', '삼성'], ['현대', '현대'], ['롯데', '롯데'], ['하나', '하나'], ['우리', '우리'], ['BC', 'BC(비씨)'], ['농협', 'NH농협'], ['기업', 'IBK기업'], ['씨티', '씨티'], ['카카오뱅크', '카카오뱅크'], ['토스', '토스'], ['케이뱅크', '케이뱅크'], ['수협', '수협'], ['광주', '광주'], ['전북', '전북'], ['제주', '제주'], ['부산', 'BNK부산'], ['경남', 'BNK경남'], ['대구', 'iM뱅크(대구)'], ['우체국', '우체국'], ['새마을', '새마을금고'], ['신협', '신협']];
  const issuerOf = a => { if (!a) return ''; if (a.issuer) return a.issuer; const base = a.name.replace(/\(.*?\)/g, '').replace(/\s/g, ''); const d = P.detectIssuer(/카드|체크/.test(base) ? base : base + '카드'); return d ? d.issuer : ''; };
  const accName = id => (acc(id) || {}).name || '미지정';

  // ---------- 아이콘 ----------
  const IC = {
    home: '<path d="M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
    calendar: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>',
    list: '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
    stats: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
    budget: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    fixed: '<path d="M17 2l4 4-4 4"/><path d="M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4"/><path d="M21 13v1a4 4 0 0 1-4 4H3"/>',
    assets: '<rect x="3" y="6" width="18" height="14" rx="2"/><path d="M16 13h2M3 10h18"/>',
    debts: '<path d="M12 2v20M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6"/>',
    invest: '<path d="M3 17l6-6 4 4 8-8M15 7h6v6"/>',
    dividend: '<circle cx="12" cy="12" r="9"/><path d="M8 12h8M12 8v8"/>',
    cards: '<rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20M6 15h4"/>',
    settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    chev: '<path d="M15 18l-6-6 6-6"/>', chevR: '<path d="M9 18l6-6-6-6"/>',
    grid: '<rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="M21 21l-4.3-4.3"/>',
    bell: '<path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0"/>',
    finger: '<path d="M12 11v4M8 8.5a5 5 0 0 1 8 0M6 13a6 6 0 0 1 .3-2M18 13c0 3-1 5-2 7M9 21c1-2 1.5-4 1.5-7a1.5 1.5 0 0 1 3 0c0 1 0 2-.2 3"/>',
    drag: '<path d="M8 6h.01M8 12h.01M8 18h.01M16 6h.01M16 12h.01M16 18h.01"/>'
  };
  const icon = (k, s) => `<svg viewBox="0 0 24 24" ${s ? `width="${s}" height="${s}"` : ''} fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${IC[k] || ''}</svg>`;

  // ---------- 화면 상태 ----------
  const view = { page: 'home', ym: C.monthOf(today()), day: today(), unit: 'month', statAnchor: today(), q: { from: '', to: '', min: '', max: '', text: '', cat: '', type: '', acct: '' }, divUnit: 'stock', listLimit: 200, history: [] };
  const menuName = id => (C.MENU_DEFS.find(m => m.id === id) || {}).name || id;
  const menuVisible = id => { const m = S.settings.menus.find(x => x.id === id); return !m || m.show; };

  function go(page, opts) {
    if (page !== view.page) view.history.push(view.page);
    view.page = page; Object.assign(view, opts || {}); closeSheet(); render(); window.scrollTo(0, 0);
  }

  // ---------- 공통 조각 ----------
  function txRow(t) {
    const tags = (t.src === 'sms' ? '<span class="tag">문자</span>' : t.src === 'noti' ? '<span class="tag">알림</span>' : '') + (t.src === 'fixed' ? '<span class="tag">고정</span>' : '') +
      (t.isCancel ? '<span class="tag warn">취소 알림</span>' : t.cancelled ? '<span class="tag warn">취소됨</span>' : '') + (t.review ? '<span class="tag warn">분류 확인</span>' : '');
    let amt, ic, sub;
    if (t.type === 'transfer') {
      amt = `<span class="num">${won(t.amount)}</span>`; ic = `<div class="ic" style="background:#7b8a80">↔</div>`;
      sub = `${accName(t.acct)} → ${accName(t.toAcct)} · 자산 이동`;
    } else {
      amt = t.type === 'in' ? `<span class="num inc">+${won(t.amount)}</span>` : `<span class="num">−${won(t.amount)}</span>`;
      ic = `<div class="ic" style="background:${catColor(t.cat)}">${esc((t.cat || '?')[0])}</div>`;
      sub = `${esc(t.cat)} · ${esc(accName(t.acct))}${t.time ? ' · ' + t.time : ''}`;
    }
    return `<button class="tx ${t.cancelled || t.isCancel ? 'cancelled' : ''}" onclick="A.editTx('${t.id}')">${ic}<div class="t"><b>${esc(t.merchant || t.cat || '이체')}${tags}</b><small>${sub}${t.memo ? ' · ' + esc(t.memo) : ''}</small></div><div class="a">${amt}</div></button>`;
  }
  const txList = arr => arr.length ? arr.map(txRow).join('') : '<div class="empty">기록이 없어요</div>';
  const sortTx = arr => arr.slice().sort((a, b) => b.date.localeCompare(a.date) || (b.time || '').localeCompare(a.time || ''));
  function monthNav(label) {
    return `<div class="row" style="margin:2px 0 6px"><button class="iconbtn" onclick="A.month(-1)" aria-label="이전 달">${icon('chev')}</button><b class="hd" style="font-size:18px">${label || view.ym.replace('-', '년 ') + '월'}</b><button class="iconbtn" onclick="A.month(1)" aria-label="다음 달">${icon('chevR')}</button></div>`;
  }
  function donut(items, size = 120, th = 18) {
    const tot = items.reduce((a, x) => a + Math.max(0, x.v), 0); if (!tot) return `<svg width="${size}" height="${size}"><circle cx="${size / 2}" cy="${size / 2}" r="${(size - th) / 2}" fill="none" stroke="var(--line)" stroke-width="${th}"/></svg>`;
    const R = (size - th) / 2, Cc = 2 * Math.PI * R; let off = 0;
    return `<svg class="chart" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" style="flex:0 0 auto" role="img" aria-label="비중 차트"><g transform="rotate(-90 ${size / 2} ${size / 2})">${items.filter(x => x.v > 0).map(x => { const l = x.v / tot * Cc; const s = `<circle cx="${size / 2}" cy="${size / 2}" r="${R}" fill="none" stroke="${x.c}" stroke-width="${th}" stroke-dasharray="${Math.max(0, l - 1.5)} ${Cc - l + 1.5}" stroke-dashoffset="${-off}"/>`; off += l; return s; }).join('')}</g></svg>`;
  }
  function bars(data, opts = {}) { // data: [{k,label,inc,out}]
    const w = 320, h = 150, bh = 18, pad = 4, n = data.length || 1;
    const mx = Math.max(1, ...data.map(d => Math.max(d.inc, d.out)));
    const gw = (w - pad * 2) / n, bw = Math.max(2, Math.min(12, gw / 2 - 2));
    const y = v => (h - bh) - v / mx * (h - bh - 10);
    const step = Math.ceil(n / 8);
    return `<svg class="chart" viewBox="0 0 ${w} ${h}" width="100%" height="${h}" role="img" aria-label="수입·지출 비교 차트">
      <line x1="0" x2="${w}" y1="${h - bh}" y2="${h - bh}" stroke="var(--line)"/>
      <line x1="0" x2="${w}" y1="${y(mx / 2)}" y2="${y(mx / 2)}" stroke="var(--line)" stroke-dasharray="3 3"/>
      <text x="${w - 2}" y="${y(mx / 2) - 3}" text-anchor="end">${short(mx / 2)}</text>
      ${data.map((d, i) => { const cx = pad + gw * i + gw / 2; return `<rect x="${cx - bw - 1}" y="${y(d.inc)}" width="${bw}" height="${(h - bh) - y(d.inc)}" rx="2" fill="var(--inc)"/><rect x="${cx + 1}" y="${y(d.out)}" width="${bw}" height="${(h - bh) - y(d.out)}" rx="2" fill="var(--exp)"/>${i % step === 0 ? `<text x="${cx}" y="${h - 4}" text-anchor="middle">${esc(d.label)}</text>` : ''}`; }).join('')}
    </svg>`;
  }
  function lineChart(vals, labels, col = 'var(--up)', fmt = v => pct(v)) {
    const w = 320, h = 130, bh = 18; if (vals.length < 2) return '<div class="empty">그래프는 두 달 이상 기록이 쌓이면 표시돼요</div>';
    const mn = Math.min(0, ...vals), mx = Math.max(0.0001, ...vals); const span = (mx - mn) || 1;
    const x = i => 6 + i * (w - 12) / (vals.length - 1), y = v => (h - bh) - (v - mn) / span * (h - bh - 14) - 2;
    const pts = vals.map((v, i) => `${x(i).toFixed(1)},${y(v).toFixed(1)}`).join(' '); const L = vals.length - 1;
    const step = Math.ceil(vals.length / 6);
    return `<svg class="chart" viewBox="0 0 ${w} ${h}" width="100%" height="${h}" role="img" aria-label="추이 그래프">
      <line x1="0" x2="${w}" y1="${y(0)}" y2="${y(0)}" stroke="var(--line)"/>
      <polygon points="${x(0)},${y(0)} ${pts} ${x(L)},${y(0)}" fill="${col}" fill-opacity=".14"/>
      <polyline points="${pts}" fill="none" stroke="${col}" stroke-width="2.2" stroke-linejoin="round"/>
      <circle cx="${x(L)}" cy="${y(vals[L])}" r="4" fill="${col}" stroke="var(--surface)" stroke-width="2"/>
      <text x="${Math.min(x(L), w - 4)}" y="${Math.max(10, y(vals[L]) - 8)}" text-anchor="end">${fmt(vals[L])}</text>
      ${labels.map((l, i) => i % step === 0 || i === L ? `<text x="${x(i)}" y="${h - 4}" text-anchor="middle">${esc(l)}</text>` : '').join('')}
    </svg>`;
  }

  // ---------- 페이지: 홈 ----------
  function pageHome() {
    const m = C.sumMonth(S, view.ym), bs = C.budgetStatus(S, view.ym), nw = C.netWorth(S), inv = C.investSummary(S);
    const reviewN = S.tx.filter(t => t.review && !t.cancelled).length;
    const parts = {};
    // 이번 주 날짜 띠 (선택일 기준 월~일)
    const wk = C.weekKey(view.day); const bd = C.byDay(S, C.monthOf(wk)); const bd2 = C.byDay(S, C.monthOf(C.addDays(wk, 6)));
    parts.week = `<div class="week">${[0, 1, 2, 3, 4, 5, 6].map(i => { const d = C.addDays(wk, i); const v = (bd[d] || bd2[d] || {}); return `<button class="${d === view.day ? 'on' : ''}" onclick="A.pickDay('${d}')">${'월화수목금토일'[i]}<b>${+d.slice(8)}</b><i class="${v.out ? 'has' : ''}"></i></button>`; }).join('')}</div>`;
    parts.balance = `<div class="card center"><span class="sticker">${+view.ym.slice(5)}월 수입 − 지출</span><div class="big num ${m.net < 0 ? 'exp' : ''}">${sgn(m.net)}원</div><small class="muted">수입 <b class="inc num">${won(m.inc)}</b> · 지출 <b class="num">${won(m.out)}</b></small></div>`;
    const bub = [];
    if (cardOn('budget')) bub.push(`<button class="card" style="border:0" onclick="A.go('budget')"><small class="muted">예산 사용</small><span class="mid num">${bs.total ? Math.round(bs.rate * 100) + '%' : '미설정'}</span><div class="meter ${bs.rate > 1 ? 'over' : ''}" style="margin-top:6px"><i style="width:${Math.min(100, bs.rate * 100)}%"></i></div>${bs.total ? `<small class="muted">${bs.remain >= 0 ? '남은 예산 ' + short(bs.remain) : short(-bs.remain) + ' 초과'}</small>` : ''}</button>`);
    if (cardOn('networth')) bub.push(`<button class="card" style="border:0" onclick="A.go('assets')"><small class="muted">순자산</small><span class="mid num">${man(nw.net)}</span><small class="muted">자산 ${man(nw.assets)} · 부채 ${man(nw.debts)}</small></button>`);
    if (cardOn('invest')) bub.push(`<button class="card" style="border:0" onclick="A.go('invest')"><small class="muted">주식투자 손익</small><span class="mid num ${pc(inv.profit)}">${sgn(Math.round(inv.profit / 10000)) === '0' ? '0' : (inv.profit >= 0 ? '+' : '') + man(inv.profit)}</span><small class="${pc(inv.rate)}">${pct(inv.rate)} · 평가 ${sgn(Math.round(inv.evalPL / 1000) * 1000)}</small></button>`);
    parts.bubbles = bub.length ? `<div class="grid${bub.length === 3 ? '3' : '2'} bubble">${bub.join('')}</div>` : '';
    const dayTx = sortTx(S.tx.filter(t => t.date === view.day));
    const dsum = C.sumRange(S, view.day, view.day);
    parts.today = `<div class="sec-title"><span>${view.day === today() ? '오늘' : dLabel(view.day)} 기록</span><button class="link" onclick="A.newTx('${view.day}')">+ 추가</button></div><div class="card tight">${txList(dayTx)}</div>${dayTx.length ? `<div class="row muted" style="font-size:13px;padding:0 4px"><span>이 날 합계</span><span>수입 ${won(dsum.inc)} · 지출 ${won(dsum.out)}</span></div>` : ''}`;
    const up = upcoming();
    parts.upcoming = `<div class="sec-title"><span>곧 나갈 돈</span><button class="link" onclick="A.go('fixed')">고정지출 ›</button></div><div class="card tight">${up.length ? up.slice(0, 5).map(u => `<div class="tx"><div class="ic" style="background:${u.kind === 'card' ? '#3f7fbf' : catColor(u.cat)}">${esc(u.kind === 'card' ? '카' : (u.cat || '고')[0])}</div><div class="t"><b>${esc(u.name)}</b><small>${u.date.slice(5).replace('-', '/')} · ${u.kind === 'card' ? '카드 결제 예상 금액' : '고정지출 자동 등록'}</small></div><div class="a num">−${won(u.amount)}</div></div>`).join('') : '<div class="empty">2주 안에 예정된 지출이 없어요</div>'}</div>`;
    parts.recent = `<div class="sec-title"><span>최근 거래</span><button class="link" onclick="A.go('list')">전체 ›</button></div><div class="card tight">${txList(sortTx(S.tx).slice(0, 6))}</div>`;
    const order = S.settings.homeCards.filter(c => c.show).map(c => c.id);
    const left = [], right = [];
    const ps = HAS_NATIVE ? permStatus() : {};
    if (S.settings.autoRecord.sms && ps.sms === false) left.push(`<button class="banner" onclick="A.enableSms()">${icon('bell', 20)}<span>결제 문자 자동 기록이 아직 동작하지 않아요. <b>눌러서 문자 권한 허용</b></span></button>`);
    else if (S.settings.autoRecord.noti && ps.noti === false) left.push(`<button class="banner" onclick="A.sheetNoti()">${icon('bell', 20)}<span>채팅+·카카오톡·카드사 앱 알림도 자동 기록하려면 <b>알림 접근 허용</b></span></button>`);
    left.push(`<button class="btn primary" style="width:100%;margin-bottom:12px" onclick="A.smsImportAll()">카드 문자 불러오기 (이번 달)</button>`);
    if (reviewN) left.push(`<button class="banner" onclick="A.sheetReview()">${icon('bell', 20)}<span>자동 기록 <b>${reviewN}건</b>의 분류를 확인해 주세요</span></button>`);
    let bubblesPlaced = false;
    for (const id of order) {
      let html = '';
      if (id === 'budget' || id === 'networth' || id === 'invest') { if (bubblesPlaced) continue; bubblesPlaced = true; html = parts.bubbles; }
      else html = parts[id] || '';
      if (!html) continue;
      (['today', 'upcoming', 'recent'].includes(id) ? right : left).push(html);
    }
    return `${monthNav()}<div class="cols"><div class="col">${left.join('')}</div><div class="col">${right.join('')}</div></div>`;
  }
  const cardOn = id => (S.settings.homeCards.find(c => c.id === id) || {}).show;
  function upcoming() {
    const t = today(), until = C.addDays(t, 14);
    const list = C.upcomingFixed(S, t, 14).filter(u => u.type !== 'in');
    for (const a of S.accounts.filter(x => x.kind === 'card')) {
      const b = C.cardBill(S, a, t);
      if (b.payDate <= until && b.amount > 0) list.push({ date: b.payDate, name: a.name + ' 결제', amount: b.amount, kind: 'card' });
    }
    return list.sort((a, b) => a.date.localeCompare(b.date));
  }

  // ---------- 페이지: 달력 ----------
  function pageCalendar() {
    const [y, mo] = view.ym.split('-').map(Number);
    const first = new Date(y, mo - 1, 1).getDay(), dim = C.daysInMonth(y, mo), bd = C.byDay(S, view.ym), m = C.sumMonth(S, view.ym);
    const fixedDays = new Set(); S.fixed.filter(f => !f.paused).forEach(f => C.occurrences(f, view.ym + '-01', view.ym + '-' + C.pad(dim)).forEach(d => fixedDays.add(d)));
    S.accounts.filter(a => a.kind === 'card').forEach(a => { const d = C.clampDay(view.ym, Number(a.payDay) || 14); fixedDays.add(d); });
    let cells = WD.map(h => `<div class="h">${h}</div>`).join('');
    for (let i = 0; i < first; i++) cells += '<div></div>';
    for (let d = 1; d <= dim; d++) {
      const ds = view.ym + '-' + C.pad(d), v = bd[ds] || {}, wd = (first + d - 1) % 7;
      cells += `<button class="${wd === 0 ? 'sun' : wd === 6 ? 'sat' : ''} ${ds === view.day ? 'sel' : ''} ${ds === today() ? 'today' : ''}" onclick="A.pickDay('${ds}',1)"><span class="n">${d}</span>${v.inc ? `<span class="i">+${short(v.inc)}</span>` : ''}${v.out ? `<span class="e">−${short(v.out)}</span>` : ''}${fixedDays.has(ds) ? '<span class="dot"></span>' : ''}</button>`;
    }
    const sel = view.day.startsWith(view.ym) ? view.day : view.ym + '-01';
    const dayTx = sortTx(S.tx.filter(t => t.date === sel)); const ds = C.sumRange(S, sel, sel);
    return `${monthNav()}<div class="cols"><div class="col">
      <div class="card"><div class="row"><span>수입 <b class="inc num">${won(m.inc)}</b></span><span>지출 <b class="num">${won(m.out)}</b></span></div><div class="row" style="margin-top:4px"><span class="muted">잔액 (수입 − 지출)</span><b class="num">${sgn(m.net)}</b></div></div>
      <div class="card" style="padding:10px 8px"><div class="cal">${cells}</div><div class="muted" style="font-size:12px;margin:8px 4px 0"><span class="dot"></span> 고정지출·카드 결제일</div></div>
    </div><div class="col">
      <div class="sec-title"><span>${dLabel(sel)}</span><button class="link" onclick="A.newTx('${sel}')">+ 추가</button></div>
      <div class="card"><div class="row" style="font-size:13px"><span>수입 <b class="inc num">${won(ds.inc)}</b></span><span>지출 <b class="num">${won(ds.out)}</b></span><span>잔액 <b class="num">${sgn(ds.net)}</b></span></div></div>
      <div class="card tight">${txList(dayTx)}</div>
    </div></div>`;
  }

  // ---------- 페이지: 거래내역·검색 ----------
  function pageList() {
    const q = view.q; const filtered = !!(q.from || q.to || q.min || q.max || q.text || q.cat || q.type || q.acct);
    const res = filtered ? C.search(S, q) : sortTx(S.tx.filter(t => t.date.startsWith(view.ym)));
    let inc = 0, out = 0; res.forEach(t => { if (t.cancelled || t.isCancel) return; if (t.type === 'in') inc += t.amount; else if (t.type === 'out') out += t.amount; });
    const shown = res.slice(0, view.listLimit); let html = '', cur = '';
    let group = [];
    const flush = () => { if (!group.length) return; const s = C.sumRange(S, cur, cur); html += `<div class="dayhead"><span>${dLabel(cur)}</span><span class="num">${s.inc ? '+' + won(s.inc) + ' ' : ''}${s.out ? '−' + won(s.out) : ''}</span></div><div class="card tight">${group.map(txRow).join('')}</div>`; group = []; };
    for (const t of shown) { if (t.date !== cur) { flush(); cur = t.date; } group.push(t); }
    flush();
    const cats = [...S.cats.out, ...S.cats.in];
    return `${filtered ? '' : monthNav()}
    <details class="card" ${filtered ? 'open' : ''}><summary class="row" style="list-style:none;cursor:pointer"><b>${icon('search', 18)} 검색 ${filtered ? '<span class="tag warn">적용 중</span>' : ''}</b><span class="muted">기간·금액·상호명·항목</span></summary>
      <div class="stack" style="margin-top:10px">
        <div class="fgrid"><label class="f"><span>시작일</span><input class="in-f" type="date" id="q-from" value="${q.from}"></label><label class="f"><span>종료일</span><input class="in-f" type="date" id="q-to" value="${q.to}"></label></div>
        <div class="fgrid"><label class="f"><span>최소 금액</span><input class="in-f" inputmode="numeric" id="q-min" value="${q.min}"></label><label class="f"><span>최대 금액</span><input class="in-f" inputmode="numeric" id="q-max" value="${q.max}"></label></div>
        <label class="f"><span>상호명·메모</span><input class="in-f" id="q-text" value="${esc(q.text)}" placeholder="예: 스타벅스"></label>
        <div class="fgrid"><label class="f"><span>항목</span><select class="in-f" id="q-cat"><option value="">전체</option>${cats.map(c => `<option ${c === q.cat ? 'selected' : ''}>${esc(c)}</option>`).join('')}</select></label>
        <label class="f"><span>유형</span><select class="in-f" id="q-type"><option value="">전체</option><option value="out" ${q.type === 'out' ? 'selected' : ''}>지출</option><option value="in" ${q.type === 'in' ? 'selected' : ''}>수입</option><option value="transfer" ${q.type === 'transfer' ? 'selected' : ''}>이체</option></select></label></div>
        <label class="f"><span>결제·입금 수단</span><select class="in-f" id="q-acct"><option value="">전체</option>${S.accounts.map(a => `<option value="${a.id}" ${a.id === q.acct ? 'selected' : ''}>${esc(a.name)}</option>`).join('')}</select></label>
        <div class="btns"><button class="btn" onclick="A.searchReset()">초기화</button><button class="btn primary" onclick="A.searchRun()">검색</button></div>
      </div></details>
    <div class="card" style="margin-top:12px"><div class="row"><span>${filtered ? '검색 결과 ' + res.length + '건' : '이번 달 ' + res.length + '건'}</span><span class="num"><span class="inc">+${won(inc)}</span> · −${won(out)}</span></div></div>
    ${html || '<div class="empty">거래가 없어요</div>'}
    ${res.length > shown.length ? `<button class="btn block" style="margin-top:12px" onclick="A.more()">더 보기 (${res.length - shown.length}건)</button>` : ''}`;
  }

  // ---------- 페이지: 통계 ----------
  function statRange() {
    const a = view.statAnchor, u = view.unit;
    if (u === 'day') { const ym = C.monthOf(a); const [f, t] = C.monthRange(ym); return { from: f, to: t, title: ym.replace('-', '년 ') + '월 일별', lab: k => String(+k.slice(8)) }; }
    if (u === 'week') { const end = C.addDays(C.weekKey(a), 6); return { from: C.addDays(C.weekKey(a), -7 * 11), to: end, title: '최근 12주 주별', lab: k => (+k.slice(5, 7)) + '/' + (+k.slice(8)) }; }
    if (u === 'month') { const y = a.slice(0, 4); return { from: y + '-01-01', to: y + '-12-31', title: y + '년 월별', lab: k => (+k.slice(5)) + '월' }; }
    const y = +a.slice(0, 4); return { from: (y - 4) + '-01-01', to: y + '-12-31', title: (y - 4) + '~' + y + '년 연도별', lab: k => k };
  }
  function pageStats() {
    const r = statRange(); const ser = C.series(S, view.unit, r.from, r.to).map(d => ({ ...d, label: r.lab(d.k) }));
    const tot = ser.reduce((a, d) => ({ inc: a.inc + d.inc, out: a.out + d.out }), { inc: 0, out: 0 });
    const cats = C.byCategory(S, r.from, r.to, 'out'); const icats = C.byCategory(S, r.from, r.to, 'in');
    const cmax = cats[0] ? cats[0].v : 1;
    const nonzero = ser.filter(d => d.out > 0).length || 1;
    const tabs = [['day', '일별'], ['week', '주별'], ['month', '월별'], ['year', '연도별']];
    return `<div class="seg" style="margin:4px 0 10px">${tabs.map(([k, l]) => `<button class="${view.unit === k ? 'on' : ''}" onclick="A.unit('${k}')">${l}</button>`).join('')}</div>
    <div class="row" style="margin-bottom:6px"><button class="iconbtn" onclick="A.statMove(-1)" aria-label="이전">${icon('chev')}</button><b class="hd" style="font-size:17px">${r.title}</b><button class="iconbtn" onclick="A.statMove(1)" aria-label="다음">${icon('chevR')}</button></div>
    <div class="cols"><div class="col">
      <div class="card"><div class="row" style="margin-bottom:6px"><b>수입·지출 비교</b><small class="muted"><span class="inc">■</span> 수입 <span class="exp">■</span> 지출</small></div>${bars(ser)}
        <div class="kv" style="margin-top:8px"><div><span class="muted">수입 합계</span><b class="num inc">${won(tot.inc)}</b></div><div><span class="muted">지출 합계</span><b class="num">${won(tot.out)}</b></div>
        <div><span class="muted">수입 − 지출</span><b class="num">${sgn(tot.inc - tot.out)}</b></div><div><span class="muted">${{ day: '일', week: '주', month: '월', year: '연' }[view.unit]} 평균 지출</span><b class="num">${won(tot.out / nonzero)}</b></div></div></div>
      <div class="card scrollx"><table class="t"><thead><tr><th>${{ day: '일', week: '주 시작', month: '월', year: '연도' }[view.unit]}</th><th>수입</th><th>지출</th><th>차액</th></tr></thead><tbody>${ser.filter(d => d.inc || d.out).reverse().map(d => `<tr><td>${esc(d.label)}</td><td class="num inc">${won(d.inc)}</td><td class="num">${won(d.out)}</td><td class="num">${sgn(d.inc - d.out)}</td></tr>`).join('') || '<tr><td colspan="4" class="muted" style="text-align:center">기록 없음</td></tr>'}</tbody></table></div>
    </div><div class="col">
      <div class="card"><b>항목별 지출</b><div style="display:flex;gap:16px;align-items:center;margin-top:8px">${donut(cats.slice(0, 8).map(c => ({ v: c.v, c: catColor(c.cat) })), 110, 16)}<div class="legend">${cats.slice(0, 6).map(c => `<div class="row"><span><i style="background:${catColor(c.cat)}"></i>${esc(c.cat)}</span><b class="num">${tot.out ? Math.round(c.v / tot.out * 100) : 0}%</b></div>`).join('') || '<span class="muted">지출 없음</span>'}</div></div>
        <div style="margin-top:10px">${cats.map(c => `<div class="hbar"><span>${esc(c.cat)}</span><span class="meter"><i style="width:${c.v / cmax * 100}%;background:${catColor(c.cat)}"></i></span><span class="num">${won(c.v)}</span></div>`).join('')}</div></div>
      <div class="card"><b>항목별 수입</b>${icats.map(c => `<div class="row" style="padding:6px 0;border-bottom:1px solid var(--line)"><span>${esc(c.cat)}</span><b class="num inc">${won(c.v)}</b></div>`).join('') || '<div class="empty">수입 없음</div>'}<small class="muted">배당금은 투자수익으로 따로 집계돼요.</small></div>
    </div></div>`;
  }

  // ---------- 페이지: 예산 ----------
  function pageBudget() {
    const bs = C.budgetStatus(S, view.ym); const [f, t] = C.monthRange(view.ym); const cats = C.byCategory(S, f, t, 'out');
    const override = S.budgets.months[view.ym];
    return `${monthNav()}<div class="cols"><div class="col">
      <div class="card"><div class="row"><b>월 예산</b><span class="num muted">${won(bs.spent)} / ${won(bs.total)}</span></div>
        <div class="meter ${bs.rate > 1 ? 'over' : ''}" style="margin:10px 0 6px"><i style="width:${Math.min(100, bs.rate * 100)}%"></i></div>
        <div class="row"><small class="muted">${bs.total ? Math.round(bs.rate * 100) + '% 사용' : '예산을 정해 주세요'}</small><small class="${bs.remain < 0 ? 'up' : 'muted'}">${bs.total ? (bs.remain >= 0 ? '남은 예산 ' + won(bs.remain) + '원' : won(-bs.remain) + '원 초과') : ''}</small></div></div>
      <div class="card stack">
        <label class="f"><span>기본 월 예산 (매달 적용)</span><input class="in-f num" inputmode="numeric" id="b-total" value="${S.budgets.total ? won(S.budgets.total) : ''}" oninput="A.fmt(this)" placeholder="0"></label>
        <label class="f"><span>${+view.ym.slice(5)}월만 다르게 (비우면 기본 예산)</span><input class="in-f num" inputmode="numeric" id="b-month" value="${override != null ? won(override) : ''}" oninput="A.fmt(this)" placeholder="기본 예산 사용"></label>
        <div class="check"><span>예산 80%·100% 도달 알림</span><label class="switch"><input type="checkbox" id="b-alert" ${S.settings.budgetAlert ? 'checked' : ''}><span></span></label></div>
        <button class="btn primary" onclick="A.saveBudget()">저장</button></div>
    </div><div class="col">
      <div class="sec-title"><span>항목별 예산</span></div>
      <div class="card stack">${S.cats.out.map((c, i) => { const lim = S.budgets.cats[c] || 0; const used = (cats.find(x => x.cat === c) || {}).v || 0; const r = lim ? used / lim : 0; return `<div><div class="row"><span>${esc(c)}</span><span class="num muted" style="font-size:13px">${won(used)} / <input class="in-f num" style="width:110px;padding:5px 8px;font-size:14px;display:inline-block;text-align:right" inputmode="numeric" id="bc-${i}" value="${lim ? won(lim) : ''}" placeholder="미설정" oninput="A.fmt(this)"></span></div>${lim ? `<div class="meter ${r > 1 ? 'over' : ''}" style="margin-top:6px"><i style="width:${Math.min(100, r * 100)}%;background:${r > 1 ? '' : catColor(c)}"></i></div>` : ''}</div>`; }).join('')}
        <button class="btn primary" onclick="A.saveBudget()">항목 예산 저장</button></div>
    </div></div>`;
  }

  // ---------- 페이지: 고정지출 ----------
  const cycleName = f => f.cycle === 'weekly' ? '매주' : f.cycle === 'yearly' ? `매년 ${f.month || ''}월 ${f.day}일` : `매월 ${f.day}일`;
  function pageFixed() {
    const up = C.upcomingFixed(S, today(), 31);
    const monthly = S.fixed.filter(f => !f.paused && f.type !== 'in').reduce((a, f) => a + (f.cycle === 'weekly' ? f.amount * 52 / 12 : f.cycle === 'yearly' ? f.amount / 12 : f.amount), 0);
    return `<div class="cols"><div class="col">
      <div class="card center"><span class="sticker">한 달 고정지출 (환산)</span><div class="big num">${won(monthly)}원</div><small class="muted">등록일이 되면 거래내역에 자동으로 기록돼요</small></div>
      <button class="btn primary block" onclick="A.editFixed()">+ 고정지출 추가</button>
      <div class="card tight">${S.fixed.length ? S.fixed.map(f => `<button class="tx" onclick="A.editFixed('${f.id}')"><div class="ic" style="background:${catColor(f.cat)}">${esc((f.cat || '고')[0])}</div><div class="t"><b>${esc(f.name)}${f.paused ? '<span class="tag">일시정지</span>' : ''}</b><small>${cycleName(f)} · ${esc(accName(f.acct))}${f.type === 'transfer' ? ' → ' + esc(accName(f.toAcct)) : ''}</small></div><div class="a num">${f.type === 'in' ? '+' : '−'}${won(f.amount)}</div></button>`).join('') : '<div class="empty">보험료·통신비·구독료 등을 등록해 보세요</div>'}</div>
    </div><div class="col">
      <div class="sec-title"><span>앞으로 31일 예정</span></div>
      <div class="card tight">${up.length ? up.map(u => `<div class="tx"><div class="t"><b>${esc(u.name)}</b><small>${dLabel(u.date)}</small></div><div class="a num">${won(u.amount)}</div></div>`).join('') : '<div class="empty">예정 없음</div>'}</div>
    </div></div>`;
  }

  // ---------- 페이지: 자산 ----------
  function pageAssets() {
    const nw = C.netWorth(S); const kinds = {};
    nw.rows.filter(r => !r.liability).forEach(r => { const k = C.ACCOUNT_KINDS[r.kind].name; kinds[k] = (kinds[k] || 0) + r.v; });
    if (nw.stockEval) kinds['주식 평가액'] = nw.stockEval;
    const items = Object.entries(kinds).map(([k, v]) => ({ k, v, c: catColor(k) }));
    const hist = Object.entries(S.snapshots).sort((a, b) => a[0].localeCompare(b[0]));
    return `<div class="cols"><div class="col">
      <div class="card center"><span class="sticker">순자산 = 총자산 − 총부채</span><div class="big num">${won(nw.net)}원</div><small class="muted">총자산 <b class="num">${won(nw.assets)}</b> · 총부채 <b class="num">${won(nw.debts)}</b></small></div>
      <div class="card"><b>자산 종류별 비중</b><div style="display:flex;gap:16px;align-items:center;margin-top:8px">${donut(items, 110, 16)}<div class="legend">${items.map(i => `<div class="row"><span><i style="background:${i.c}"></i>${esc(i.k)}</span><b class="num">${nw.assets > 0 ? Math.round(Math.max(0, i.v) / nw.assets * 100) : 0}%</b></div>`).join('') || '<span class="muted">계좌를 추가해 주세요</span>'}</div></div></div>
      <div class="card"><b>순자산 변화</b>${lineChart([...hist.map(h => h[1].net), nw.net].slice(-12), [...hist.map(h => +h[0].slice(5) + '월'), '현재'].slice(-12), 'var(--accent)', v => man(v))}</div>
    </div><div class="col">
      <div class="sec-title"><span>자산 계좌</span><button class="link" onclick="A.editAcct('','bank')">+ 계좌 추가</button></div>
      <div class="card tight">${nw.rows.filter(r => !r.liability).map(r => `<button class="tx" onclick="A.editAcct('${r.id}')"><div class="ic" style="background:${catColor(C.ACCOUNT_KINDS[r.kind].name)}">${esc(C.ACCOUNT_KINDS[r.kind].name[0])}</div><div class="t"><b>${esc(r.name)}</b><small>${C.ACCOUNT_KINDS[r.kind].name}${r.kind === 'broker' ? ' · 예수금만 (주식 평가액 별도)' : ''}</small></div><div class="a num">${won(r.v)}</div></button>`).join('')}
        ${nw.stockEval ? `<button class="tx" onclick="A.go('invest')"><div class="ic" style="background:${catColor('주식 평가액')}">주</div><div class="t"><b>주식 평가액</b><small>보유종목 현재가 기준</small></div><div class="a num">${won(nw.stockEval)}</div></button>` : ''}</div>
      <button class="btn" onclick="A.sheetImport()">지역화폐·카드 앱 내역 가져오기</button>
      <div class="btns"><button class="btn" onclick="A.newTransfer()">계좌 간 이체</button><button class="btn" onclick="A.go('debts')">부채 보기</button></div>
    </div></div>`;
  }
  function pageDebts() {
    const nw = C.netWorth(S); const L = nw.rows.filter(r => r.liability);
    return `<div class="cols"><div class="col">
      <div class="card center"><span class="sticker">총부채</span><div class="big num">${won(nw.debts)}원</div><small class="muted">카드 미결제 금액 + 대출 잔액</small></div>
      <div class="btns"><button class="btn" onclick="A.debtAction('loanIn')">대출 실행</button><button class="btn" onclick="A.debtAction('repay')">대출 상환</button><button class="btn" onclick="A.debtAction('cardPay')">카드대금 납부</button></div>
      <small class="muted" style="padding:0 4px">대출 실행은 자산과 부채가 같이 늘고, 상환은 원금(부채 감소)과 이자(지출)로 나눠 기록돼요. 카드대금 납부는 지출로 다시 세지 않아요.</small>
    </div><div class="col">
      <div class="sec-title"><span>부채 계좌</span><button class="link" onclick="A.editAcct('','loan')">+ 추가</button></div>
      <div class="card tight">${L.length ? L.map(r => `<button class="tx" onclick="A.editAcct('${r.id}')"><div class="ic" style="background:${r.kind === 'card' ? '#3f7fbf' : '#b0533d'}">${esc(C.ACCOUNT_KINDS[r.kind].name[0])}</div><div class="t"><b>${esc(r.name)}</b><small>${C.ACCOUNT_KINDS[r.kind].name}${r.kind === 'card' ? ' · 결제일 ' + (r.payDay || 14) + '일' : r.rate ? ' · 연 ' + r.rate + '%' : ''}</small></div><div class="a num">${won(r.v)}</div></button>`).join('') : '<div class="empty">부채가 없어요</div>'}</div>
    </div></div>`;
  }

  // ---------- 페이지: 카드 결제 예정 ----------
  function pageCards() {
    const cards = S.accounts.filter(a => a.kind === 'card');
    const bills = cards.map(a => ({ a, b: C.cardBill(S, a, today()) }));
    const total = bills.reduce((x, y) => x + y.b.amount, 0);
    return `<div class="cols"><div class="col">
      <div class="card center"><span class="sticker">다가오는 카드 결제 합계</span><div class="big num">${won(total)}원</div><small class="muted">이용기간 사용액 − 취소 금액 기준 예상치</small></div>
      <button class="btn primary block" onclick="A.editAcct('','card')">+ 카드 등록</button>
      <small class="muted" style="padding:0 4px">카드마다 '문자에서 이번 달 내역 불러오기'로 이미 받은 결제 문자를 한 번에 등록할 수 있어요.</small>
    </div><div class="col">
      ${bills.map(({ a, b }) => `<div class="card"><div class="row"><b>${esc(a.name)}</b><button class="link" onclick="A.editAcct('${a.id}')">설정 ›</button></div>
        <small class="muted">${issuerOf(a) ? esc((ISSUERS.find(x => x[0] === issuerOf(a)) || [0, issuerOf(a)])[1]) + (a.last4 ? ' · 끝 ' + esc(a.last4) : '') : '카드사 미지정'}</small>
        <div class="kv" style="margin-top:6px"><div><span class="muted">결제일</span><b>${dLabel(b.payDate)}</b></div><div><span class="muted">예상 청구금액</span><b class="num">${won(b.amount)}원</b></div>
        <div><span class="muted">이용기간</span><b style="font-size:13px">${b.from.slice(5).replace('-', '/')} ~ ${b.to.slice(5).replace('-', '/')}</b></div><div><span class="muted">현재 미결제 잔액</span><b class="num">${won(b.outstanding)}</b></div></div>
        <div class="btns" style="margin-top:10px"><button class="btn small" onclick="A.smsImport('${a.id}')">문자에서 이번 달 내역</button><button class="btn small" onclick="A.sheetImport('${a.id}')">파일·캡처로 가져오기</button></div>
        <details style="margin-top:8px"><summary class="muted" style="font-size:13px">이용 내역 ${b.items.length}건</summary>${txList(sortTx(b.items))}</details></div>`).join('') || '<div class="empty">등록된 카드가 없어요. 카드 결제 문자가 오면 자동으로 추가돼요.</div>'}
    </div></div>`;
  }

  // ---------- 페이지: 투자 ----------
  function investMonthly() {
    const snaps = Object.entries(S.snapshots).sort((a, b) => a[0].localeCompare(b[0]));
    const inv = C.investSummary(S); const curYm = C.monthOf(today());
    const rows = snaps.filter(([k]) => k !== curYm).map(([k, v]) => ({ k, invest: v.invest, principal: v.principal }));
    rows.push({ k: curYm, invest: inv.total, principal: inv.principal });
    return rows.map((r, i) => {
      const prev = rows[i - 1]; const profit = r.invest - r.principal;
      const mProfit = prev ? profit - (prev.invest - prev.principal) : null;
      const base = prev ? prev.invest : r.principal;
      return { ...r, profit, rate: r.principal > 0 ? profit / r.principal : 0, mProfit, mRate: mProfit != null && base > 0 ? mProfit / base : null };
    });
  }
  function pageInvest() {
    const inv = C.investSummary(S); const brokers = C.investByBroker(S); const curYm = C.monthOf(today());
    const months = investMonthly(); const cur = months[months.length - 1];
    const goal = S.goals[curYm]; const ach = goal && cur.mRate != null ? cur.mRate / (goal / 100) : null;
    const realM = C.realizedBy(S, 'month'), realY = C.realizedBy(S, 'year');
    const divM = {}; C.dividendsBy(S, 'month').forEach(d => divM[d.k] = d.v); const divY = {}; C.dividendsBy(S, 'year').forEach(d => divY[d.k] = d.v);
    const yrs = [...new Set([...Object.keys(realY), ...Object.keys(divY), curYm.slice(0, 4)])].sort().reverse();
    return `<div class="cols"><div class="col">
      <div class="card"><small class="muted">총 투자자산 (평가금액 + 예수금)</small><div class="row" style="align-items:baseline"><span class="big num" style="font-size:28px">${won(inv.total)}원</span><b class="num ${pc(inv.rate)}">${pct(inv.rate, 2)}</b></div>
        <div class="kv" style="margin-top:8px"><div><span class="muted">투자원금</span><b class="num">${won(inv.principal)}</b></div><div><span class="muted">예수금</span><b class="num">${won(inv.cash)}</b></div>
        <div><span class="muted">평가손익</span><b class="num ${pc(inv.evalPL)}">${sgn(inv.evalPL)}</b></div><div><span class="muted">실현손익(누적)</span><b class="num ${pc(inv.realizedPL)}">${sgn(inv.realizedPL)}</b></div>
        <div><span class="muted">배당금(세후 누적)</span><b class="num ${pc(inv.divNet)}">${sgn(inv.divNet)}</b></div><div><span class="muted">총 수익금</span><b class="num ${pc(inv.profit)}">${sgn(inv.profit)}</b></div></div>
        <small class="muted" style="display:block;margin-top:8px">평가손익은 현금 수입에 넣지 않아요. 매도대금도 수입으로 중복 집계하지 않아요.</small></div>
      <div class="card"><div class="row"><b>${+curYm.slice(5)}월 목표 수익률</b><button class="link" onclick="A.setGoal()">${goal != null ? goal + '% 수정' : '목표 정하기'}</button></div>
        ${goal != null ? `<div class="meter" style="margin:8px 0 4px"><i style="width:${Math.max(0, Math.min(100, (ach || 0) * 100))}%"></i></div><small class="muted">이번 달 수익률 ${cur.mRate != null ? pct(cur.mRate, 2) : '— (지난달 기록 필요)'} · 달성률 ${ach != null ? Math.round(ach * 100) + '%' : '—'}</small>` : '<small class="muted">목표를 정하면 달성률을 보여드려요</small>'}</div>
      <div class="card"><b>누적 수익률 추이</b>${lineChart(months.map(m => m.rate).slice(-12), months.map(m => +m.k.slice(5) + '월').slice(-12))}</div>
      <div class="card"><b>투자자산 변화</b>${lineChart(months.map(m => m.invest).slice(-12), months.map(m => +m.k.slice(5) + '월').slice(-12), 'var(--accent)', v => man(v))}</div>
      <div class="card scrollx"><b>월별·연도별 투자 성과</b><table class="t" style="margin-top:6px"><thead><tr><th>기간</th><th>실현손익</th><th>배당</th><th>월 수익률</th></tr></thead><tbody>
        ${months.slice(-12).reverse().map(m => `<tr><td>${m.k}</td><td class="num ${pc(realM[m.k] || 0)}">${sgn(realM[m.k] || 0)}</td><td class="num">${won(divM[m.k] || 0)}</td><td class="num ${pc(m.mRate || 0)}">${m.mRate != null ? pct(m.mRate, 2) : '—'}</td></tr>`).join('')}
        ${yrs.map(y => `<tr><td><b>${y}년</b></td><td class="num ${pc(realY[y] || 0)}"><b>${sgn(realY[y] || 0)}</b></td><td class="num"><b>${won(divY[y] || 0)}</b></td><td></td></tr>`).join('')}</tbody></table>
        <small class="muted">월 수익률은 매월 기록되는 투자자산 기록(앱을 연 달)을 기준으로 계산해요.</small></div>
    </div><div class="col">
      <div class="btns"><button class="btn primary" onclick="A.editTrade('','buy')">매수 기록</button><button class="btn" onclick="A.editTrade('','sell')">매도 기록</button></div>
      <div class="btns"><button class="btn" onclick="A.brokerTransfer()">증권계좌 입출금</button><button class="btn" onclick="A.sheetKiwoom()">키움 조회</button></div>
      <div class="sec-title"><span>보유종목 ${inv.holdings.length}</span><small class="muted">탭하면 현재가 수정</small></div>
      <div class="card tight">${inv.holdings.length ? inv.holdings.sort((a, b) => b.ev - a.ev).map(h => `<button class="hold" onclick="A.sheetStock('${esc(h.key)}')"><div><b>${esc(h.name)}</b> <small>${esc(h.code)}</small><br><small>${won(h.qty)}주 · 평균 ${won(h.avg)} · 현재 ${won(h.price)}${h.priced ? '' : ' (현재가 미입력)'}</small></div><div style="text-align:right"><b class="num">${won(h.ev)}</b><br><small class="num ${pc(h.pl)}">${sgn(h.pl)} (${pct(h.rate)})</small></div></button>`).join('') : '<div class="empty">매수 기록을 추가하면 보유종목이 계산돼요</div>'}</div>
      ${brokers.length ? `<div class="sec-title"><span>증권사별 투자자산</span></div><div class="card tight">${brokers.map(b => `<div class="tx"><div class="t"><b>${esc(b.name)}</b><small>예수금 ${won(b.cash)} · 평가 ${won(b.ev)}</small></div><div class="a num">${won(b.total)}</div></div>`).join('')}</div>` : `<div class="card"><small class="muted">자산 화면에서 '증권계좌'를 추가하면 예수금과 증권사별 자산을 관리할 수 있어요.</small> <button class="btn small" onclick="A.editAcct('','broker')">증권계좌 추가</button></div>`}
      <div class="sec-title"><span>최근 매매</span></div>
      <div class="card tight">${S.trades.slice().sort((a, b) => b.date.localeCompare(a.date)).slice(0, 20).map(t => `<button class="tx" onclick="A.editTrade('${t.id}')"><div class="ic" style="background:${t.side === 'buy' ? 'var(--up)' : 'var(--down)'}">${t.side === 'buy' ? '매' : '도'}</div><div class="t"><b>${esc(t.name)}</b><small>${t.opening ? '기초 보유' : t.date} · ${won(t.qty)}주 × ${won(t.price)}${t.fee || t.tax ? ' · 비용 ' + won((t.fee || 0) + (t.tax || 0)) : ''}</small></div><div class="a num">${won(t.qty * t.price)}</div></button>`).join('') || '<div class="empty">매매 기록이 없어요</div>'}</div>
    </div></div>`;
  }
  function pageDividend() {
    const list = C.dividendsBy(S, view.divUnit); const total = S.dividends.reduce((a, d) => a + d.amount - (d.tax || 0), 0);
    const thisY = C.dividendsBy(S, 'year').find(d => d.k === today().slice(0, 4));
    return `<div class="cols"><div class="col">
      <div class="card center"><span class="sticker">배당금 (세후)</span><div class="big num">${won(total)}원</div><small class="muted">올해 ${won(thisY ? thisY.v : 0)}원 · 투자수익으로 집계</small></div>
      <button class="btn primary block" onclick="A.editDiv()">+ 배당금 기록</button>
      <div class="seg">${[['stock', '종목별'], ['month', '월별'], ['year', '연도별']].map(([k, l]) => `<button class="${view.divUnit === k ? 'on' : ''}" onclick="A.divUnit('${k}')">${l}</button>`).join('')}</div>
      <div class="card tight">${list.map(d => `<div class="row" style="padding:10px 0;border-bottom:1px solid var(--line)"><span>${esc(d.k)}</span><b class="num">${won(d.v)}</b></div>`).join('') || '<div class="empty">배당 기록이 없어요</div>'}</div>
    </div><div class="col">
      <div class="sec-title"><span>배당 내역</span></div>
      <div class="card tight">${S.dividends.slice().sort((a, b) => b.date.localeCompare(a.date)).map(d => `<button class="tx" onclick="A.editDiv('${d.id}')"><div class="ic" style="background:#2d8a5a">배</div><div class="t"><b>${esc(d.name)}</b><small>${d.date} · ${esc(accName(d.acct))}${d.tax ? ' · 세금 ' + won(d.tax) : ''}</small></div><div class="a num inc">+${won(d.amount - (d.tax || 0))}</div></button>`).join('') || '<div class="empty">기록 없음</div>'}</div>
    </div></div>`;
  }

  // ---------- 페이지: 설정 ----------
  function pageSettings() {
    const ps = permStatus(); const st = S.settings;
    const sw = (id, on, act) => `<label class="switch"><input type="checkbox" id="${id}" ${on ? 'checked' : ''} onchange="${act}"><span></span></label>`;
    return `<div class="cols"><div class="col">
      <div class="sec-title"><span>화면</span></div>
      <div class="card stack">
        <button class="check" style="background:none;border-left:0;border-right:0;border-top:0;width:100%;text-align:left" onclick="A.sheetMenus()"><span>메뉴 표시·순서, 하단 메뉴, 홈 구성</span>${icon('chevR', 18)}</button>
        <div><span class="muted" style="font-size:13px">테마</span><div class="seg" style="margin-top:6px">${[['system', '시스템'], ['light', '라이트'], ['dark', '다크']].map(([k, l]) => `<button class="${st.theme === k ? 'on' : ''}" onclick="A.theme('${k}')">${l}</button>`).join('')}</div></div>
      </div>
      <div class="sec-title"><span>바탕화면 바로가기 이름</span></div>
      <div class="card stack"><div class="row" style="gap:6px"><input class="in-f" id="sc-name" maxlength="10" value="${esc(st.shortcutName)}" placeholder="예: 하늘"><b class="hd" style="flex:0 0 auto">가계부</b></div>
        <button class="btn" onclick="A.shortcut()">바로가기 만들기</button>
        <small class="muted">홈 화면에 '○○가계부' 바로가기를 추가해요. 앱 안의 제목, 아이콘, 데이터는 바뀌지 않아요. 설치된 앱 이름 자체는 Android 제약으로 바꿀 수 없어요.</small></div>
      <div class="sec-title"><span>보안</span></div>
      <div class="card stack">
        <div class="check"><span>비밀번호 잠금 ${st.lock.pinHash ? '<span class="tag">사용 중</span>' : ''}</span><button class="btn small" onclick="A.setPin()">${st.lock.pinHash ? '변경·해제' : '설정'}</button></div>
        <div class="check"><span>지문으로 잠금 해제${ps.bio === false ? ' <small class="muted">(이 기기 미지원)</small>' : ''}</span>${sw('s-bio', st.lock.bio, 'A.toggleBio(this.checked)')}</div>
      </div>
    </div><div class="col">
      <div class="sec-title"><span>자동 기록</span></div>
      <div class="card stack">
        <div class="check"><span>카드 결제 문자 인식 <small class="muted">${ps.sms == null ? '' : ps.sms ? '· 권한 허용됨' : '· 권한 필요'}</small></span>${sw('s-sms', st.autoRecord.sms, 'A.toggleAuto(\'sms\',this.checked)')}</div>
        <div class="check"><span>카드·은행 앱 알림 인식 <small class="muted">${ps.noti == null ? '' : ps.noti ? '· 접근 허용됨' : '· 접근 허용 필요'}</small></span>${sw('s-noti', st.autoRecord.noti, 'A.toggleAuto(\'noti\',this.checked)')}</div>
        <div class="check"><span>복사한 결제 문자 감지 <small class="muted">· 채팅+ 문자용</small></span>${sw('s-clip', st.autoRecord.clip, 'A.toggleClip(this.checked)')}</div>
        <small class="muted">메시지 앱에서 카드 결제 문자를 '복사'하고 가계부를 열면 등록할지 물어봐요. 결제 문자가 아닌 복사 내용은 무시하고 저장하지 않아요.</small>
        <button class="btn small primary" onclick="A.sheetCheck()">자동 기록 점검 (안 될 때 원인 보기)</button>
        <button class="btn small" onclick="A.sheetImport()">다른 앱 내역 가져오기 (내보내기 파일·캡처)</button>
        <div class="btns"><button class="btn small" onclick="A.sheetAuto()">문자 붙여넣기·인식 기록</button><button class="btn small" onclick="A.sheetReview()">분류 확인</button></div>
      </div>
      <div class="sec-title"><span>분류</span></div>
      <div class="card stack"><div class="btns"><button class="btn small" onclick="A.sheetCats('out')">지출 항목</button><button class="btn small" onclick="A.sheetCats('in')">수입 항목</button><button class="btn small" onclick="A.sheetRules()">자동 분류 규칙 ${Object.keys(S.rules).length}</button></div></div>
      <div class="sec-title"><span>증권 연동</span></div>
      <div class="card"><button class="btn small" onclick="A.sheetKiwoom()">키움증권 조회 연동 설정</button></div>
      <div class="sec-title"><span>백업</span></div>
      <div class="card stack"><div class="btns"><button class="btn" onclick="A.backup()">백업 파일 저장</button><button class="btn" onclick="A.restore()">백업 복원</button></div><button class="btn" onclick="A.excel()">엑셀(.xlsx)로 내보내기</button>
        <small class="muted">데이터는 이 휴대폰 안에만 저장돼요. 휴대폰을 바꾸기 전에 백업 파일을 저장해 두세요.</small></div>
      <div class="card"><small class="muted">가계부 v${APP_VERSION} · 거래 ${S.tx.length}건 · 계좌 ${S.accounts.length}개</small></div>
    </div></div>`;
  }
  const APP_VERSION = '1.2.9';

  // ---------- 렌더 ----------
  const PAGES = { home: pageHome, calendar: pageCalendar, list: pageList, stats: pageStats, budget: pageBudget, fixed: pageFixed, assets: pageAssets, debts: pageDebts, invest: pageInvest, dividend: pageDividend, cards: pageCards, settings: pageSettings };
  function render() {
    applyTheme();
    if (!PAGES[view.page] || (!menuVisible(view.page))) view.page = 'home';
    const title = view.page === 'home' ? (S.settings.shortcutName ? '' : '') + '가계부' : menuName(view.page);
    const bottom = ['home', ...S.settings.bottom.filter(id => id !== 'home' && menuVisible(id))].slice(0, 4);
    const navBtn = id => `<button class="${view.page === id ? 'on' : ''}" onclick="A.go('${id}')">${icon(id)}<span>${menuName(id)}</span></button>`;
    const navHtml = bottom.slice(0, 2).map(navBtn).join('') + `<button class="plus" onclick="A.newTx()" aria-label="빠른 추가">${icon('plus')}<span>추가</span></button>` + bottom.slice(2).map(navBtn).join('') + (bottom.length < 4 ? `<button onclick="A.sheetAll()">${icon('grid')}<span>전체</span></button>` : '');
    $('app').innerHTML = `<header class="top">${view.page !== 'home' ? `<button class="iconbtn" onclick="A.back()" aria-label="뒤로">${icon('chev')}</button>` : ''}<h1>${esc(title)}</h1><button class="iconbtn" onclick="A.sheetAll()" aria-label="전체 메뉴">${icon('grid')}</button><button class="iconbtn" onclick="A.go('settings')" aria-label="설정">${icon('settings')}</button></header><main>${PAGES[view.page]()}</main><nav class="nav"><div class="in">${navHtml}</div></nav>`;
  }
  function applyTheme() {
    const t = S.settings.theme; const dark = t === 'dark' || (t === 'system' && window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches);
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
    nativeSync('setDark', dark);
  }

  // ---------- 시트 ----------
  // 이미 열린 시트의 내용만 바꿈 (스크롤 위치 유지, 다시 그려도 화면이 튀지 않게)
  function resheet(title, body) {
    const sh = document.querySelector('#layer .sheet'); if (!sh) return sheet(title, body);
    const y = sh.scrollTop; sh.setAttribute('aria-label', title); sh.innerHTML = `<div class="grip"></div><h2>${esc(title)}</h2>${body}`; sh.scrollTop = y;
  }
  function sheet(title, body) { $('layer').innerHTML = `<div class="sheet-bg" onclick="if(event.target===this)A.closeSheet()"><div class="sheet" role="dialog" aria-label="${esc(title)}"><div class="grip"></div><h2>${esc(title)}</h2>${body}</div></div>`; }
  function closeSheet() { $('layer').innerHTML = ''; if (A._clipWait) { const w = A._clipWait; A._clipWait = null; setTimeout(() => window.App.onClip(w), 300); } }
  function toast(msg, ms = 2200) { const d = document.createElement('div'); d.className = 'toast'; d.textContent = msg; document.body.appendChild(d); setTimeout(() => d.remove(), ms); }
  // 확인 대화상자 (WebView의 confirm 대신 화면 안에서 처리)
  function ask(msg, okLabel, onOk, danger) {
    const id = 'ask' + (++cbSeq); window[id] = () => { delete window[id]; closeSheet(); onOk(); };
    sheet('확인', `<p style="margin:0 0 16px">${esc(msg)}</p><div class="btns"><button class="btn" onclick="A.closeSheet()">취소</button><button class="btn ${danger ? 'danger' : 'primary'}" onclick="${id}()">${esc(okLabel)}</button></div>`);
  }
  const val = id => { const e = $(id); return e ? e.value : ''; };
  const checked = id => { const e = $(id); return !!(e && e.checked); };
  const acctOptions = (sel, filter) => S.accounts.filter(filter || (() => true)).map(a => `<option value="${a.id}" ${a.id === sel ? 'selected' : ''}>${esc(a.name)} (${C.ACCOUNT_KINDS[a.kind].name})</option>`).join('');

  // 거래 입력·수정
  let txDraft = null;
  function txSheet(t) {
    txDraft = t;
    const type = t.type; const cats = type === 'in' ? S.cats.in : S.cats.out;
    const isNew = !S.tx.some(x => x.id === t.id);
    sheet(isNew ? '거래 입력' : '거래 수정', `<div class="stack">
      ${isNew ? `<button class="btn small" onclick="A.captureAdd()">캡처로 입력 (결제 문자·이용내역 화면)</button>` : ''}
      <div class="seg">${[['out', '지출'], ['in', '수입'], ['transfer', '이체']].map(([k, l]) => `<button class="${type === k ? 'on' : ''}" onclick="A.txType('${k}')">${l}</button>`).join('')}</div>
      <input class="in-f amt num" id="t-amt" inputmode="numeric" placeholder="0원" value="${t.amount ? won(t.amount) : ''}" oninput="A.fmt(this)" aria-label="금액">
      <div class="fgrid"><label class="f"><span>날짜</span><input class="in-f" type="date" id="t-date" value="${t.date}"></label><label class="f"><span>시간 (선택)</span><input class="in-f" type="time" id="t-time" value="${t.time || ''}"></label></div>
      ${type === 'transfer' ? `<div class="fgrid"><label class="f"><span>보내는 계좌</span><select class="in-f" id="t-acct">${acctOptions(t.acct)}</select></label><label class="f"><span>받는 계좌</span><select class="in-f" id="t-to">${acctOptions(t.toAcct)}</select></label></div>
        <small class="muted">이체·증권계좌 입출금·카드대금 납부는 수입·지출이 아닌 자산 이동으로 기록돼요.</small>` : `
      <label class="f"><span>상호명 / 내용</span><input class="in-f" id="t-merchant" value="${esc(t.merchant)}" placeholder="예: 스타벅스" oninput="A.suggestCat(this.value)" autocomplete="off"></label>
      <div><span class="muted" style="font-size:13px">항목 <small id="t-hint"></small></span><div class="wrap" style="margin-top:6px" id="t-cats">${cats.map((c, i) => `<button class="chip ${c === t.cat ? 'on' : ''}" data-cat="${esc(c)}" onclick="A.pickCat(${i})">${esc(c)}</button>`).join('')}</div></div>
      <label class="f"><span>${type === 'in' ? '입금 계좌' : '결제 수단'}</span><select class="in-f" id="t-acct">${acctOptions(t.acct)}</select></label>`}
      <label class="f"><span>메모</span><input class="in-f" id="t-memo" value="${esc(t.memo)}"></label>
      ${t.auto ? `<small class="muted">${t.src === 'sms' ? '결제 문자' : '앱 알림'}로 자동 기록된 거래예요.</small>` : ''}
      ${t.cancelled ? `<small class="exp">취소 처리된 결제예요. 합계에서 빠져요.</small>` : ''}
      <button class="btn primary block" onclick="A.saveTx()">저장</button>
      ${isNew ? '' : `<div class="btns">${t.type === 'out' && !t.isCancel ? `<button class="btn" onclick="A.toggleCancel()">${t.cancelled ? '취소 처리 해제' : '결제 취소 처리'}</button>` : ''}<button class="btn danger" onclick="A.delTx()">삭제</button></div>`}
    </div>`);
    if (type !== 'transfer' && !t.cat) A.suggestCat(t.merchant || '');
  }
  function readTxForm() {
    const t = txDraft; t.amount = num(val('t-amt')); t.date = val('t-date') || today(); t.time = val('t-time');
    t.memo = val('t-memo').trim(); t.acct = val('t-acct');
    if (t.type === 'transfer') { t.toAcct = val('t-to'); t.cat = '이체'; t.merchant = t.merchant || ''; }
    else { t.merchant = val('t-merchant').trim(); }
    return t;
  }

  // ---------- 동작 ----------
  const A = window.A = {
    go, closeSheet, render,
    back() { if ($('layer').innerHTML) { closeSheet(); return true; } if (view.page !== 'home') { view.page = view.history.pop() || 'home'; render(); return true; } return false; },
    month(d) { view.ym = C.addMonths(view.ym, d); if (view.page === 'calendar' || view.page === 'home') view.day = view.ym === C.monthOf(today()) ? today() : view.ym + '-01'; render(); },
    pickDay(d, stay) { view.day = d; view.ym = C.monthOf(d); render(); },
    fmt(el) { const raw = el.value.replace(/[^\d]/g, ''); el.value = raw ? Number(raw).toLocaleString('ko-KR') : ''; },
    newTx(date, type) {
      const last = S.tx.slice(-1)[0];
      txSheet({ id: C.uid(), date: date || (view.page === 'calendar' || view.page === 'home' ? view.day : today()), type: type || 'out', amount: 0, cat: '', merchant: '', acct: (last && last.type === 'out' && last.acct) || 'cash', toAcct: '', memo: '', src: 'manual' });
      setTimeout(() => { const e = $('t-amt'); if (e) e.focus(); }, 50);
    },
    editTx(id) { const t = S.tx.find(x => x.id === id); if (t) txSheet({ ...t }); },
    txType(k) { readTxForm(); txDraft.type = k; if (k !== 'transfer') { const list = k === 'in' ? S.cats.in : S.cats.out; if (!list.includes(txDraft.cat)) txDraft.cat = ''; } if (k === 'transfer' && !txDraft.toAcct) txDraft.toAcct = (S.accounts.find(a => a.id !== txDraft.acct) || {}).id || ''; txSheet(txDraft); },
    pickCat(i) { const list = txDraft.type === 'in' ? S.cats.in : S.cats.out; txDraft.cat = list[i]; document.querySelectorAll('#t-cats .chip').forEach((b, j) => b.classList.toggle('on', j === i)); const h = $('t-hint'); if (h) h.textContent = ''; },
    suggestCat(m) {
      const g = C.guessCategory(S, m); const h = $('t-hint'); if (!h) return;
      const list = txDraft.type === 'in' ? S.cats.in : S.cats.out;
      if (g && list.includes(g) && !txDraft.catTouched) { txDraft.cat = g; document.querySelectorAll('#t-cats .chip').forEach(b => b.classList.toggle('on', b.dataset.cat === g)); h.textContent = '· 이전 기록으로 자동 선택'; }
      else h.textContent = '';
    },
    saveTx() {
      const t = readTxForm();
      if (!(t.amount > 0)) return toast('금액을 입력해 주세요');
      if (t.type === 'transfer') { if (!t.acct || !t.toAcct || t.acct === t.toAcct) return toast('보내는 계좌와 받는 계좌를 다르게 골라 주세요'); }
      else { if (!t.cat) return toast('항목을 골라 주세요'); if (!acc(t.acct)) return toast('결제 수단을 골라 주세요'); }
      delete t.catTouched; t.review = false;
      const i = S.tx.findIndex(x => x.id === t.id); if (i >= 0) S.tx[i] = t; else S.tx.push(t);
      if (t.type !== 'transfer' && t.merchant) C.learn(S, t.merchant, t.cat);
      save(); checkBudget(); closeSheet(); render(); toast('저장했어요');
    },
    delTx() { const id = txDraft.id; ask('이 거래를 삭제할까요?', '삭제', () => { const t = S.tx.find(x => x.id === id); if (t && t.cancelOf) { const o = S.tx.find(x => x.id === t.cancelOf); if (o) o.cancelled = false; } S.tx = S.tx.filter(x => x.id !== id); save(); render(); toast('삭제했어요'); }, true); },
    toggleCancel() { const t = S.tx.find(x => x.id === txDraft.id); if (!t) return; t.cancelled = !t.cancelled; save(); closeSheet(); render(); toast(t.cancelled ? '취소 처리했어요' : '취소 처리를 해제했어요'); },
    newTransfer(from, to, amount, memo) { txSheet({ id: C.uid(), date: today(), type: 'transfer', amount: amount || 0, cat: '이체', merchant: memo || '', acct: from || (S.accounts.find(a => a.kind === 'bank') || S.accounts[0]).id, toAcct: to || '', memo: '', src: 'manual' }); },
    brokerTransfer() { const b = S.accounts.find(a => a.kind === 'broker'); if (!b) { toast('먼저 증권계좌를 추가해 주세요'); return A.editAcct('', 'broker'); } A.newTransfer((S.accounts.find(a => a.kind === 'bank') || S.accounts[0]).id, b.id, 0, '증권계좌 입금'); },

    // 검색
    searchRun() { view.q = { from: val('q-from'), to: val('q-to'), min: num(val('q-min')) || '', max: num(val('q-max')) || '', text: val('q-text').trim(), cat: val('q-cat'), type: val('q-type'), acct: val('q-acct') }; view.listLimit = 200; render(); },
    searchReset() { view.q = { from: '', to: '', min: '', max: '', text: '', cat: '', type: '', acct: '' }; render(); },
    more() { view.listLimit += 200; render(); },
    unit(u) { view.unit = u; render(); },
    statMove(d) { const a = view.statAnchor; view.statAnchor = view.unit === 'day' ? C.addMonths(C.monthOf(a), d) + '-01' : view.unit === 'week' ? C.addDays(a, 84 * d) : view.unit === 'month' ? (+a.slice(0, 4) + d) + '-06-01' : (+a.slice(0, 4) + 5 * d) + '-06-01'; render(); },
    divUnit(u) { view.divUnit = u; render(); },

    // 예산
    saveBudget() {
      if ($('b-total')) S.budgets.total = num(val('b-total'));
      if ($('b-month')) { const v = val('b-month').trim(); if (v === '') delete S.budgets.months[view.ym]; else S.budgets.months[view.ym] = num(v); }
      if ($('b-alert')) S.settings.budgetAlert = checked('b-alert');
      S.cats.out.forEach((c, i) => { const e = $('bc-' + i); if (!e) return; const v = num(e.value); if (v > 0) S.budgets.cats[c] = v; else delete S.budgets.cats[c]; });
      save(); checkBudget(); render(); toast('예산을 저장했어요');
    },

    // 고정지출
    editFixed(id) {
      const f = id ? { ...S.fixed.find(x => x.id === id) } : { id: C.uid(), name: '', amount: 0, type: 'out', cat: '', acct: 'cash', toAcct: '', cycle: 'monthly', day: new Date().getDate(), month: new Date().getMonth() + 1, start: today(), end: '', paused: false };
      const cats = f.type === 'in' ? S.cats.in : S.cats.out;
      sheet(id ? '고정지출 수정' : '고정지출 추가', `<div class="stack">
        <label class="f"><span>이름</span><input class="in-f" id="f-name" value="${esc(f.name)}" placeholder="예: 휴대폰 요금"></label>
        <input class="in-f amt num" id="f-amt" inputmode="numeric" value="${f.amount ? won(f.amount) : ''}" placeholder="0원" oninput="A.fmt(this)">
        <div class="fgrid"><label class="f"><span>종류</span><select class="in-f" id="f-type" onchange="A.fixedTypeChange()"><option value="out" ${f.type === 'out' ? 'selected' : ''}>지출</option><option value="in" ${f.type === 'in' ? 'selected' : ''}>수입</option><option value="transfer" ${f.type === 'transfer' ? 'selected' : ''}>이체(적금 납입 등)</option></select></label>
        <label class="f"><span>항목</span><select class="in-f" id="f-cat">${cats.map(c => `<option ${c === f.cat ? 'selected' : ''}>${esc(c)}</option>`).join('')}</select></label></div>
        <div class="fgrid"><label class="f"><span>계좌·결제수단</span><select class="in-f" id="f-acct">${acctOptions(f.acct)}</select></label><label class="f"><span>받는 계좌(이체)</span><select class="in-f" id="f-to"><option value="">-</option>${acctOptions(f.toAcct)}</select></label></div>
        <div class="fgrid"><label class="f"><span>주기</span><select class="in-f" id="f-cycle"><option value="monthly" ${f.cycle === 'monthly' ? 'selected' : ''}>매월</option><option value="weekly" ${f.cycle === 'weekly' ? 'selected' : ''}>매주 (시작일 요일)</option><option value="yearly" ${f.cycle === 'yearly' ? 'selected' : ''}>매년</option></select></label>
        <label class="f"><span>등록일 (일)</span><input class="in-f" type="number" min="1" max="31" id="f-day" value="${f.day}"></label></div>
        <div class="fgrid"><label class="f"><span>매년일 때 월</span><input class="in-f" type="number" min="1" max="12" id="f-month" value="${f.month || ''}"></label><span></span></div>
        <div class="fgrid"><label class="f"><span>시작일</span><input class="in-f" type="date" id="f-start" value="${f.start}"></label><label class="f"><span>종료일 (선택)</span><input class="in-f" type="date" id="f-end" value="${f.end || ''}"></label></div>
        <div class="check"><span>일시정지</span><label class="switch"><input type="checkbox" id="f-paused" ${f.paused ? 'checked' : ''}><span></span></label></div>
        <small class="muted">시작일 이후 등록일이 되면 거래내역에 자동으로 기록돼요. 31일로 정하면 짧은 달은 말일에 기록돼요.</small>
        <button class="btn primary" onclick="A.saveFixed('${f.id}')">저장</button>${id ? `<button class="btn danger" onclick="A.delFixed('${f.id}')">삭제 (이미 기록된 거래는 남아요)</button>` : ''}</div>`);
    },
    fixedTypeChange() { const t = val('f-type'); const list = t === 'in' ? S.cats.in : t === 'transfer' ? ['이체'] : S.cats.out; $('f-cat').innerHTML = list.map(c => `<option>${esc(c)}</option>`).join(''); },
    saveFixed(id) {
      const f = { id, name: val('f-name').trim(), amount: num(val('f-amt')), type: val('f-type'), cat: val('f-cat'), acct: val('f-acct'), toAcct: val('f-to'), cycle: val('f-cycle'), day: Math.min(31, Math.max(1, num(val('f-day')) || 1)), month: Math.min(12, Math.max(1, num(val('f-month')) || 1)), start: val('f-start') || today(), end: val('f-end'), paused: checked('f-paused') };
      if (!f.name || !(f.amount > 0)) return toast('이름과 금액을 입력해 주세요');
      if (f.type === 'transfer' && (!f.toAcct || f.toAcct === f.acct)) return toast('받는 계좌를 골라 주세요');
      const old = S.fixed.find(x => x.id === id);
      if (old) { f.last = (old.start === f.start && old.cycle === f.cycle && old.day === f.day) ? old.last : (old.last && old.last < f.start ? old.last : (f.start > today() ? '' : C.addDays(today(), 0))); Object.assign(old, f); }
      else { f.last = ''; S.fixed.push(f); }
      const added = C.applyFixed(S, today()); save(); closeSheet(); render(); toast(added.length ? `저장하고 ${added.length}건을 기록했어요` : '저장했어요');
    },
    delFixed(id) { ask('이 고정지출을 삭제할까요? 이미 기록된 거래는 그대로 남아요.', '삭제', () => { S.fixed = S.fixed.filter(f => f.id !== id); save(); render(); }, true); },

    // 계좌
    editAcct(id, kind) {
      const a = id ? { ...acc(id) } : { id: C.uid(), name: '', kind: kind || 'bank', open: 0, payDay: 14, startDay: 1, last4: '', rate: '' };
      sheet(id ? '계좌 수정' : '계좌 추가', `<div class="stack">
        <label class="f"><span>이름</span><input class="in-f" id="a-name" value="${esc(a.name)}" placeholder="예: 국민은행 월급통장, 신한카드"></label>
        <label class="f"><span>종류</span><select class="in-f" id="a-kind" onchange="A.acctKind()" ${id === 'cash' ? 'disabled' : ''}>${Object.entries(C.ACCOUNT_KINDS).map(([k, v]) => `<option value="${k}" ${k === a.kind ? 'selected' : ''}>${v.name}${v.asset ? '' : ' (부채)'}</option>`).join('')}</select></label>
        <label class="f"><span id="a-open-l">${C.isLiability(a) ? '현재 남은 금액 (기초)' : '현재 잔액 (기초)'}</span><input class="in-f num" id="a-open" inputmode="numeric" value="${a.open ? won(a.open) : ''}" oninput="A.fmt(this)" placeholder="0"></label>
        <div id="a-card" ${a.kind === 'card' ? '' : 'hidden'} class="stack">
          <label class="f"><span>카드사 (결제 문자 구분용)</span><select class="in-f" id="a-issuer" onchange="A.issuerPick()"><option value="">선택 안 함</option>${ISSUERS.map(([v, l]) => `<option value="${v}" ${v === issuerOf(a) ? 'selected' : ''}>${l}</option>`).join('')}</select></label>
          <div class="fgrid"><label class="f"><span>결제일</span><input class="in-f" type="number" min="1" max="31" id="a-pay" value="${a.payDay || 14}"></label><label class="f"><span>이용기간 시작일</span><input class="in-f" type="number" min="1" max="31" id="a-start" value="${a.startDay || 1}"></label></div>
          <label class="f"><span>카드 끝 4자리 (같은 카드사 카드가 여러 장이면 입력)</span><input class="in-f" id="a-last4" inputmode="numeric" maxlength="4" value="${esc(a.last4 || '')}"></label>
          <small class="muted">이용기간 시작일이 1일이면 '전월 1일~말일' 사용분이, 그 외에는 '전전월 시작일~전월 시작일 전날' 사용분이 결제일에 청구된다고 계산해요. 카드사 안내에 맞춰 바꿔 주세요.</small></div>
        <div id="a-loan" ${a.kind === 'loan' ? '' : 'hidden'}><label class="f"><span>연 이자율 % (참고용)</span><input class="in-f" id="a-rate" inputmode="decimal" value="${esc(a.rate || '')}"></label></div>
        <small class="muted">기초 잔액은 기록을 시작하는 시점의 금액이에요. 이후 잔액은 거래와 이체로 자동 계산돼요.</small>
        <button class="btn primary" onclick="A.saveAcct('${a.id}')">저장</button>${id && ['card', 'prepaid', 'bank'].includes(a.kind) ? `<button class="btn" onclick="A.sheetImport('${a.id}')">이 계좌로 내역 가져오기 (파일·캡처)</button>` : ''}${id && id !== 'cash' ? `<button class="btn danger" onclick="A.delAcct('${a.id}')">삭제</button>` : ''}</div>`);
    },
    issuerPick() { const v = val('a-issuer'); const n = $('a-name'); if (v && n && !n.value.trim()) n.value = (ISSUERS.find(x => x[0] === v) || [v, v])[1].replace(/\(.*\)/, '') + '카드'; },
    acctKind() { const k = val('a-kind'); $('a-card').hidden = k !== 'card'; $('a-loan').hidden = k !== 'loan'; $('a-open-l').textContent = C.ACCOUNT_KINDS[k].asset ? '현재 잔액 (기초)' : '현재 남은 금액 (기초)'; },
    saveAcct(id) {
      const name = val('a-name').trim(); if (!name) return toast('이름을 입력해 주세요');
      const a = acc(id) || { id }; const isNew = !acc(id);
      Object.assign(a, { name, kind: id === 'cash' ? 'cash' : val('a-kind'), open: num(val('a-open')), payDay: Math.min(31, Math.max(1, num(val('a-pay')) || 14)), startDay: Math.min(31, Math.max(1, num(val('a-start')) || 1)), last4: val('a-last4').replace(/\D/g, '').slice(-4), rate: val('a-rate').trim(), auto: false });
      if (a.kind === 'card') a.issuer = val('a-issuer') || issuerOf({ name }); else delete a.issuer;
      if (isNew) S.accounts.push(a); save(); render();
      if (isNew && a.kind === 'card') {
        sheet('카드를 등록했어요', `<div class="stack"><p style="margin:0">${esc(a.name)}의 이번 달 사용내역을 문자함에서 불러올까요?</p><small class="muted">결제·취소 문자만 골라 보여드리고, 확인한 것만 등록해요.</small><div class="btns"><button class="btn" onclick="A.closeSheet()">나중에</button><button class="btn primary" onclick="A.smsImport('${a.id}')">문자에서 불러오기</button></div></div>`);
      } else { closeSheet(); toast('저장했어요'); }
    },
    delAcct(id) {
      const used = S.tx.some(t => t.acct === id || t.toAcct === id) || S.trades.some(t => t.acct === id) || S.dividends.some(d => d.acct === id) || S.fixed.some(f => f.acct === id || f.toAcct === id);
      if (used) return toast('이 계좌를 쓰는 기록이 있어 삭제할 수 없어요');
      ask('계좌를 삭제할까요?', '삭제', () => { S.accounts = S.accounts.filter(a => a.id !== id); save(); render(); }, true);
    },
    debtAction(kind) {
      const banks = S.accounts.filter(a => !C.isLiability(a) && a.kind !== 'broker');
      const loans = S.accounts.filter(a => a.kind === 'loan' || a.kind === 'debt');
      const cards = S.accounts.filter(a => a.kind === 'card');
      if (kind === 'loanIn') { if (!loans.length) { toast('먼저 대출 계좌를 추가해 주세요'); return A.editAcct('', 'loan'); } return A.newTransfer(loans[0].id, (banks.find(a => a.kind === 'bank') || banks[0]).id, 0, '대출 실행'); }
      if (kind === 'cardPay') { if (!cards.length) return toast('등록된 카드가 없어요'); const c = cards[0]; const b = C.cardBill(S, c, today()); return A.newTransfer((banks.find(a => a.kind === 'bank') || banks[0]).id, c.id, b.outstanding > 0 ? b.outstanding : 0, '카드대금 납부'); }
      if (!loans.length) return toast('대출 계좌가 없어요');
      sheet('대출 상환', `<div class="stack">
        <label class="f"><span>대출</span><select class="in-f" id="r-loan">${loans.map(a => `<option value="${a.id}">${esc(a.name)}</option>`).join('')}</select></label>
        <label class="f"><span>출금 계좌</span><select class="in-f" id="r-from">${banks.map(a => `<option value="${a.id}">${esc(a.name)}</option>`).join('')}</select></label>
        <div class="fgrid"><label class="f"><span>원금</span><input class="in-f num" id="r-p" inputmode="numeric" oninput="A.fmt(this)"></label><label class="f"><span>이자</span><input class="in-f num" id="r-i" inputmode="numeric" oninput="A.fmt(this)"></label></div>
        <label class="f"><span>날짜</span><input class="in-f" type="date" id="r-date" value="${today()}"></label>
        <small class="muted">원금은 부채를 줄이는 이체로, 이자는 '이자' 항목 지출로 기록돼요.</small>
        <button class="btn primary" onclick="A.saveRepay()">기록</button></div>`);
    },
    saveRepay() {
      const p = num(val('r-p')), i = num(val('r-i')), d = val('r-date') || today(), loan = val('r-loan'), from = val('r-from');
      if (!(p > 0) && !(i > 0)) return toast('원금이나 이자를 입력해 주세요');
      if (p > 0) S.tx.push({ id: C.uid(), date: d, type: 'transfer', amount: p, cat: '이체', merchant: accName(loan) + ' 원금 상환', acct: from, toAcct: loan, memo: '', src: 'manual' });
      if (i > 0) { if (!S.cats.out.includes('이자')) S.cats.out.push('이자'); S.tx.push({ id: C.uid(), date: d, type: 'out', amount: i, cat: '이자', merchant: accName(loan) + ' 이자', acct: from, toAcct: '', memo: '', src: 'manual' }); }
      save(); closeSheet(); render(); toast('상환을 기록했어요');
    },

    // 주식
    editTrade(id, side) {
      const brokers = S.accounts.filter(a => a.kind === 'broker');
      const t = id ? { ...S.trades.find(x => x.id === id) } : { id: C.uid(), date: today(), acct: (brokers[0] || {}).id || '', code: '', name: '', side: side || 'buy', qty: 0, price: 0, fee: 0, tax: 0 };
      const names = [...new Set(S.trades.map(x => x.name + '|' + (x.code || '')))];
      sheet(id ? '매매 기록 수정' : (t.side === 'buy' ? '매수 기록' : '매도 기록'), `<div class="stack">
        <div class="seg"><button class="${t.side === 'buy' ? 'on' : ''}" onclick="A.tradeSide('buy')">매수</button><button class="${t.side === 'sell' ? 'on' : ''}" onclick="A.tradeSide('sell')">매도</button></div>
        <div class="fgrid"><label class="f"><span>종목명</span><input class="in-f" id="s-name" list="s-names" value="${esc(t.name)}" oninput="A.fillCode()"></label><label class="f"><span>종목코드</span><input class="in-f" id="s-code" inputmode="numeric" maxlength="6" value="${esc(t.code)}" placeholder="005930"></label></div>
        <datalist id="s-names">${names.map(n => `<option value="${esc(n.split('|')[0])}">`).join('')}</datalist>
        <div class="fgrid"><label class="f"><span>날짜</span><input class="in-f" type="date" id="s-date" value="${t.date}"></label><label class="f"><span>증권계좌</span><select class="in-f" id="s-acct"><option value="">미지정</option>${acctOptions(t.acct, a => a.kind === 'broker')}</select></label></div>
        <div class="fgrid"><label class="f"><span>수량</span><input class="in-f num" id="s-qty" inputmode="numeric" value="${t.qty || ''}"></label><label class="f"><span>단가</span><input class="in-f num" id="s-price" inputmode="numeric" value="${t.price ? won(t.price) : ''}" oninput="A.fmt(this)"></label></div>
        <div class="fgrid"><label class="f"><span>수수료</span><input class="in-f num" id="s-fee" inputmode="numeric" value="${t.fee ? won(t.fee) : ''}" oninput="A.fmt(this)"></label><label class="f"><span>세금 (매도 시)</span><input class="in-f num" id="s-tax" inputmode="numeric" value="${t.tax ? won(t.tax) : ''}" oninput="A.fmt(this)"></label></div>
        <div class="check"><span>기초 보유 (기록 시작 전부터 갖고 있던 주식)</span><label class="switch"><input type="checkbox" id="s-open" ${t.opening ? 'checked' : ''}><span></span></label></div>
        <small class="muted">평균 매입가는 이동평균으로 계산하고 매수 수수료를 원가에 포함해요. 매도 수수료·세금은 실현손익에서 빼요. 주식 매수는 생활비 지출에 넣지 않아요.</small>
        <button class="btn primary" onclick="A.saveTrade('${t.id}')">저장</button>${id ? `<button class="btn danger" onclick="A.delTrade('${t.id}')">삭제</button>` : ''}</div>`);
      A._side = t.side;
    },
    tradeSide(s) { A._side = s; document.querySelectorAll('.sheet .seg button').forEach((b, i) => b.classList.toggle('on', (i === 0) === (s === 'buy'))); },
    fillCode() { const n = val('s-name'); const m = S.trades.find(t => t.name === n && t.code); if (m && !val('s-code')) $('s-code').value = m.code; },
    saveTrade(id) {
      const t = { id, side: A._side || 'buy', name: val('s-name').trim(), code: val('s-code').trim(), date: val('s-date') || today(), acct: val('s-acct'), qty: num(val('s-qty')), price: num(val('s-price')), fee: num(val('s-fee')), tax: num(val('s-tax')), opening: checked('s-open') };
      if (!t.name || !(t.qty > 0) || !(t.price > 0)) return toast('종목명·수량·단가를 입력해 주세요');
      if (t.side === 'sell') { const p = C.portfolio({ ...S, trades: S.trades.filter(x => x.id !== id) }).holdings.find(h => h.key === (t.code || t.name)); if (!p || p.qty < t.qty) return toast('보유 수량보다 많이 매도할 수 없어요'); }
      if (t.opening) t.side = 'buy';
      const i = S.trades.findIndex(x => x.id === id); if (i >= 0) S.trades[i] = t; else S.trades.push(t);
      save(); closeSheet(); render(); toast('저장했어요');
    },
    delTrade(id) { ask('이 매매 기록을 삭제할까요?', '삭제', () => { S.trades = S.trades.filter(t => t.id !== id); save(); render(); }, true); },
    sheetStock(key) {
      const h = C.portfolio(S).holdings.find(x => x.key === key); if (!h) return;
      const tr = S.trades.filter(t => (t.code || t.name) === key).sort((a, b) => b.date.localeCompare(a.date));
      const pr = S.prices[key];
      sheet(h.name, `<div class="stack"><div class="kv"><div><span class="muted">보유 수량</span><b>${won(h.qty)}주</b></div><div><span class="muted">평균 매입가</span><b class="num">${won(h.avg)}</b></div><div><span class="muted">평가금액</span><b class="num">${won(h.ev)}</b></div><div><span class="muted">평가손익</span><b class="num ${pc(h.pl)}">${sgn(h.pl)}</b></div></div>
        <label class="f"><span>현재가 ${pr ? '(' + pr.at + ' 기준' + (pr.src ? ', ' + pr.src : '') + ')' : ''}</span><input class="in-f num" id="p-price" inputmode="numeric" value="${pr ? won(pr.price) : ''}" oninput="A.fmt(this)"></label>
        <button class="btn primary" onclick="A.savePrice('${esc(key)}')">현재가 저장</button>
        <div class="sec-title"><span>매매 내역</span></div><div class="card tight">${tr.map(t => `<button class="tx" onclick="A.editTrade('${t.id}')"><div class="t"><b>${t.side === 'buy' ? '매수' : '매도'} ${won(t.qty)}주</b><small>${t.opening ? '기초 보유' : t.date} · ${won(t.price)}원</small></div><div class="a num">${won(t.qty * t.price)}</div></button>`).join('')}</div></div>`);
    },
    savePrice(key) { const p = num(val('p-price')); if (!(p > 0)) return toast('현재가를 입력해 주세요'); S.prices[key] = { price: p, at: today(), src: '수동' }; save(); closeSheet(); render(); toast('현재가를 저장했어요'); },
    setGoal() {
      const ym = C.monthOf(today());
      sheet(+ym.slice(5) + '월 목표 수익률', `<div class="stack"><label class="f"><span>목표 수익률 (%)</span><input class="in-f" id="g-v" inputmode="decimal" value="${S.goals[ym] != null ? S.goals[ym] : ''}" placeholder="예: 1.0"></label><button class="btn primary" onclick="A.saveGoal()">저장</button>${S.goals[ym] != null ? '<button class="btn" onclick="A.saveGoal(1)">목표 지우기</button>' : ''}</div>`);
    },
    saveGoal(clear) { const ym = C.monthOf(today()); if (clear) delete S.goals[ym]; else { const v = parseFloat(val('g-v')); if (!isFinite(v) || v === 0) return toast('0이 아닌 숫자를 입력해 주세요'); S.goals[ym] = v; } save(); closeSheet(); render(); },
    editDiv(id) {
      const d = id ? { ...S.dividends.find(x => x.id === id) } : { id: C.uid(), date: today(), acct: (S.accounts.find(a => a.kind === 'broker') || S.accounts[0]).id, code: '', name: '', amount: 0, tax: 0 };
      const names = [...new Set(S.trades.map(t => t.name))];
      sheet(id ? '배당금 수정' : '배당금 기록', `<div class="stack">
        <div class="fgrid"><label class="f"><span>종목명</span><input class="in-f" id="d-name" list="d-names" value="${esc(d.name)}"></label><label class="f"><span>날짜</span><input class="in-f" type="date" id="d-date" value="${d.date}"></label></div>
        <datalist id="d-names">${names.map(n => `<option value="${esc(n)}">`).join('')}</datalist>
        <div class="fgrid"><label class="f"><span>배당금 (세전)</span><input class="in-f num" id="d-amt" inputmode="numeric" value="${d.amount ? won(d.amount) : ''}" oninput="A.fmt(this)"></label><label class="f"><span>세금</span><input class="in-f num" id="d-tax" inputmode="numeric" value="${d.tax ? won(d.tax) : ''}" oninput="A.fmt(this)"></label></div>
        <label class="f"><span>입금 계좌</span><select class="in-f" id="d-acct">${acctOptions(d.acct)}</select></label>
        <button class="btn primary" onclick="A.saveDiv('${d.id}')">저장</button>${id ? `<button class="btn danger" onclick="A.delDiv('${d.id}')">삭제</button>` : ''}</div>`);
    },
    saveDiv(id) {
      const d = { id, name: val('d-name').trim(), date: val('d-date') || today(), amount: num(val('d-amt')), tax: num(val('d-tax')), acct: val('d-acct') };
      d.code = (S.trades.find(t => t.name === d.name) || {}).code || '';
      if (!d.name || !(d.amount > 0)) return toast('종목명과 금액을 입력해 주세요');
      const i = S.dividends.findIndex(x => x.id === id); if (i >= 0) S.dividends[i] = d; else S.dividends.push(d);
      save(); closeSheet(); render(); toast('저장했어요');
    },
    delDiv(id) { ask('이 배당 기록을 삭제할까요?', '삭제', () => { S.dividends = S.dividends.filter(d => d.id !== id); save(); render(); }, true); },

    // 문자함에서 카드 사용내역 불러오기 (이번 달 1일 ~ 지금)
    async smsImport(cardId) {
      const card = acc(cardId); if (!card) return;
      const issuer = issuerOf(card);
      if (!issuer) { toast('카드사를 먼저 골라 주세요'); return A.editAcct(cardId); }
      if (!HAS_NATIVE) { closeSheet(); return toast('휴대폰 앱에서 사용할 수 있어요'); }
      const now = new Date(); const from = new Date(now.getFullYear(), now.getMonth(), 1).getTime();
      sheet('문자 불러오기', '<div class="empty">문자함을 확인하는 중…</div>');
      const r = await nativeAsync('readSms', String(from), String(now.getTime()));
      if (!r.ok) {
        if (r.error === 'blocked') return sheet('문자 읽기 권한 필요', `<div class="stack"><p style="margin:0">문자 읽기 권한이 꺼져 있어요. 앱 설정 &gt; 권한 &gt; SMS에서 허용해 주세요.</p><button class="btn primary" onclick="A.openAppSettings()">앱 설정 열기</button></div>`);
        closeSheet(); return toast(r.error === 'denied' ? '문자 읽기 권한을 허용해야 불러올 수 있어요' : '문자를 읽지 못했어요');
      }
      const ym = C.monthOf(today());
      A._imp = { cardId, items: C.planSmsImport(S, r.msgs || [], card, issuer, P.parse, ym + '-01', today()), scanned: r.scanned || 0, fin: (r.msgs || []).length };
      A.smsImportView();
    },
    // 홈: 등록한 카드 전부 + 처음 보는 카드까지 이번 달 결제 문자 한 번에
    async smsImportAll() {
      if (!HAS_NATIVE) return toast('휴대폰 앱에서 사용할 수 있어요');
      const now = new Date(); const from = new Date(now.getFullYear(), now.getMonth(), 1).getTime();
      sheet('카드 문자 불러오기', '<div class="empty">문자함을 확인하는 중…</div>');
      const r = await nativeAsync('readSms', String(from), String(now.getTime()));
      if (!r.ok) {
        if (r.error === 'blocked') return sheet('문자 읽기 권한 필요', `<div class="stack"><p style="margin:0">문자 읽기 권한이 꺼져 있어요. 앱 설정 &gt; 권한 &gt; SMS에서 허용해 주세요.</p><button class="btn primary" onclick="A.openAppSettings()">앱 설정 열기</button></div>`);
        closeSheet(); return toast(r.error === 'denied' ? '문자 읽기 권한을 허용해야 불러올 수 있어요' : '문자를 읽지 못했어요');
      }
      const unk = keepUnparsed(r.msgs || []); if (unk) save();
      A._imp = { all: true, items: C.planSmsImportAll(S, r.msgs || [], P.parse, C.monthOf(today()) + '-01', today()), scanned: r.scanned || 0, fin: (r.msgs || []).length, unk };
      A.smsImportView();
    },
    enableSms() { nativeSync('requestSms'); },
    // 알림 접근: 문자함에 안 남는 채팅+(RCS)·카카오톡 알림톡·카드사 앱 알림용
    sheetNoti() {
      sheet('앱 알림 자동 기록', `<div class="stack">
        <p style="margin:0">결제 알림이 채팅+(RCS)·카카오톡·카드사 앱으로 오면 문자 권한만으로는 읽을 수 없어요. 알림 접근을 허용하면 그 알림도 자동으로 기록해요.</p>
        <small class="muted">결제·입출금 단어가 있는 알림만 보고, 나머지 알림은 저장하지 않아요. 같은 결제가 문자와 알림으로 같이 와도 한 번만 기록해요.</small>
        <button class="btn primary" onclick="A.openNoti()">알림 접근 설정 열기</button>
        <small class="muted">목록에서 '가계부'를 켜 주세요. 회색으로 눌리지 않으면(삼성 '제한된 설정'): 앱 설정 &gt; 오른쪽 위 ⋮ &gt; <b>제한된 설정 허용</b> 후 다시 켜 주세요.</small>
        <button class="btn" onclick="A.openAppSettings()">앱 설정 열기 (제한된 설정 허용)</button>
        <button class="link" onclick="A.notiOff()">알림 인식은 쓰지 않기</button></div>`);
    },
    openNoti() { closeSheet(); nativeSync('openNotiSettings'); },
    // 자동 기록 점검: 설정·권한·마지막 수신·결과를 한눈에
    sheetCheck() {
      const ps = HAS_NATIVE ? permStatus() : {}; const ar = S.settings.autoRecord; const lg = S.autoLog || {};
      const ym = C.monthOf(today());
      const autoN = S.tx.filter(t => t.auto && (t.src === 'sms' || t.src === 'noti') && t.date.startsWith(ym)).length;
      const failN = (S.unparsed || []).length;
      const APPS = { 'com.kakao.talk': '카카오톡', 'com.samsung.android.messaging': '삼성 메시지', 'com.google.android.apps.messaging': '구글 메시지', sms: '문자' };
      const RES = { added: ['기록됨', ''], cancel: ['취소 반영', ''], dup: ['이미 기록된 결제라 건너뜀', ''], fail: ['형식을 몰라 인식 실패', 'warn'], off: ['설정이 꺼져 있어 무시함', 'warn'], ignored: ['금액이 없어 무시함', 'warn'] };
      const when = ts => new Date(ts).toLocaleString('ko-KR', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' });
      const row = (ok, title, detail, btn) => `<div class="check" style="align-items:flex-start"><span style="min-width:0">${ok ? '✅' : '⚠️'} ${title}<br><small class="muted" style="overflow-wrap:anywhere">${detail}</small></span>${btn ? btn.replace('class="btn small', 'style="flex:0 0 auto;white-space:nowrap" class="btn small') : ''}</div>`;
      const smsOk = ar.sms && ps.sms !== false, notiOk = ar.noti && ps.noti !== false;
      const last = (k, label) => { const l = lg[k]; if (!l) return row(false, '마지막 ' + label, '아직 받은 적 없음'); const r = RES[l.result] || [l.result, '']; return row(!r[1], '마지막 ' + label + ' · ' + when(l.ts), (k === 'noti' ? esc(APPS[l.pkg] || l.pkg) + ' · ' : '') + r[0] + (l.text ? '<br>' + esc(l.text.slice(0, 60)) : '')); };
      const tips = [];
      if (!smsOk) tips.push('결제 문자 인식이 동작하지 않는 상태예요. 위의 버튼으로 켜 주세요.');
      if (smsOk && !lg.sms) tips.push('결제했는데 문자 기록이 없다면, 결제 문자가 채팅+(RCS)나 카카오톡으로 오는 경우예요. 앱 알림 인식을 켜 주세요.');
      if (lg.sms && lg.sms.result === 'fail' || lg.noti && lg.noti.result === 'fail') tips.push("인식 실패한 메시지는 '문자 붙여넣기·인식 기록'에 남아요. 그 내용을 알려 주시면 인식 규칙을 추가할 수 있어요.");
      if (!HAS_NATIVE) tips.push('미리보기(브라우저)에서는 권한 상태를 확인할 수 없어요.');
      sheet('자동 기록 점검', `<div class="stack">
        <div class="card tight">
          ${row(smsOk, '결제 문자 인식', !ar.sms ? '설정이 꺼져 있어요' : ps.sms === false ? '문자 권한이 없어 받지 못해요' : '켜짐 · 권한 허용됨', !smsOk ? `<button class="btn small primary" onclick="A.fixSms()">켜기</button>` : '')}
          ${row(notiOk, '앱 알림 인식 (채팅+·카카오톡·카드사 앱)', !ar.noti ? '설정이 꺼져 있어요' : ps.noti === false ? '알림 접근이 허용되지 않았어요' : '켜짐 · 접근 허용됨', !notiOk ? `<button class="btn small primary" onclick="A.fixNoti()">켜기</button>` : '')}
          ${last('sms', '결제 문자')}
          ${last('noti', '결제 알림')}
          ${row(!!lg.scan, '앱 열 때 문자함 확인 (긴 문자·놓친 문자)', lg.scan ? when(lg.scan.ts) + ' · ' + lg.scan.added + '건 자동 기록' + (lg.scan.cancelled ? ', 취소 ' + lg.scan.cancelled + '건' : '') : !ar.sms ? '결제 문자 인식이 꺼져 있어요' : ps.read === false ? '문자 읽기 권한이 없어요' : '아직 확인 전')}
          ${row(failN === 0, '인식 실패 ' + failN + '건', '이번 달 자동 기록 ' + autoN + '건', failN ? `<button class="btn small" onclick="A.sheetAuto()">보기</button>` : '')}
        </div>
        ${tips.map(t => `<small class="muted">· ${t}</small>`).join('')}
        <button class="btn" onclick="A.closeSheet()">닫기</button></div>`);
    },
    toggleClip(on) { S.settings.autoRecord.clip = on; save(); render(); },
    // 복사한 글에서 카드 결제 문자 찾기 (여러 개를 한 번에 복사한 경우 [Web발신] 기준으로 나눔)
    clipReview(text) {
      const parts = String(text).split(/(?=\[Web발신\])/).map(x => x.trim()).filter(Boolean);
      const now = Date.now();
      const msgs = parts.map((t, k) => ({ text: t, ts: now + k })).filter(m => { const p = P.parse(m.text, new Date()); return p && p.kind === 'card'; });
      if (!msgs.length) return false;
      const items = C.planSmsImportAll(S, msgs, P.parse, '', '');
      if (!items.some(i => i.checked)) { toast('복사한 결제 문자는 이미 등록돼 있어요'); return true; }
      A._imp = { all: true, clip: true, items, scanned: msgs.length, fin: msgs.length, unk: 0 };
      A.smsImportView(); return true;
    },
    fixSms() { S.settings.autoRecord.sms = true; save(); closeSheet(); A.enableSms(); },
    fixNoti() { S.settings.autoRecord.noti = true; save(); A.sheetNoti(); },
    notiOff() { S.settings.autoRecord.noti = false; save(); closeSheet(); render(); toast('설정 > 자동 기록에서 다시 켤 수 있어요'); },
    smsImportView() {
      const imp = A._imp; const card = imp.all ? null : acc(imp.cardId); const items = imp.items; const n = items.filter(i => i.checked).length;
      const badge = i => i.status === 'dup' ? '<span class="tag">이미 등록됨</span>' : i.status === 'similar' ? '<span class="tag warn">비슷한 거래 있음</span>' : '';
      const newCards = imp.all ? [...new Set(items.filter(i => i.newCard && i.checked).map(i => i.acctName))] : [];
      (A._impOpen ? resheet : sheet)(imp.all ? '이번 달 카드 문자' : card.name + ' · 이번 달 문자', `<div class="stack">
        <small class="muted">${imp.clip ? `복사한 문자에서 카드 결제 ${items.length}건을 찾았어요. 등록할까요?` : imp.cap ? `캡처 ${imp.cap}장에서 카드 결제 문자 ${items.length}건을 찾았어요. 금액·가맹점이 맞는지 확인해 주세요.` : imp.all ? `문자 ${imp.scanned}건 중 결제 관련 ${imp.fin}건을 확인했고, 카드 결제·취소는 ${items.length}건이에요.` : `문자 ${imp.scanned}건 중 결제 관련 ${imp.fin}건을 확인했고, 이 카드 내역은 ${items.length}건이에요.${card.last4 ? ' (끝 4자리 ' + esc(card.last4) + ' 기준)' : ''}`}</small>
        ${imp.all && imp.unk && items.length ? `<small class="muted">형식을 몰라 빠진 결제 문자 ${imp.unk}건은 '인식하지 못한 메시지'에 남겨 두었어요.</small>` : ''}
        ${newCards.length ? `<small class="muted">등록되지 않은 카드는 새로 추가해요: <b>${newCards.map(esc).join(', ')}</b> (결제일은 나중에 카드 화면에서 고칠 수 있어요)</small>` : ''}
        ${items.length ? `<div class="card tight">${items.map((i, k) => `<label class="tx" style="cursor:pointer"><input type="checkbox" ${i.checked ? 'checked' : ''} onchange="A.smsImportCheck(${k},this.checked)" style="width:20px;height:20px;flex:0 0 auto"><div class="t"><b>${esc(i.p.merchant || '(상호 없음)')}${i.p.cancel ? '<span class="tag warn">취소</span>' : ''}${badge(i)}</b><small>${imp.all ? esc(i.acctName) + (i.newCard ? ' (새 카드)' : '') + ' · ' : ''}${i.p.date.slice(5).replace('-', '/')} ${i.p.time || ''}${i.p.installment ? ' · ' + esc(i.p.installment) : ''}${i.note && i.status === 'similar' ? ' · ' + esc(i.note) : ''}</small></div><div class="a num">${i.p.cancel ? '+' : '−'}${won(i.p.amount)}</div></label>`).join('')}</div>`
          : imp.cap ? `<div class="empty">캡처에서 카드 결제 문자를 찾지 못했어요.<br>결제 문자 말풍선이 잘리지 않게 캡처해 주세요.</div>`
          : imp.all ? `<div class="empty">${!imp.scanned ? '이번 달 문자를 하나도 읽지 못했어요.' : imp.unk ? `결제처럼 보이는 문자 ${imp.unk}건을 찾았지만 형식을 인식하지 못했어요.<br>'자동 기록 점검 > 인식 실패'에 남겨 두었어요. 그 내용을 알려 주시면 규칙을 추가할게요.` : `문자함에서 읽은 이번 달 문자 ${imp.scanned}건 안에는 카드 결제 문자가 없어요.`}<br>카드 결제 문자가 '채팅+'(RCS) 메시지로 오면 문자함에 저장되지 않아 이 방법으로는 읽을 수 없어요.<br>문자 화면을 캡처해서 가져오거나, 앞으로 오는 결제는 '알림 접근'을 켜면 자동 기록돼요.</div>
            <button class="btn primary" onclick="A.importMsgImages()">문자 화면 캡처로 가져오기</button>` : `<div class="empty">이 카드의 이번 달 결제 문자를 찾지 못했어요.<br>카드사${card.last4 ? '와 끝 4자리' : ''}가 맞는지 확인해 주세요.</div>`}
        <small class="muted">이미 등록된 결제는 빼고, 직접 입력한 거래와 날짜·금액이 같은 건 체크를 꺼 두었어요. 취소 문자는 원래 결제를 찾아 취소 처리해요.</small>
        ${imp.all && !imp.cap && !imp.clip && items.length ? `<button class="link" style="text-align:left" onclick="A.importMsgImages()">채팅+로 온 문자는 화면 캡처로 가져오기 ›</button>` : ''}
        <div class="btns"><button class="btn" onclick="A.closeSheet()">닫기</button>${items.length ? `<button class="btn primary" onclick="A.smsImportDo()" ${n ? '' : 'disabled'}>선택한 ${n}건 등록</button>` : ''}</div></div>`);
    },
    smsImportCheck(k, on) { A._imp.items[k].checked = on; A._impOpen = true; A.smsImportView(); A._impOpen = false; },
    smsImportDo() {
      const imp = A._imp; const card = imp.all ? null : acc(imp.cardId); if (!imp.all && !card) return;
      const r = imp.all ? C.importPlannedAll(S, imp.items, imp.clip ? 'clip' : imp.cap ? 'capture' : 'sms') : C.importPlanned(S, imp.items, card, 'sms'); A._imp = null;
      save(); checkBudget(); closeSheet(); render();
      toast(`${r.added}건 등록${r.cancelled ? ', 취소 ' + r.cancelled + '건 반영' : ''}${r.dup ? ', 중복 ' + r.dup + '건 제외' : ''}${r.newCards ? ', 카드 ' + r.newCards + '장 추가' : ''}`);
      if (S.tx.some(t => t.review && (imp.all || t.acct === card.id))) setTimeout(() => { if (!document.querySelector('#layer .sheet')) A.sheetReview(); }, 600);
    },
    // 다른 앱 내역 가져오기: 계좌 선택 → 파일 또는 캡처
    sheetImport(acctId) {
      const targets = S.accounts.filter(a => ['prepaid', 'card', 'bank', 'cash'].includes(a.kind));
      const sel = acctId || (S.accounts.find(a => a.kind === 'prepaid') || S.accounts.find(a => a.kind === 'card') || targets[0] || {}).id;
      sheet('다른 앱 내역 가져오기', `<div class="stack">
        <label class="f"><span>어느 계좌의 내역인가요?</span><select class="in-f" id="ri-acct">${targets.map(a => `<option value="${a.id}" ${a.id === sel ? 'selected' : ''}>${esc(a.name)} (${C.ACCOUNT_KINDS[a.kind].name})</option>`).join('')}</select></label>
        <button class="link" style="text-align:left" onclick="A.editAcct('','prepaid')">+ 지역화폐·선불카드 계좌 추가</button>
        <button class="btn primary" onclick="A.importFile()">내보내기 파일 선택 (CSV·엑셀)</button>
        <small class="muted">앱에서 이용내역을 CSV나 엑셀(.xlsx)로 내보냈다면 그 파일을 고르세요. 날짜·가맹점·금액 열을 자동으로 찾아요.</small>
        <button class="btn primary" onclick="A.importImages()">캡처 화면 선택 (여러 장 가능)</button>
        <small class="muted">앱의 이용내역 화면을 캡처해 고르면 휴대폰 안에서 글자를 읽어 거래를 찾아요(인터넷 사용 안 함). 잘못 읽은 글자는 다음 화면에서 고칠 수 있어요.</small></div>`);
    },
    async importFile() {
      const acctId = val('ri-acct'); if (!acctId) return toast('계좌를 먼저 추가해 주세요');
      let u8, name;
      if (HAS_NATIVE) {
        const r = await nativeAsync('openFileBytes'); if (!r.ok) { if (r.error !== 'cancel') toast('파일을 읽지 못했어요'); return; }
        const bin = atob(r.b64); u8 = new Uint8Array(bin.length); for (let i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i); name = r.name || '';
      } else {
        const f = await new Promise(res => { const inp = document.createElement('input'); inp.type = 'file'; inp.accept = '.csv,.xlsx,.txt,.tsv'; inp.onchange = () => res(inp.files[0]); inp.click(); });
        if (!f) return; u8 = new Uint8Array(await f.arrayBuffer()); name = f.name;
      }
      let out; try { out = await I.fromFile(u8, name, new Date()); } catch (e) { out = { error: 'read' }; }
      if (out.error === 'xls') return toast('예전 엑셀(.xls) 형식은 읽을 수 없어요. .xlsx나 CSV로 저장해 주세요');
      if (out.error) return toast('날짜·금액 열을 찾지 못했어요. 이용내역 파일이 맞는지 확인해 주세요');
      A.importReview(acctId, out.records, '파일 ' + (name || ''));
    },
    // 문자 앱 화면 캡처 → 카드 결제 말풍선 인식 (채팅+로 와서 문자함에서 못 읽는 경우)
    async importMsgImages() {
      if (!HAS_NATIVE) return toast('캡처 인식은 휴대폰 앱에서 사용할 수 있어요');
      sheet('문자 캡처 인식', '<div class="empty">카드 결제 문자 캡처를 고르면 글자를 읽어요…</div>');
      const r = await nativeAsync('pickImagesOcr');
      if (!r.ok) { closeSheet(); return toast(r.error === 'cancel' ? '취소했어요' : '이미지를 읽지 못했어요'); }
      A.msgCaptureReview(r.images || []);
    },
    msgCaptureReview(images) {
      const lines = []; images.forEach((im, k) => (im.lines || []).forEach(l => lines.push({ ...l, y: l.y + k * 100000 })));
      const msgs = I.msgBlocks(lines).filter(m => { const p = P.parse(m.text, new Date()); return p && p.kind === 'card'; });
      A._imp = { all: true, cap: images.length || 1, items: C.planSmsImportAll(S, msgs, P.parse, '', ''), scanned: msgs.length, fin: msgs.length, unk: 0 };
      A.smsImportView(); return msgs.length;
    },
    // + 입력 화면에서: 결제 문자 캡처는 카드 자동 연결, 이용내역 캡처는 지금 고른 결제 수단으로
    captureAdd() {
      const sel = val('t-acct'); const a = acc(sel);
      const acctId = a && a.kind !== 'cash' ? a.id : ((S.accounts.find(x => x.kind === 'card') || S.accounts.find(x => x.kind === 'prepaid') || a || {}).id);
      A.importImages(acctId, true);
    },
    async importImages(acctIdArg, fromAdd) {
      const acctId = acctIdArg || val('ri-acct'); if (!acctId) return toast('계좌를 먼저 추가해 주세요');
      if (!HAS_NATIVE) return toast('캡처 인식은 휴대폰 앱에서 사용할 수 있어요');
      const draft = txDraft;
      sheet('캡처 인식', '<div class="empty">이미지를 고른 뒤 글자를 읽는 중이에요…</div>');
      const r = await nativeAsync('pickImagesOcr');
      if (!r.ok) { if (r.error === 'cancel') return fromAdd ? txSheet(draft) : A.sheetImport(acctId); closeSheet(); return toast('이미지를 읽지 못했어요'); }
      // 카드 결제 문자 화면이면 문자 방식으로 처리(카드사·카드 자동 연결)
      const allLines = []; (r.images || []).forEach((im, k) => (im.lines || []).forEach(l => allLines.push({ ...l, y: l.y + k * 100000 })));
      if (I.msgBlocks(allLines).some(m => { const p = P.parse(m.text, new Date()); return p && p.kind === 'card'; })) return A.msgCaptureReview(r.images || []);
      const recs = []; (r.images || []).forEach(im => I.fromOcr(im.lines || [], new Date()).forEach(x => recs.push(x)));
      A.importReview(acctId, recs, '캡처 ' + (r.images || []).length + '장');
    },
    importReview(acctId, records, source) {
      const a = acc(acctId);
      A._ri = { acctId, source, items: C.planRecordImport(S, records, a), from: (S.accounts.find(x => x.kind === 'bank') || {}).id || '' };
      A._riOpen = false; A.importView(); A._riOpen = true;
    },
    importView() {
      const ri = A._ri; const a = acc(ri.acctId); const items = ri.items; const n = items.filter(i => i.checked).length;
      const inc = C.plusIsIncome(a); const hasCharge = !inc && items.some(i => i.checked && i.r.charge);
      const tag = i => i.status === 'dup' ? `<span class="tag">${esc(i.note)}</span>` : i.status === 'similar' ? '<span class="tag warn">비슷한 거래 있음</span>' : '';
      (A._riOpen ? resheet : sheet)(a.name + ' · 가져오기', `<div class="stack">
        <small class="muted">${esc(ri.source)}에서 ${items.length}건을 찾았어요. 내용을 확인하고 틀린 글자는 고쳐 주세요.</small>
        ${items.length ? items.map((i, k) => `<div class="card" style="padding:10px 12px"><div class="row"><label class="row" style="gap:8px"><input type="checkbox" ${i.checked ? 'checked' : ''} onchange="A.riSet(${k},'checked',this.checked)" style="width:20px;height:20px">${tag(i)}${i.r.guessDate ? '<span class="tag warn">날짜 확인</span>' : ''}</label>
          <select class="in-f" style="width:auto;padding:5px 8px;font-size:14px" onchange="A.riSet(${k},'kind',this.value)"><option value="pay" ${!i.r.cancel && !i.r.charge ? 'selected' : ''}>${inc ? '출금' : '결제'}</option><option value="cancel" ${i.r.cancel ? 'selected' : ''}>취소</option><option value="charge" ${i.r.charge ? 'selected' : ''}>${inc ? '입금' : '충전'}</option></select></div>
          <div class="fgrid" style="margin-top:6px;grid-template-columns:1fr 1fr"><input class="in-f" type="date" value="${i.r.date}" onchange="A.riSet(${k},'date',this.value)" aria-label="날짜"><input class="in-f num" inputmode="numeric" value="${won(i.r.amount)}" oninput="A.fmt(this)" onchange="A.riSet(${k},'amount',this.value)" aria-label="금액"></div>
          <input class="in-f" style="margin-top:6px" value="${esc(i.r.merchant)}" placeholder="${inc ? '받는 분·내용' : '가맹점'}" onchange="A.riSet(${k},'merchant',this.value)" aria-label="가맹점">${i.r.memo ? `<small class="muted">#${esc(i.r.memo)}</small>` : ''}</div>`).join('')
          : '<div class="empty">거래를 찾지 못했어요. 이용내역 목록이 보이는 화면인지 확인해 주세요.</div>'}
        ${hasCharge ? `<label class="f"><span>충전할 때 돈이 빠져나간 계좌 (충전은 수입이 아니라 이체로 기록)</span><select class="in-f" id="ri-from" onchange="A._ri.from=this.value">${acctOptions(ri.from, x => x.id !== a.id && !C.isLiability(x))}</select></label>` : ''}
        <small class="muted">${inc ? '−는 출금(지출), +는 입금(수입)으로 기록해요. 부호 없는 회색 금액(거래 후 잔액)은 빼고 읽었어요. 내 다른 계좌로 보낸 돈이면 등록 후 이체로 바꿔 주세요.' : '충전은 기본으로 빼 두었어요. 지역화폐 잔액까지 맞추려면 충전도 체크하세요.'} 이미 가져온 거래와 직접 입력한 같은 거래는 체크를 꺼 두었어요.</small>
        <div class="btns"><button class="btn" onclick="A.closeSheet()">닫기</button>${items.length ? `<button class="btn primary" onclick="A.importDo()" ${n ? '' : 'disabled'}>선택한 ${n}건 등록</button>` : ''}</div></div>`);
    },
    riSet(k, field, v) {
      const i = A._ri.items[k]; if (!i) return;
      if (field === 'checked') i.checked = v;
      else if (field === 'kind') { i.r.cancel = v === 'cancel'; i.r.charge = v === 'charge'; }
      else if (field === 'amount') i.r.amount = num(v);
      else if (field === 'date') { i.r.date = v; i.r.guessDate = false; }
      else i.r[field] = String(v).trim();
      if (field === 'checked' || field === 'kind') A.importView();
    },
    importDo() {
      const ri = A._ri; const a = acc(ri.acctId); if (!a) return;
      if (!C.plusIsIncome(a) && ri.items.some(i => i.checked && i.r.charge) && !(val('ri-from') || ri.from)) return toast('충전 출금 계좌를 골라 주세요');
      const r = C.importRecords(S, ri.items, a, val('ri-from') || ri.from); A._ri = null;
      save(); checkBudget(); closeSheet(); render();
      toast(`${r.added}건 등록${r.income ? ', 입금 ' + r.income + '건' : ''}${r.cancelled ? ', 취소 ' + r.cancelled + '건' : ''}${r.charged ? ', 충전 ' + r.charged + '건' : ''}`);
      if (S.tx.some(t => t.review && t.acct === a.id)) setTimeout(() => { if (!document.querySelector('#layer .sheet')) A.sheetReview(); }, 600);
    },
    openAppSettings() { nativeSync('openAppSettings'); closeSheet(); },

    // 전체 메뉴
    sheetAll() {
      const ids = S.settings.menus.filter(m => m.show).map(m => m.id);
      sheet('전체 메뉴', `<div class="menu-grid">${ids.map(id => `<button onclick="A.go('${id}')">${icon(id)}<span>${menuName(id)}</span></button>`).join('')}</div>`);
    },
    // 메뉴·홈 구성
    sheetMenus() {
      const st = S.settings; const choosable = st.menus.filter(m => m.show && m.id !== 'home' && m.id !== 'settings').map(m => m.id);
      sheet('메뉴와 홈 구성', `<div class="stack">
        <div class="sec-title"><span>메뉴 표시·순서</span><small class="muted">≡ 끌어서 이동</small></div>
        <div class="card tight sortable" id="sort-menus">${st.menus.map(m => { const def = C.MENU_DEFS.find(x => x.id === m.id); return `<div class="item" data-id="${m.id}"><span class="grab">${icon('drag', 20)}</span><span class="name">${def.name}${def.fixed ? ' <small class="muted">(항상 표시)</small>' : ''}</span><button class="mini-btn" onclick="A.moveItem('menus','${m.id}',-1)" aria-label="위로">↑</button><button class="mini-btn" onclick="A.moveItem('menus','${m.id}',1)" aria-label="아래로">↓</button><label class="switch"><input type="checkbox" ${m.show ? 'checked' : ''} ${def.fixed ? 'disabled' : ''} onchange="A.toggleMenu('${m.id}',this.checked)"><span></span></label></div>`; }).join('')}</div>
        <small class="muted">숨긴 메뉴의 데이터는 그대로 보관돼요.</small>
        <div class="sec-title"><span>하단 메뉴</span><small class="muted">홈 + 3개</small></div>
        <div class="card stack">${[0, 1, 2].map(i => `<label class="f"><span>${i + 2}번째 칸</span><select class="in-f" id="bt-${i}" onchange="A.saveBottom()"><option value="">비워두기 (전체 메뉴)</option>${choosable.map(id => `<option value="${id}" ${st.bottom.filter(x => x !== 'home')[i] === id ? 'selected' : ''}>${menuName(id)}</option>`).join('')}</select></label>`).join('')}</div>
        <div class="sec-title"><span>홈 화면 표시 정보</span></div>
        <div class="card tight sortable" id="sort-home">${st.homeCards.map(c => `<div class="item" data-id="${c.id}"><span class="grab">${icon('drag', 20)}</span><span class="name">${C.HOME_CARD_DEFS.find(x => x.id === c.id).name}</span><button class="mini-btn" onclick="A.moveItem('homeCards','${c.id}',-1)" aria-label="위로">↑</button><button class="mini-btn" onclick="A.moveItem('homeCards','${c.id}',1)" aria-label="아래로">↓</button><label class="switch"><input type="checkbox" ${c.show ? 'checked' : ''} onchange="A.toggleHome('${c.id}',this.checked)"><span></span></label></div>`).join('')}</div>
        <button class="btn" onclick="A.resetMenus()">기본값으로 되돌리기</button></div>`);
      enableDrag('sort-menus', 'menus'); enableDrag('sort-home', 'homeCards');
    },
    toggleMenu(id, on) { const m = S.settings.menus.find(x => x.id === id); if (m && !C.MENU_DEFS.find(x => x.id === id).fixed) m.show = on; if (!on) S.settings.bottom = S.settings.bottom.filter(x => x !== id); save(); render(); A.sheetMenus(); },
    toggleHome(id, on) { const c = S.settings.homeCards.find(x => x.id === id); if (c) c.show = on; save(); render(); },
    moveItem(list, id, d) { const arr = S.settings[list]; const i = arr.findIndex(x => x.id === id); const j = i + d; if (j < 0 || j >= arr.length) return; [arr[i], arr[j]] = [arr[j], arr[i]]; save(); render(); A.sheetMenus(); },
    saveBottom() { const ids = [0, 1, 2].map(i => val('bt-' + i)).filter(Boolean); S.settings.bottom = ['home', ...[...new Set(ids)]]; save(); render(); },
    resetMenus() { ask('메뉴 표시·순서, 하단 메뉴, 홈 구성을 기본값으로 되돌릴까요? 데이터는 지워지지 않아요.', '되돌리기', () => { const d = C.defaults().settings; S.settings.menus = d.menus; S.settings.bottom = d.bottom; S.settings.homeCards = d.homeCards; save(); render(); toast('기본값으로 되돌렸어요'); }); },
    theme(t) { S.settings.theme = t; save(); render(); },
    shortcut() {
      const n = val('sc-name').trim(); if (!n) return toast('이름을 입력해 주세요');
      S.settings.shortcutName = n; save();
      if (!HAS_NATIVE) return toast('휴대폰 앱에서 사용할 수 있어요');
      const r = nativeSync('shortcut', n + '가계부'); toast(r === 'ok' ? `'${n}가계부' 바로가기 추가를 요청했어요` : '이 홈 화면 앱은 바로가기 추가를 지원하지 않아요');
    },

    // 보안
    setPin() {
      const has = !!S.settings.lock.pinHash;
      sheet(has ? '비밀번호 변경·해제' : '비밀번호 설정', `<div class="stack">${has ? '<label class="f"><span>현재 비밀번호</span><input class="in-f" type="password" inputmode="numeric" id="pin-old" maxlength="8"></label>' : ''}
        <label class="f"><span>새 비밀번호 (숫자 4~8자리)</span><input class="in-f" type="password" inputmode="numeric" id="pin-new" maxlength="8"></label>
        <label class="f"><span>새 비밀번호 확인</span><input class="in-f" type="password" inputmode="numeric" id="pin-new2" maxlength="8"></label>
        <button class="btn primary" onclick="A.savePin()">저장</button>${has ? '<button class="btn danger" onclick="A.savePin(1)">잠금 해제 (현재 비밀번호 필요)</button>' : ''}
        <small class="muted">비밀번호를 잊으면 앱 데이터를 지워야 해요. 백업을 꼭 해 두세요.</small></div>`);
    },
    savePin(remove) {
      const st = S.settings.lock;
      if (st.pinHash && C.sha256('ledger:' + val('pin-old')) !== st.pinHash) return toast('현재 비밀번호가 맞지 않아요');
      if (remove) { st.pinHash = ''; st.bio = false; save(); closeSheet(); render(); return toast('잠금을 해제했어요'); }
      const p = val('pin-new'); if (!/^\d{4,8}$/.test(p)) return toast('숫자 4~8자리로 입력해 주세요'); if (p !== val('pin-new2')) return toast('확인 비밀번호가 달라요');
      st.pinHash = C.sha256('ledger:' + p); save(); closeSheet(); render(); toast('비밀번호를 설정했어요');
    },
    async toggleBio(on) {
      if (on && !S.settings.lock.pinHash) { toast('먼저 비밀번호를 설정해 주세요'); render(); return; }
      if (on) { const r = await nativeAsync('biometric', '지문 확인'); if (!r.ok) { toast(r.error === 'unsupported' ? '이 기기에서는 지문 잠금을 쓸 수 없어요' : '지문 확인에 실패했어요'); render(); return; } }
      S.settings.lock.bio = on; save(); render();
    },

    // 자동 기록
    async toggleAuto(kind, on) {
      S.settings.autoRecord[kind] = on; save();
      if (on && HAS_NATIVE) {
        if (kind === 'sms') nativeSync('requestSms');
        else if (!permStatus().noti) { toast('알림 접근 설정에서 가계부를 허용해 주세요'); nativeSync('openNotiSettings'); }
      }
      render();
    },
    sheetAuto() {
      const un = S.unparsed || [];
      sheet('자동 기록', `<div class="stack">
        <label class="f"><span>결제 문자를 붙여넣어 인식해 보기</span><textarea class="in-f" id="sms-text" rows="4" placeholder="[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)12/03 14:22 스타벅스"></textarea></label>
        <div class="btns"><button class="btn" onclick="A.parseTest()">인식 확인</button><button class="btn primary" onclick="A.parseAdd()">거래로 등록</button></div>
        <div id="parse-out"></div>
        <small class="muted">같은 결제가 문자와 앱 알림으로 함께 오면 한 번만 기록해요. 취소 문자가 오면 원래 결제를 찾아 취소 처리해요.</small>
        <div class="sec-title"><span>인식하지 못한 메시지 ${un.length}</span>${un.length ? '<button class="link" onclick="A.clearUnparsed()">비우기</button>' : ''}</div>
        <div class="card tight">${un.slice().reverse().map((u, i) => `<div class="tx"><div class="t"><small>${new Date(u.ts).toLocaleString('ko-KR')} · ${u.src === 'sms' ? '문자' : '알림'}</small><span style="white-space:pre-wrap;font-size:13px">${esc(u.text.slice(0, 160))}</span></div></div>`).join('') || '<div class="empty">없음</div>'}</div></div>`);
    },
    parseTest() {
      const p = P.parse(val('sms-text'), new Date());
      $('parse-out').innerHTML = p ? `<div class="card kv"><div><span class="muted">기관</span><b>${esc(p.issuer)} ${p.kind === 'card' ? '카드' : '은행'}</b></div><div><span class="muted">구분</span><b>${p.cancel ? '취소' : p.dir === 'in' ? '입금' : '지출'}</b></div><div><span class="muted">금액</span><b class="num">${won(p.amount)}</b></div><div><span class="muted">일시</span><b>${p.date} ${p.time}</b></div><div><span class="muted">상호</span><b>${esc(p.merchant || '-')}</b></div><div><span class="muted">항목 추천</span><b>${esc(C.guessCategory(S, p.merchant) || '기타')}</b></div></div>` : '<div class="card exp">결제·입출금 문자로 인식하지 못했어요</div>';
    },
    parseAdd() {
      const p = P.parse(val('sms-text'), new Date()); if (!p) return A.parseTest();
      const r = C.applyParsed(S, p, 'sms'); save(); checkBudget(); render();
      const msg = { added: '거래로 등록했어요', duplicate: '이미 등록된 결제예요 (중복 방지)', cancelled: '원래 결제를 찾아 취소 처리했어요', 'cancel-unmatched': '취소 기록을 남겼어요 (원래 결제를 찾지 못함)' }[r.status] || '등록하지 않았어요';
      toast(msg); A.sheetAuto();
    },
    clearUnparsed() { S.unparsed = []; save(); A.sheetAuto(); },
    sheetReview() {
      const list = S.tx.filter(t => t.review && !t.cancelled);
      if (!list.length) { closeSheet(); return toast('확인할 거래가 없어요'); }
      sheet('자동 기록 분류 확인', `<div class="stack"><small class="muted">처음 보는 상호명이라 '기타'로 기록했어요. 항목을 고르면 다음부터 같은 상호는 자동으로 분류돼요.</small>${list.map(t => { const cats = t.type === 'in' ? S.cats.in : S.cats.out; return `<div class="card"><div class="row"><b>${esc(t.merchant || '(상호 없음)')}</b><span class="num">${won(t.amount)}</span></div><small class="muted">${t.date} ${t.time || ''} · ${esc(accName(t.acct))}</small><select class="in-f" style="margin-top:8px" onchange="A.reviewSet('${t.id}',this.value)"><option value="">항목 선택</option>${cats.map(c => `<option ${c === t.cat ? 'selected' : ''}>${esc(c)}</option>`).join('')}</select></div>`; }).join('')}<button class="btn" onclick="A.reviewAllOk()">지금 분류대로 모두 확인</button></div>`);
    },
    reviewSet(id, cat) { const t = S.tx.find(x => x.id === id); if (!t || !cat) return; t.cat = cat; t.review = false; C.learn(S, t.merchant, cat);
      // 같은 상호의 다른 미확인 거래도 함께 분류
      S.tx.forEach(x => { if (x.review && C.normMerchant(x.merchant) === C.normMerchant(t.merchant)) { x.cat = cat; x.review = false; } });
      save(); render(); A.sheetReview(); },
    reviewAllOk() { S.tx.forEach(t => { if (t.review) t.review = false; }); save(); closeSheet(); render(); },

    // 분류 관리
    sheetCats(kind) {
      const list = S.cats[kind];
      sheet(kind === 'in' ? '수입 항목' : '지출 항목', `<div class="stack"><div class="card tight">${list.map((c, i) => `<div class="check"><input class="in-f" id="cat-${i}" value="${esc(c)}" style="flex:1"><button class="mini-btn" onclick="A.catRename('${kind}',${i})" aria-label="이름 저장">✓</button><button class="mini-btn" onclick="A.catDel('${kind}',${i})" aria-label="삭제">✕</button></div>`).join('')}</div>
        <div class="row" style="gap:6px"><input class="in-f" id="cat-new" placeholder="새 항목 이름"><button class="btn" onclick="A.catAdd('${kind}')">추가</button></div>
        <small class="muted">이름을 바꾸면 기존 거래·예산·자동 분류 규칙도 함께 바뀌어요.</small></div>`);
    },
    catAdd(kind) { const n = val('cat-new').trim(); if (!n) return; if (S.cats.out.includes(n) || S.cats.in.includes(n)) return toast('이미 있는 항목이에요'); S.cats[kind].push(n); save(); A.sheetCats(kind); },
    catRename(kind, i) {
      const old = S.cats[kind][i], n = val('cat-' + i).trim(); if (!n || n === old) return; if (S.cats.out.includes(n) || S.cats.in.includes(n)) return toast('이미 있는 항목이에요');
      S.cats[kind][i] = n; S.tx.forEach(t => { if (t.cat === old) t.cat = n; }); S.fixed.forEach(f => { if (f.cat === old) f.cat = n; });
      Object.keys(S.rules).forEach(k => { if (S.rules[k] === old) S.rules[k] = n; }); if (S.budgets.cats[old] != null) { S.budgets.cats[n] = S.budgets.cats[old]; delete S.budgets.cats[old]; }
      save(); render(); A.sheetCats(kind); toast('이름을 바꿨어요');
    },
    catDel(kind, i) {
      const c = S.cats[kind][i]; const n = S.tx.filter(t => t.cat === c).length; const fallback = kind === 'in' ? '기타수입' : '기타';
      if (c === fallback) return toast(`'${fallback}' 항목은 지울 수 없어요`);
      ask(n ? `'${c}' 항목을 지우면 거래 ${n}건이 '${fallback}'(으)로 옮겨져요.` : `'${c}' 항목을 지울까요?`, '삭제', () => {
        S.cats[kind].splice(i, 1); if (!S.cats[kind].includes(fallback)) S.cats[kind].push(fallback);
        S.tx.forEach(t => { if (t.cat === c) t.cat = fallback; }); S.fixed.forEach(f => { if (f.cat === c) f.cat = fallback; });
        Object.keys(S.rules).forEach(k => { if (S.rules[k] === c) delete S.rules[k]; }); delete S.budgets.cats[c];
        save(); render(); A.sheetCats(kind);
      }, true);
    },
    sheetRules() {
      const e = Object.entries(S.rules);
      sheet('자동 분류 규칙', `<div class="stack"><small class="muted">상호명별로 마지막에 고른 항목을 기억해요.</small><div class="card tight">${e.map(([k, v]) => `<div class="check"><span>${esc(k)} → <b>${esc(v)}</b></span><button class="mini-btn" onclick="A.ruleDel('${encodeURIComponent(k)}')" aria-label="삭제">✕</button></div>`).join('') || '<div class="empty">아직 없어요</div>'}</div></div>`);
    },
    ruleDel(k) { delete S.rules[decodeURIComponent(k)]; save(); A.sheetRules(); },

    // 백업·복원·엑셀
    async backup() {
      const copy = JSON.parse(JSON.stringify(S)); copy.settings.kiwoom.secretKey = ''; copy.settings.kiwoom.appKey = ''; // 키는 백업에서 제외
      const name = '가계부백업_' + today().replace(/-/g, '') + '.json'; const txt = JSON.stringify(copy);
      await saveFile(name, 'application/json', b64utf8(txt), txt);
    },
    async restore() {
      const r = await pickFile('application/json');
      if (!r || !r.ok) { if (r && r.error && r.error !== 'cancel') toast('파일을 읽지 못했어요'); return; }
      let d; try { d = JSON.parse(r.text); } catch (e) { return toast('백업 파일 형식이 아니에요'); }
      if (!C.validateBackup(d)) return toast('가계부 백업 파일이 아니에요');
      ask(`백업(거래 ${d.tx.length}건)으로 현재 데이터를 바꿀까요? 지금 데이터는 사라져요.`, '복원', () => {
        const keep = S.settings.kiwoom; S = C.migrate(d); S.settings.kiwoom = { ...S.settings.kiwoom, appKey: keep.appKey, secretKey: keep.secretKey };
        save(); render(); toast('복원했어요');
      }, true);
    },
    async excel() {
      const u8 = X.build(excelSheets());
      await saveFile('가계부_' + today().replace(/-/g, '') + '.xlsx', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', X.toBase64(u8), null, u8);
    },

    // 키움증권
    sheetKiwoom() {
      const k = S.settings.kiwoom; const brokers = S.accounts.filter(a => a.kind === 'broker');
      sheet('키움증권 조회 연동', `<div class="stack">
        <small class="muted">키움 REST API의 앱키·시크릿키로 계좌 잔고·보유종목·현재가를 조회해요. 주문 기능은 없어요. 키는 이 휴대폰에만 저장되고 백업 파일에는 넣지 않아요.</small>
        <label class="f"><span>앱키 (App Key)</span><input class="in-f" id="k-app" value="${esc(k.appKey)}" autocomplete="off"></label>
        <label class="f"><span>시크릿키 (Secret Key)</span><input class="in-f" type="password" id="k-sec" value="${esc(k.secretKey)}" autocomplete="off"></label>
        <div class="check"><span>모의투자 서버 사용</span><label class="switch"><input type="checkbox" id="k-mock" ${k.mock ? 'checked' : ''}><span></span></label></div>
        <label class="f"><span>연결할 증권계좌 (앱 안의 계좌)</span><select class="in-f" id="k-acct">${brokers.map(a => `<option value="${a.id}" ${a.id === k.broker ? 'selected' : ''}>${esc(a.name)}</option>`).join('') || '<option value="">증권계좌를 먼저 추가해 주세요</option>'}</select></label>
        <button class="btn primary" onclick="A.kiwoomSave()">저장</button>
        <div class="btns"><button class="btn" onclick="A.kiwoomRun('token')">연결 확인</button><button class="btn" onclick="A.kiwoomRun('balance')">잔고 조회</button><button class="btn" onclick="A.kiwoomRun('price')">현재가 갱신</button></div>
        <div id="k-out"></div>
        <small class="muted">키움 API 사용 신청과 IP 등록이 필요할 수 있어요. 실제 계정으로는 아직 검증하지 못한 기능이에요.</small></div>`);
    },
    kiwoomSave() { const k = S.settings.kiwoom; k.appKey = val('k-app').trim(); k.secretKey = val('k-sec').trim(); k.mock = checked('k-mock'); k.broker = val('k-acct'); k.token = ''; save(); toast('저장했어요'); },
    async kiwoomRun(what) {
      A.kiwoomSave(); const out = $('k-out'); out.innerHTML = '<div class="card muted">조회 중…</div>';
      try {
        if (what === 'token') { await Kiwoom.token(true); out.innerHTML = '<div class="card inc">연결에 성공했어요</div>'; return; }
        if (what === 'price') { const n = await Kiwoom.refreshPrices(); save(); render(); A.sheetKiwoom(); $('k-out').innerHTML = `<div class="card">현재가 ${n}종목을 갱신했어요</div>`; return; }
        const r = await Kiwoom.balance(); kiwoomBalanceView(r);
      } catch (e) { out.innerHTML = `<div class="card exp">${esc(e.message || String(e))}</div>`; }
    },
    kiwoomImport() {
      const r = A._kw; if (!r) return; const acctId = S.settings.kiwoom.broker; if (!acctId) return toast('연결할 증권계좌를 골라 주세요');
      const pf = C.portfolio(S).holdings; let n = 0;
      r.holdings.forEach(h => {
        const mine = pf.find(p => p.key === h.code || p.name === h.name); const have = mine ? mine.qty : 0;
        if (h.qty > have) { S.trades.push({ id: C.uid(), date: today(), acct: acctId, code: h.code, name: h.name, side: 'buy', qty: h.qty - have, price: h.avg || h.price, fee: 0, tax: 0, opening: true }); n++; }
        if (h.price) S.prices[h.code || h.name] = { price: h.price, at: today(), src: '키움' };
      });
      save(); render(); toast(n ? `${n}종목을 기초 보유로 추가했어요` : '추가할 종목이 없어요'); A.sheetKiwoom();
    },
    kiwoomCash() {
      const r = A._kw; const id = S.settings.kiwoom.broker; const a = acc(id); if (!r || !a || r.cash == null) return;
      const diff = r.cash - (C.balances(S)[id] || 0); a.open = (Number(a.open) || 0) + diff; save(); render(); toast('예수금을 키움 잔고에 맞췄어요');
    }
  };

  // ---------- 드래그로 순서 변경 ----------
  function enableDrag(containerId, listKey) {
    const box = $(containerId); if (!box) return;
    box.querySelectorAll('.grab').forEach(handle => {
      handle.addEventListener('pointerdown', e => {
        e.preventDefault(); const item = handle.closest('.item'); item.classList.add('dragging'); handle.setPointerCapture(e.pointerId);
        const move = ev => {
          const after = [...box.querySelectorAll('.item:not(.dragging)')].find(el => { const r = el.getBoundingClientRect(); return ev.clientY < r.top + r.height / 2; });
          if (after) box.insertBefore(item, after); else box.appendChild(item);
        };
        const up = () => {
          handle.removeEventListener('pointermove', move); handle.removeEventListener('pointerup', up); handle.removeEventListener('pointercancel', up);
          item.classList.remove('dragging');
          const order = [...box.querySelectorAll('.item')].map(el => el.dataset.id);
          S.settings[listKey].sort((a, b) => order.indexOf(a.id) - order.indexOf(b.id)); save(); render();
        };
        handle.addEventListener('pointermove', move); handle.addEventListener('pointerup', up); handle.addEventListener('pointercancel', up);
      });
    });
  }

  // ---------- 파일 ----------
  function b64utf8(s) { return X.toBase64(new TextEncoder().encode(s)); }
  async function saveFile(name, mime, b64, text, u8) {
    if (HAS_NATIVE) { const r = await nativeAsync('saveFile', name, mime, b64); toast(r.ok ? '저장했어요' : r.error === 'cancel' ? '저장을 취소했어요' : '저장하지 못했어요'); return; }
    try { const blob = new Blob([u8 || text], { type: mime }); const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = name; document.body.appendChild(a); a.click(); a.remove(); toast('파일을 내려받았어요'); }
    catch (e) { toast('이 환경에서는 파일을 저장할 수 없어요'); }
  }
  function pickFile(mime) {
    if (HAS_NATIVE) return nativeAsync('openFile', mime);
    return new Promise(res => { const i = document.createElement('input'); i.type = 'file'; i.accept = '.json,application/json'; i.onchange = async () => { const f = i.files[0]; if (!f) return res({ ok: false, error: 'cancel' }); res({ ok: true, text: await f.text() }); }; i.click(); });
  }
  function excelSheets() {
    const typeName = { in: '수입', out: '지출', transfer: '이체' };
    const tx = sortTx(S.tx).reverse();
    const nw = C.netWorth(S); const inv = C.investSummary(S);
    return [
      { name: '거래내역', widths: [12, 7, 7, 14, 22, 16, 16, 20, 10], rows: [['날짜', '시간', '유형', '항목', '상호명·내용', '결제·입금수단', '받는 계좌', '메모', '상태', '금액'], ...tx.map(t => [t.date, t.time || '', typeName[t.type], t.type === 'transfer' ? '' : t.cat, t.merchant, accName(t.acct), t.type === 'transfer' ? accName(t.toAcct) : '', t.memo, t.isCancel ? '취소 알림' : t.cancelled ? '취소됨' : '', t.amount])] },
      { name: '월별 요약', widths: [10, 14, 14, 14], rows: [['월', '수입', '지출', '수입-지출'], ...C.series(S, 'month', (tx[0] || { date: today() }).date, today()).map(m => [m.k, m.inc, m.out, m.inc - m.out])] },
      { name: '자산·부채', widths: [20, 10, 16], rows: [['계좌', '종류', '잔액'], ...nw.rows.map(r => [r.name, C.ACCOUNT_KINDS[r.kind].name + (r.liability ? '(부채)' : ''), r.v]), ['주식 평가액', '투자', nw.stockEval], ['총자산', '', nw.assets], ['총부채', '', nw.debts], ['순자산', '', nw.net]] },
      { name: '보유종목', widths: [18, 10, 10, 12, 12, 14, 14], rows: [['종목명', '코드', '수량', '평균매입가', '현재가', '평가금액', '평가손익'], ...inv.holdings.map(h => [h.name, h.code, h.qty, Math.round(h.avg), h.price, Math.round(h.ev), Math.round(h.pl)]), [], ['투자원금', '', '', '', '', inv.principal], ['예수금', '', '', '', '', inv.cash], ['실현손익', '', '', '', '', Math.round(inv.realizedPL)], ['배당(세후)', '', '', '', '', inv.divNet]] },
      { name: '매매내역', widths: [12, 18, 10, 7, 10, 12, 10, 10, 16], rows: [['날짜', '종목명', '코드', '구분', '수량', '단가', '수수료', '세금', '증권계좌'], ...S.trades.slice().sort((a, b) => a.date.localeCompare(b.date)).map(t => [t.opening ? '기초보유' : t.date, t.name, t.code, t.side === 'buy' ? '매수' : '매도', t.qty, t.price, t.fee || 0, t.tax || 0, accName(t.acct)])] },
      { name: '배당금', widths: [12, 18, 12, 10, 16], rows: [['날짜', '종목명', '세전', '세금', '입금계좌'], ...S.dividends.map(d => [d.date, d.name, d.amount, d.tax || 0, accName(d.acct)])] },
      { name: '고정지출', widths: [18, 12, 8, 14, 12], rows: [['이름', '금액', '유형', '주기', '항목'], ...S.fixed.map(f => [f.name, f.amount, typeName[f.type], cycleName(f), f.cat])] }
    ];
  }

  // ---------- 키움증권 REST API (조회 전용) ----------
  // 문서 기준 엔드포인트. 실제 계정으로 검증되지 않았으므로 응답 필드는 넓게 해석한다.
  const Kiwoom = {
    host() { return S.settings.kiwoom.mock ? 'https://mockapi.kiwoom.com' : 'https://api.kiwoom.com'; },
    async http(path, body, headers) {
      if (!HAS_NATIVE) throw new Error('휴대폰 앱에서만 조회할 수 있어요');
      const r = await nativeAsync('http', 'POST', this.host() + path, JSON.stringify({ 'Content-Type': 'application/json;charset=UTF-8', ...(headers || {}) }), JSON.stringify(body));
      if (!r.ok) throw new Error('네트워크 오류: ' + (r.error || ''));
      let j; try { j = JSON.parse(r.body); } catch (e) { throw new Error('응답을 해석하지 못했어요 (HTTP ' + r.status + ')'); }
      if (r.status >= 400 || (j.return_code != null && Number(j.return_code) !== 0)) throw new Error('키움 오류: ' + (j.return_msg || j.message || ('HTTP ' + r.status)));
      return j;
    },
    async token(force) {
      const k = S.settings.kiwoom; if (!k.appKey || !k.secretKey) throw new Error('앱키와 시크릿키를 입력해 주세요');
      if (!force && k.token && k.tokenExp && Date.now() < k.tokenExp) return k.token;
      const j = await this.http('/oauth2/token', { grant_type: 'client_credentials', appkey: k.appKey, secretkey: k.secretKey });
      if (!j.token) throw new Error('토큰을 받지 못했어요');
      k.token = j.token; k.tokenExp = Date.now() + 20 * 3600 * 1000; save(); return j.token;
    },
    async call(apiId, path, body) { const t = await this.token(); return this.http(path, body, { 'api-id': apiId, authorization: 'Bearer ' + t }); },
    n(v) { if (v == null) return 0; const x = Number(String(v).replace(/[^\d.\-]/g, '')); return Math.abs(x) || 0; },
    async balance() {
      const j = await this.call('kt00018', '/api/dostk/acnt', { qry_tp: '1', dmst_stex_tp: 'KRX' });
      const list = j.acnt_evlt_remn_indv_tot || j.output || [];
      const holdings = list.map(x => ({ code: String(x.stk_cd || '').replace(/^A/, ''), name: x.stk_nm || '', qty: this.n(x.rmnd_qty), avg: this.n(x.pur_pric), price: this.n(x.cur_prc), ev: this.n(x.evlt_amt) })).filter(h => h.qty > 0);
      let cash = null;
      try { const d = await this.call('kt00001', '/api/dostk/acnt', { qry_tp: '3' }); cash = this.n(d.entr != null ? d.entr : d.d2_entra); } catch (e) { /* 예수금 조회 실패 시 생략 */ }
      return { holdings, cash, total: this.n(j.tot_evlt_amt) };
    },
    async refreshPrices() {
      const hs = C.portfolio(S).holdings.filter(h => /^\d{6}$/.test(h.code)); let n = 0;
      for (const h of hs) { const j = await this.call('ka10001', '/api/dostk/stkinfo', { stk_cd: h.code }); const p = this.n(j.cur_prc); if (p) { S.prices[h.key] = { price: p, at: today(), src: '키움' }; n++; } }
      if (!hs.length) throw new Error('6자리 종목코드가 입력된 보유종목이 없어요');
      return n;
    }
  };
  function kiwoomBalanceView(r) {
    A._kw = r; const pf = C.portfolio(S).holdings; const id = S.settings.kiwoom.broker; const myCash = id ? (C.balances(S)[id] || 0) : null;
    $('k-out').innerHTML = `<div class="card"><b>키움 잔고</b>${r.holdings.map(h => { const m = pf.find(p => p.key === h.code || p.name === h.name); return `<div class="row" style="padding:6px 0;border-bottom:1px solid var(--line);font-size:13px"><span>${esc(h.name)} <small class="muted">${h.code}</small><br><small class="muted">키움 ${won(h.qty)}주 · 앱 ${m ? won(m.qty) : 0}주</small></span><b class="num">${won(h.price)}</b></div>`; }).join('') || '<div class="empty">보유종목 없음</div>'}
      ${r.cash != null ? `<div class="row" style="padding-top:8px"><span>예수금 (키움 / 앱)</span><b class="num">${won(r.cash)} / ${myCash != null ? won(myCash) : '-'}</b></div>` : ''}
      <div class="btns" style="margin-top:10px"><button class="btn small" onclick="A.kiwoomImport()">부족한 보유종목 추가·현재가 반영</button>${r.cash != null && id ? '<button class="btn small" onclick="A.kiwoomCash()">예수금 맞추기</button>' : ''}</div></div>`;
  }

  // ---------- 권한·알림·위젯 ----------
  function permStatus() { try { return JSON.parse(nativeSync('permStatus') || '{}'); } catch (e) { return {}; } }
  function checkBudget() {
    if (!S.settings.budgetAlert) return;
    const al = C.budgetAlerts(S, C.monthOf(today())); if (!al.length) return; save();
    al.forEach(a => { const msg = `${a.label} ${Math.round(a.rate * 100)}% 사용${a.level >= 1 ? ' (초과)' : ''}`; if (HAS_NATIVE) nativeSync('notify', '예산 알림', msg); else toast(msg); });
  }
  function updateWidget() {
    if (!HAS_NATIVE) return;
    const ym = C.monthOf(today()); const m = C.sumMonth(S, ym), d = C.sumRange(S, today(), today()), bs = C.budgetStatus(S, ym);
    nativeSync('widget', JSON.stringify({ month: +ym.slice(5), out: won(m.out), today: won(d.out), budget: bs.total ? (bs.remain >= 0 ? '남은 예산 ' + won(bs.remain) + '원' : '예산 ' + won(-bs.remain) + '원 초과') : '예산 미설정' }));
  }

  // 문자·알림 수신 대기열 처리
  function processPending() {
    if (!HAS_NATIVE) return;
    let arr = []; try { arr = JSON.parse(nativeSync('pullPending') || '[]'); } catch (e) { arr = []; }
    if (!arr.length) return;
    let added = 0, cancelled = 0;
    S.unparsed = S.unparsed || [];
    S.autoLog = S.autoLog || {};
    const log = (m, result) => { S.autoLog[m.src === 'noti' ? 'noti' : 'sms'] = { ts: m.ts || Date.now(), result, pkg: m.pkg || '', text: String(m.text || '').slice(0, 120) }; };
    for (const m of arr) {
      if (m.src === 'sms' && !S.settings.autoRecord.sms) { log(m, 'off'); continue; }
      if (m.src === 'noti' && !S.settings.autoRecord.noti) { log(m, 'off'); continue; }
      const p = P.parse(m.text, new Date(m.ts || Date.now()));
      if (!p) { log(m, 'fail'); if (/\d[\d,]*\s*원/.test(m.text) && /승인|결제|입금|출금|취소/.test(m.text)) { S.unparsed.push({ text: m.text, ts: m.ts, src: m.src }); S.unparsed = S.unparsed.slice(-30); } continue; }
      const r = C.applyParsed(S, p, m.src);
      log(m, r.status === 'added' ? 'added' : r.status === 'cancelled' || r.status === 'cancel-unmatched' ? 'cancel' : r.status === 'duplicate' ? 'dup' : 'ignored');
      if (r.status === 'added') added++; else if (r.status === 'cancelled' || r.status === 'cancel-unmatched') cancelled++;
    }
    save(); checkBudget();
    if (added || cancelled) toast(`자동 기록 ${added}건${cancelled ? ', 결제 취소 ' + cancelled + '건' : ''}`);
  }

  // 앱 시작·복귀 시 처리
  // 결제처럼 보이는데 형식을 모르는 문자는 '인식하지 못한 메시지'에 남겨 규칙 추가에 쓰기
  function keepUnparsed(msgs) {
    let unk = 0; S.unparsed = S.unparsed || [];
    msgs.forEach(m => { if (P.parse(m.text, new Date(m.ts || Date.now()))) return; unk++; if (!S.unparsed.some(u => u.text === m.text)) S.unparsed.push({ text: m.text, ts: m.ts, src: 'sms' }); });
    S.unparsed = S.unparsed.slice(-30); return unk;
  }
  // 앱을 열 때 지난 확인 이후 문자함(SMS + 긴 문자 MMS)의 카드 결제를 자동 등록.
  // 수신 즉시 기록되지 않는 긴 문자(LMS)·놓친 문자를 채움. 권한 요청은 하지 않음(이미 허용된 경우만).
  let scanBusy = false, scanAt = 0;
  async function catchUpSms() {
    if (!HAS_NATIVE || scanBusy || !S.settings.autoRecord.sms || Date.now() - scanAt < 60000) return;
    if (!permStatus().read) return;
    scanBusy = true; scanAt = Date.now();
    try {
      const now = Date.now(); const monthStart = new Date(new Date().getFullYear(), new Date().getMonth(), 1).getTime();
      const from = Math.max(S.autoScan ? S.autoScan - 10 * 60000 : monthStart, now - 35 * 86400000);
      const r = await nativeAsync('readSms', String(from), String(now));
      if (!r || !r.ok) return;
      const msgs = r.msgs || []; keepUnparsed(msgs);
      const items = C.planSmsImportAll(S, msgs, P.parse, '', '');
      items.forEach(i => { i.checked = i.status === 'new'; });  // 직접 입력과 비슷한 건·이미 등록된 건은 넣지 않음
      const res = C.importPlannedAll(S, items, 'sms');
      S.autoScan = now; S.autoLog = S.autoLog || {}; S.autoLog.scan = { ts: now, added: res.added, cancelled: res.cancelled, skipped: items.filter(i => !i.checked).length };
      save();
      if (res.added || res.cancelled) {
        checkBudget(); if (!$('layer').innerHTML) render();
        toast(`문자함에서 ${res.added}건 자동 기록${res.cancelled ? ', 취소 ' + res.cancelled + '건' : ''}${res.newCards ? ', 카드 ' + res.newCards + '장 추가' : ''}`);
      }
    } catch (e) { /* 다음 실행 때 다시 시도 */ } finally { scanBusy = false; }
  }
  function housekeeping() {
    setTimeout(catchUpSms, 300);
    const added = C.applyFixed(S, today());
    const ym = C.monthOf(today()); C.recordSnapshot(S, ym);
    // 지난달 기록이 없으면(앱을 안 연 달) 지난달 말 시점으로 추정 기록하지 않고 비워 둔다
    processPending(); save();
    if (added.length) { toast(`고정지출 ${added.length}건을 자동 기록했어요`); checkBudget(); }
  }

  // ---------- 잠금 ----------
  let locked = false, pinBuf = '';
  function showLock() {
    if (!S.settings.lock.pinHash) return; locked = true; pinBuf = '';
    const el = document.createElement('div'); el.className = 'lock'; el.id = 'lock';
    document.body.appendChild(el); drawLock();
    if (S.settings.lock.bio) setTimeout(() => A.bioUnlock(), 300);
  }
  function drawLock(msg) {
    const el = $('lock'); if (!el) return;
    el.innerHTML = `<b class="hd" style="font-size:24px">가계부</b><span class="muted">${msg || '비밀번호를 입력해 주세요'}</span><div class="dots">${[0, 1, 2, 3, 4, 5, 6, 7].slice(0, Math.max(4, pinBuf.length)).map(i => `<i class="${i < pinBuf.length ? 'on' : ''}"></i>`).join('')}</div>
      <div class="pad">${[1, 2, 3, 4, 5, 6, 7, 8, 9].map(n => `<button onclick="A.pin('${n}')">${n}</button>`).join('')}<button class="fn" onclick="A.bioUnlock()" ${S.settings.lock.bio ? '' : 'style="visibility:hidden"'} aria-label="지문">${icon('finger', 28)}</button><button onclick="A.pin('0')">0</button><button class="fn" onclick="A.pin('del')">지우기</button></div>
      <button class="link" onclick="A.pin('ok')">확인</button>`;
  }
  A.pin = k => {
    if (k === 'del') pinBuf = pinBuf.slice(0, -1);
    else if (k === 'ok') { tryPin(true); return; }
    else if (pinBuf.length < 8) pinBuf += k;
    drawLock(); tryPin(false);
  };
  function tryPin(explicit) {
    if (pinBuf.length < 4) { if (explicit) drawLock('4자리 이상 입력해 주세요'); return; }
    if (C.sha256('ledger:' + pinBuf) === S.settings.lock.pinHash) unlock();
    else if (explicit || pinBuf.length === 8) { pinBuf = ''; drawLock('비밀번호가 맞지 않아요'); }
  }
  A.bioUnlock = async () => { const r = await nativeAsync('biometric', '잠금 해제'); if (r.ok) unlock(); };
  function unlock() { locked = false; pinBuf = ''; const el = $('lock'); if (el) el.remove(); if (A._clipWait && !$('layer').innerHTML) { const w = A._clipWait; A._clipWait = null; setTimeout(() => window.App.onClip(w), 300); } }

  // ---------- 네이티브에서 호출 ----------
  window.App = {
    cb(id, json) { const f = cbs[id]; if (!f) return; delete cbs[id]; let r; try { r = typeof json === 'string' ? JSON.parse(json) : json; } catch (e) { r = { ok: false, error: 'parse' }; } f(r); },
    back() { if (locked) return false; return A.back(); },
    onPerm(kind, ok, blocked) {
      if (kind !== 'sms') return;
      if (ok) { toast('결제 문자가 오면 자동으로 기록해요'); if (!$('layer').innerHTML) render(); }
      else if (blocked) sheet('문자 권한 필요', `<div class="stack"><p style="margin:0">문자 권한이 막혀 있어요. 앱 설정 &gt; 권한 &gt; SMS에서 허용해 주세요.</p><button class="btn primary" onclick="A.openAppSettings()">앱 설정 열기</button></div>`);
      else toast('문자 권한을 허용해야 자동 기록돼요');
    },
    onResume(awayMs) {
      if (S.settings.lock.pinHash && !locked && awayMs > 30000) showLock();
      housekeeping(); if (!$('layer').innerHTML) render();
    },
    onClip(text) {
      if (!S.settings.autoRecord.clip || !text) return;
      if (locked || $('layer').innerHTML) { A._clipWait = text; return; }  // 잠금·다른 창이 닫힌 뒤 처리
      A.clipReview(text);
    },
    onPending() { processPending(); if (!$('layer').innerHTML) render(); },
    quickAdd() { if (!locked) A.newTx(today()); else setTimeout(() => window.App.quickAdd(), 800); }
  };

  // ---------- 브라우저 미리보기용 예시 데이터 (휴대폰 앱에서는 사용하지 않음) ----------
  function seedDemo() {
    const t = today(); const ym = C.monthOf(t); const pm = C.addMonths(ym, -1);
    S.accounts.push({ id: 'bank', name: '국민은행 (예시)', kind: 'bank', open: 2400000 }, { id: 'card1', name: '신한카드 (예시)', kind: 'card', open: 0, payDay: 14, startDay: 1, last4: '1234' }, { id: 'sav', name: '청년적금 (예시)', kind: 'saving', open: 6000000 }, { id: 'kw', name: '키움증권 (예시)', kind: 'broker', open: 0 }, { id: 'loan1', name: '신용대출 (예시)', kind: 'loan', open: 8000000, rate: '4.9' });
    S.settings.kiwoom.broker = 'kw';
    const add = (d, type, amount, cat, merchant, acct, extra) => S.tx.push({ id: C.uid(), date: d, type, amount, cat, merchant, acct, toAcct: '', memo: '', src: 'manual', ...(extra || {}) });
    add(pm + '-25', 'in', 3850000, '급여', '(주)한빛 급여', 'bank');
    add(pm + '-26', 'transfer', 3000000, '이체', '증권계좌 입금', 'bank', { toAcct: 'kw' });
    const shops = [['식비', '김밥천국'], ['카페·간식', '스타벅스 역삼점'], ['교통', '카카오T'], ['쇼핑', '쿠팡'], ['식비', '배달의민족'], ['생활', '다이소'], ['식비', '이마트 성수점']];
    let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    for (let back = 40; back >= 0; back--) { const d = C.addDays(t, -back); const n = Math.floor(rnd() * 3); for (let i = 0; i < n; i++) { const [c, m] = shops[Math.floor(rnd() * shops.length)]; add(d, 'out', Math.round((5000 + rnd() * 40000) / 100) * 100, c, m, 'card1', rnd() < .3 ? { src: 'sms', auto: true } : {}); } }
    shops.forEach(([c, m]) => C.learn(S, m, c));
    S.fixed.push({ id: 'fx1', name: 'SKT 휴대폰 요금', amount: 69000, type: 'out', cat: '통신', acct: 'card1', cycle: 'monthly', day: 15, start: pm + '-01', end: '', last: '' },
      { id: 'fx2', name: '넷플릭스', amount: 17000, type: 'out', cat: '구독', acct: 'card1', cycle: 'monthly', day: 18, start: pm + '-01', end: '', last: '' },
      { id: 'fx3', name: '청년적금 납입', amount: 500000, type: 'transfer', cat: '이체', acct: 'bank', toAcct: 'sav', cycle: 'monthly', day: 26, start: pm + '-01', end: '', last: '' });
    S.trades.push({ id: 'tr1', date: pm + '-27', acct: 'kw', code: '005930', name: '삼성전자', side: 'buy', qty: 20, price: 61200, fee: 180, tax: 0 },
      { id: 'tr2', date: pm + '-27', acct: 'kw', code: '000660', name: 'SK하이닉스', side: 'buy', qty: 5, price: 178000, fee: 130, tax: 0 },
      { id: 'tr3', date: pm + '-28', acct: 'kw', code: '069500', name: 'KODEX 200', side: 'buy', qty: 20, price: 38150, fee: 110, tax: 0 });
    S.prices['005930'] = { price: 74800, at: t, src: '예시' }; S.prices['000660'] = { price: 196500, at: t, src: '예시' }; S.prices['069500'] = { price: 41020, at: t, src: '예시' };
    S.dividends.push({ id: 'dv1', date: pm + '-20', acct: 'kw', code: '005930', name: '삼성전자', amount: 7220, tax: 1110 });
    S.budgets.total = 1500000; S.budgets.cats['식비'] = 400000; S.goals[ym] = 1.0;
    S.snapshots[pm] = { net: 0, assets: 0, debts: 0, invest: 2990000, principal: 3000000, at: pm + '-28' };
    C.applyFixed(S, t); const pmS = S.snapshots[pm]; const nw = C.netWorth(S); pmS.net = Math.round(nw.net * 0.97);
  }

  // ---------- 시작 ----------
  load();
  housekeeping();
  render();
  if (S.settings.lock.pinHash) showLock();
  if (window.matchMedia) matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { if (S.settings.theme === 'system') render(); });
  if (HAS_NATIVE && nativeSync('launchAction') === 'quick') setTimeout(() => window.App.quickAdd(), 200);
})();
