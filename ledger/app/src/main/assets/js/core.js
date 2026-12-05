/* 가계부 핵심 로직: 데이터 모델, 회계 계산, 자동 등록, 중복 방지.
 * UI와 분리된 순수 함수 위주로 작성해 Node에서 테스트할 수 있다. */
(function (root) {
  'use strict';

  const VERSION = 2;

  // ---------- 날짜 유틸 ----------
  const pad = n => String(n).padStart(2, '0');
  const ymd = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  const todayStr = () => ymd(new Date());
  const parseDate = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
  const daysInMonth = (y, m) => new Date(y, m, 0).getDate(); // m: 1~12
  const monthOf = s => s.slice(0, 7);
  const addMonths = (ym, n) => { let [y, m] = ym.split('-').map(Number); m += n; while (m > 12) { m -= 12; y++; } while (m < 1) { m += 12; y--; } return y + '-' + pad(m); };
  const clampDay = (ym, day) => { const [y, m] = ym.split('-').map(Number); return ym + '-' + pad(Math.min(day, daysInMonth(y, m))); };
  const addDays = (s, n) => { const d = parseDate(s); d.setDate(d.getDate() + n); return ymd(d); };
  // ISO 주(월요일 시작) 키
  function weekKey(s) {
    const d = parseDate(s); const day = (d.getDay() + 6) % 7; d.setDate(d.getDate() - day); return ymd(d);
  }

  let _seq = 0;
  const uid = () => Date.now().toString(36) + (_seq++).toString(36) + Math.random().toString(36).slice(2, 6);

  // ---------- 기본 데이터 ----------
  const MENU_DEFS = [
    { id: 'home', name: '홈', fixed: true },
    { id: 'calendar', name: '달력' },
    { id: 'list', name: '거래내역' },
    { id: 'stats', name: '통계' },
    { id: 'budget', name: '예산' },
    { id: 'fixed', name: '고정지출' },
    { id: 'assets', name: '자산' },
    { id: 'debts', name: '부채' },
    { id: 'invest', name: '주식투자' },
    { id: 'dividend', name: '배당금' },
    { id: 'cards', name: '카드 결제 예정' },
    { id: 'settings', name: '설정', fixed: true }
  ];
  const HOME_CARD_DEFS = [
    { id: 'week', name: '이번 주 날짜' },
    { id: 'balance', name: '이번 달 수입·지출' },
    { id: 'budget', name: '예산 사용률' },
    { id: 'networth', name: '순자산' },
    { id: 'invest', name: '주식투자 손익' },
    { id: 'today', name: '오늘 기록' },
    { id: 'upcoming', name: '곧 나갈 돈' },
    { id: 'recent', name: '최근 거래' }
  ];

  function defaults() {
    return {
      ver: VERSION,
      settings: {
        theme: 'system',
        shortcutName: '',
        lock: { pinHash: '', bio: false },
        menus: MENU_DEFS.map(m => ({ id: m.id, show: true })),
        bottom: ['home', 'calendar', 'invest', 'assets'],
        homeCards: HOME_CARD_DEFS.map(c => ({ id: c.id, show: true })),
        budgetAlert: true,
        autoRecord: { sms: true, noti: true, clip: true },
        kiwoom: { appKey: '', secretKey: '', mock: false, broker: '' }
      },
      cats: {
        out: ['식비', '카페·간식', '교통', '주거·관리', '통신', '구독', '쇼핑', '생활', '의료', '교육', '경조사', '여가', '보험', '이자', '기타'],
        in: ['급여', '상여', '부수입', '용돈', '환급', '이자수입', '기타수입']
      },
      accounts: [
        { id: 'cash', name: '현금', kind: 'cash', open: 0 }
      ],
      tx: [],
      fixed: [],
      budgets: { total: 0, months: {}, cats: {} },
      rules: {},
      trades: [],
      dividends: [],
      prices: {},
      goals: {},
      snapshots: {},
      seen: {},
      pending: [],
      alerts: {}
    };
  }

  const ACCOUNT_KINDS = {
    cash: { name: '현금', asset: true },
    bank: { name: '입출금', asset: true },
    deposit: { name: '예금', asset: true },
    saving: { name: '적금', asset: true },
    broker: { name: '증권계좌', asset: true },
    prepaid: { name: '선불·지역화폐', asset: true },
    etc: { name: '기타자산', asset: true },
    card: { name: '신용카드', asset: false },
    loan: { name: '대출', asset: false },
    debt: { name: '기타부채', asset: false }
  };
  const isLiability = acc => acc && ACCOUNT_KINDS[acc.kind] && !ACCOUNT_KINDS[acc.kind].asset;

  // ---------- 이전 버전(v0.1) 데이터 이전 ----------
  function migrate(raw) {
    if (!raw || typeof raw !== 'object') return defaults();
    if (raw.ver === VERSION) return normalize(raw);
    // v0.1: {tx:[{date,type:'수입'|'지출'|'이체',amount,name,cat,pay,memo}], assets, stocks, trades, fixed, budget, menus, dark, cats, rules}
    const s = defaults();
    const payAcc = {};
    const accFor = pay => {
      if (!pay) return 'cash';
      if (payAcc[pay]) return payAcc[pay];
      const kind = pay === '현금' ? 'cash' : pay === '신용카드' ? 'card' : 'bank';
      if (kind === 'cash') return (payAcc[pay] = 'cash');
      const a = { id: uid(), name: pay, kind, open: 0 };
      s.accounts.push(a); return (payAcc[pay] = a.id);
    };
    (raw.tx || []).forEach(x => {
      if (!x || !x.date || !(Number(x.amount) > 0)) return;
      const type = x.type === '수입' ? 'in' : x.type === '이체' ? 'transfer' : 'out';
      const cat = x.cat || (type === 'in' ? '기타수입' : '기타');
      if (x.cat === '배당금') { // 배당금은 투자수익으로 분리
        s.dividends.push({ id: uid(), date: x.date, acct: accFor(x.pay), code: '', name: x.name || '', amount: Number(x.amount), tax: 0 });
        return;
      }
      s.tx.push({ id: uid(), date: x.date, type, amount: Number(x.amount), cat, merchant: x.name || '', acct: accFor(x.pay), toAcct: '', memo: x.memo || '', src: 'manual' });
      const list = type === 'in' ? s.cats.in : s.cats.out;
      if (type !== 'transfer' && !list.includes(cat)) list.push(cat);
    });
    (raw.assets || []).forEach(a => {
      if (!a || !a.name) return;
      const kind = { '현금': 'cash', '은행': 'bank', '적금': 'saving', '증권 예수금': 'broker', '부채': 'debt' }[a.kind] || 'etc';
      s.accounts.push({ id: uid(), name: a.name, kind, open: Number(a.amount) || 0 });
    });
    (raw.trades || []).forEach(t => {
      if (!t || !t.name || !(t.qty > 0) || !(t.price > 0)) return;
      s.trades.push({ id: uid(), date: t.date || todayStr(), acct: '', code: '', name: t.name, side: t.side === '매도' ? 'sell' : 'buy', qty: Number(t.qty), price: Number(t.price), fee: Number(t.fee) || 0, tax: 0 });
    });
    // 수동 보유종목(매매기록 없이 입력된 것)은 기초 보유로 이전
    (raw.stocks || []).forEach(st => {
      if (!st || !st.name || !(st.qty > 0)) return;
      if (s.trades.some(t => t.name === st.name)) return;
      s.trades.push({ id: uid(), date: '2000-01-01', acct: '', code: '', name: st.name, side: 'buy', qty: Number(st.qty), price: Number(st.cost) || 0, fee: 0, tax: 0, opening: true });
      if (st.price) s.prices[st.name] = { price: Number(st.price), at: todayStr() };
    });
    (raw.fixed || []).forEach(f => {
      if (!f || !f.name || !(f.amount > 0)) return;
      s.fixed.push({ id: uid(), name: f.name, amount: Number(f.amount), type: 'out', cat: '기타', acct: 'cash', cycle: 'monthly', day: 1, start: todayStr(), end: '', last: '' });
    });
    if (raw.budget > 0) s.budgets.total = Number(raw.budget);
    if (Array.isArray(raw.cats)) raw.cats.forEach(c => { if (c && !s.cats.out.includes(c) && !s.cats.in.includes(c)) s.cats.out.push(c); });
    if (raw.rules && typeof raw.rules === 'object') s.rules = { ...raw.rules };
    if (raw.dark) s.settings.theme = 'dark';
    return s;
  }

  // 누락 필드 보완 (백업 복원·업데이트 대비)
  function normalize(d) {
    const base = defaults();
    const s = { ...base, ...d };
    s.settings = { ...base.settings, ...(d.settings || {}) };
    s.settings.lock = { ...base.settings.lock, ...((d.settings || {}).lock || {}) };
    s.settings.autoRecord = { ...base.settings.autoRecord, ...((d.settings || {}).autoRecord || {}) };
    s.settings.kiwoom = { ...base.settings.kiwoom, ...((d.settings || {}).kiwoom || {}) };
    // 메뉴 목록: 새로 추가된 메뉴는 뒤에 붙이고, 알 수 없는 항목은 제거
    const known = MENU_DEFS.map(m => m.id);
    const menus = (s.settings.menus || []).filter(m => m && known.includes(m.id));
    known.forEach(id => { if (!menus.some(m => m.id === id)) menus.push({ id, show: true }); });
    menus.forEach(m => { if (MENU_DEFS.find(x => x.id === m.id).fixed) m.show = true; });
    s.settings.menus = menus;
    const cardsKnown = HOME_CARD_DEFS.map(c => c.id);
    const hc = (s.settings.homeCards || []).filter(c => c && cardsKnown.includes(c.id));
    cardsKnown.forEach(id => { if (!hc.some(c => c.id === id)) hc.push({ id, show: true }); });
    s.settings.homeCards = hc;
    s.settings.bottom = (s.settings.bottom || []).filter(id => known.includes(id) && id !== 'settings').slice(0, 4);
    s.cats = { out: [...((d.cats || {}).out || base.cats.out)], in: [...((d.cats || {}).in || base.cats.in)] };
    s.budgets = { total: 0, months: {}, cats: {}, ...(d.budgets || {}) };
    ['accounts', 'tx', 'fixed', 'trades', 'dividends', 'pending'].forEach(k => { if (!Array.isArray(s[k])) s[k] = []; });
    ['rules', 'prices', 'goals', 'snapshots', 'seen', 'alerts'].forEach(k => { if (!s[k] || typeof s[k] !== 'object') s[k] = {}; });
    if (!s.accounts.some(a => a.id === 'cash')) s.accounts.unshift({ id: 'cash', name: '현금', kind: 'cash', open: 0 });
    s.ver = VERSION;
    return s;
  }

  function validateBackup(d) {
    if (!d || typeof d !== 'object') return false;
    if (d.ver === VERSION) return Array.isArray(d.tx) && Array.isArray(d.accounts);
    return Array.isArray(d.tx); // v0.1 백업
  }

  // ---------- 집계 ----------
  const active = t => !t.cancelled && !t.isCancel;
  // 생활 수입·지출 집계 대상: 이체(자산 이동)는 제외
  const isIncome = t => t.type === 'in' && active(t);
  const isExpense = t => t.type === 'out' && active(t);

  function sumRange(s, from, to) { // [from, to] 날짜 포함
    let inc = 0, out = 0;
    for (const t of s.tx) {
      if (t.date < from || t.date > to) continue;
      if (isIncome(t)) inc += t.amount; else if (isExpense(t)) out += t.amount;
    }
    return { inc, out, net: inc - out };
  }
  const monthRange = ym => { const [y, m] = ym.split('-').map(Number); return [ym + '-01', ym + '-' + pad(daysInMonth(y, m))]; };
  const sumMonth = (s, ym) => sumRange(s, ...monthRange(ym));

  function byDay(s, ym) {
    const map = {};
    for (const t of s.tx) {
      if (!t.date.startsWith(ym)) continue;
      const d = map[t.date] || (map[t.date] = { inc: 0, out: 0 });
      if (isIncome(t)) d.inc += t.amount; else if (isExpense(t)) d.out += t.amount;
    }
    return map;
  }
  function byCategory(s, from, to, type = 'out') {
    const map = {};
    for (const t of s.tx) {
      if (t.date < from || t.date > to || t.type !== type || !active(t)) continue;
      map[t.cat] = (map[t.cat] || 0) + t.amount;
    }
    return Object.entries(map).map(([cat, v]) => ({ cat, v })).sort((a, b) => b.v - a.v);
  }
  // 기간별 시계열: unit = day|week|month|year
  function series(s, unit, from, to) {
    const key = d => unit === 'day' ? d : unit === 'week' ? weekKey(d) : unit === 'month' ? d.slice(0, 7) : d.slice(0, 4);
    const map = {};
    for (const t of s.tx) {
      if (t.date < from || t.date > to) continue;
      const k = key(t.date); const e = map[k] || (map[k] = { inc: 0, out: 0 });
      if (isIncome(t)) e.inc += t.amount; else if (isExpense(t)) e.out += t.amount;
    }
    // 빈 구간 채우기
    const keys = []; let cur = from;
    if (unit === 'day') { while (cur <= to) { keys.push(cur); cur = addDays(cur, 1); } }
    else if (unit === 'week') { cur = weekKey(from); while (cur <= to) { keys.push(cur); cur = addDays(cur, 7); } }
    else if (unit === 'month') { cur = from.slice(0, 7); while (cur <= to.slice(0, 7)) { keys.push(cur); cur = addMonths(cur, 1); } }
    else { for (let y = +from.slice(0, 4); y <= +to.slice(0, 4); y++) keys.push(String(y)); }
    return keys.map(k => ({ k, inc: (map[k] || {}).inc || 0, out: (map[k] || {}).out || 0 }));
  }

  // ---------- 예산 ----------
  const budgetFor = (s, ym) => (s.budgets.months[ym] != null ? s.budgets.months[ym] : s.budgets.total) || 0;
  function budgetStatus(s, ym) {
    const total = budgetFor(s, ym);
    const spent = sumMonth(s, ym).out;
    const [from, to] = monthRange(ym);
    const cats = byCategory(s, from, to, 'out');
    const catRows = Object.entries(s.budgets.cats || {}).filter(([, v]) => v > 0).map(([cat, limit]) => {
      const used = (cats.find(c => c.cat === cat) || {}).v || 0;
      return { cat, limit, used, rate: used / limit };
    });
    return { total, spent, rate: total ? spent / total : 0, remain: total - spent, cats: catRows };
  }
  // 새로 넘어선 알림 단계(80%, 100%)를 반환하고 기록 (중복 알림 방지)
  function budgetAlerts(s, ym) {
    const st = budgetStatus(s, ym); const out = [];
    const check = (key, rate, label) => {
      for (const lv of [1, 0.8]) {
        if (rate >= lv) {
          const k = ym + '|' + key + '|' + lv;
          if (!s.alerts[k]) { s.alerts[k] = 1; out.push({ key, level: lv, label, rate }); }
          break;
        }
      }
    };
    if (st.total) check('total', st.rate, '월 예산');
    st.cats.forEach(c => check('cat:' + c.cat, c.rate, c.cat + ' 예산'));
    return out;
  }

  // ---------- 계좌 잔액 ----------
  // 자산 계좌: 잔액(+), 부채 계좌(카드·대출): 갚아야 할 금액(+)
  function balances(s) {
    const bal = {}; s.accounts.forEach(a => { bal[a.id] = Number(a.open) || 0; });
    const move = (id, delta) => { if (id && bal[id] != null) bal[id] += delta; };
    const accById = id => s.accounts.find(a => a.id === id);
    const effect = (id, outflow) => { // outflow>0: 계좌에서 돈이 나감
      const a = accById(id); if (!a) return;
      move(id, isLiability(a) ? outflow : -outflow);
    };
    for (const t of s.tx) {
      if (t.cancelled || t.isCancel) continue;
      if (t.type === 'out') effect(t.acct, t.amount);
      else if (t.type === 'in') effect(t.acct, -t.amount);
      else if (t.type === 'transfer') {
        effect(t.acct, t.amount); // 보내는 쪽
        // 받는 쪽: 상환 시 이자는 원금에서 제외 (이자 부분은 지출로 별도 기록)
        const principal = t.amount - (Number(t.interest) || 0);
        effect(t.toAcct, -principal);
      }
    }
    // 증권계좌 예수금: 매매·배당 반영
    for (const tr of s.trades) {
      if (!tr.acct || tr.opening) continue;
      const gross = tr.qty * tr.price;
      if (tr.side === 'buy') move(tr.acct, -(gross + (tr.fee || 0)));
      else move(tr.acct, gross - (tr.fee || 0) - (tr.tax || 0));
    }
    for (const dv of s.dividends) if (dv.acct) move(dv.acct, (dv.amount || 0) - (dv.tax || 0));
    return bal;
  }

  // ---------- 주식 ----------
  const stockKey = t => t.code || t.name;
  // 이동평균법. 매수 수수료는 취득원가에 포함, 매도 시 수수료·세금은 실현손익에서 차감.
  function portfolio(s, upto) {
    const pos = {}; const realized = []; // {date, key, name, pl}
    const trades = s.trades.filter(t => !upto || t.date <= upto).slice().sort((a, b) => a.date.localeCompare(b.date) || (a.side === 'buy' ? -1 : 1));
    for (const t of trades) {
      const k = stockKey(t);
      const p = pos[k] || (pos[k] = { key: k, code: t.code || '', name: t.name, qty: 0, cost: 0, acct: t.acct });
      if (t.name) p.name = t.name; if (t.acct) p.acct = t.acct;
      if (t.side === 'buy') { p.qty += t.qty; p.cost += t.qty * t.price + (t.fee || 0); }
      else {
        const q = Math.min(t.qty, p.qty);
        const avg = p.qty ? p.cost / p.qty : 0;
        const pl = q * (t.price - avg) - (t.fee || 0) - (t.tax || 0);
        p.cost -= avg * q; p.qty -= q;
        realized.push({ date: t.date, key: k, name: p.name, pl, acct: t.acct });
        if (p.qty <= 0) { p.qty = 0; p.cost = 0; }
      }
    }
    const holdings = Object.values(pos).filter(p => p.qty > 0).map(p => {
      const pr = s.prices[p.key] || s.prices[p.name];
      const price = pr ? pr.price : p.cost / p.qty;
      const avg = p.cost / p.qty;
      const ev = p.qty * price;
      return { ...p, avg, price, priced: !!pr, ev, pl: ev - p.cost, rate: p.cost ? (ev / p.cost - 1) : 0 };
    });
    return { holdings, realized };
  }

  function investSummary(s, upto) {
    const brokerIds = s.accounts.filter(a => a.kind === 'broker').map(a => a.id);
    const bal = balances(s);
    const { holdings, realized } = portfolio(s, upto);
    const evalSum = holdings.reduce((a, h) => a + h.ev, 0);
    const costSum = holdings.reduce((a, h) => a + h.cost, 0);
    const evalPL = evalSum - costSum;
    const cash = brokerIds.reduce((a, id) => a + (bal[id] || 0), 0);
    const realizedPL = realized.reduce((a, r) => a + r.pl, 0);
    const divNet = s.dividends.reduce((a, d) => a + (d.amount || 0) - (d.tax || 0), 0);
    // 투자원금 = 증권계좌 기초잔액 + 순입금(입금-출금) + 기초 보유종목 원가
    let principal = s.accounts.filter(a => a.kind === 'broker').reduce((a, x) => a + (Number(x.open) || 0), 0);
    for (const t of s.tx) {
      if (t.type !== 'transfer' || t.cancelled) continue;
      if (brokerIds.includes(t.toAcct) && !brokerIds.includes(t.acct)) principal += t.amount;
      if (brokerIds.includes(t.acct) && !brokerIds.includes(t.toAcct)) principal -= t.amount;
    }
    principal += s.trades.filter(t => t.opening).reduce((a, t) => a + t.qty * t.price + (t.fee || 0), 0);
    // 계좌 미지정 매매(이전 데이터)는 예수금 계산에서 빠지므로 원가를 원금에 포함
    principal += s.trades.filter(t => !t.acct && !t.opening).reduce((a, t) => a + (t.side === 'buy' ? 1 : -1) * (t.qty * t.price + (t.side === 'buy' ? (t.fee || 0) : -(t.fee || 0) - (t.tax || 0))), 0);
    const total = evalSum + cash;
    const profit = total - principal;
    return { holdings, realized, evalSum, costSum, evalPL, cash, realizedPL, divNet, principal, total, profit, rate: principal > 0 ? profit / principal : 0 };
  }

  // 증권사(계좌)별 투자자산
  function investByBroker(s) {
    const bal = balances(s); const { holdings } = portfolio(s);
    return s.accounts.filter(a => a.kind === 'broker').map(a => {
      const ev = holdings.filter(h => h.acct === a.id).reduce((x, h) => x + h.ev, 0);
      return { id: a.id, name: a.name, cash: bal[a.id] || 0, ev, total: (bal[a.id] || 0) + ev };
    });
  }

  function dividendsBy(s, unit) { // unit: stock|month|year
    const map = {};
    for (const d of s.dividends) {
      const k = unit === 'stock' ? (d.name || d.code) : unit === 'month' ? d.date.slice(0, 7) : d.date.slice(0, 4);
      map[k] = (map[k] || 0) + (d.amount || 0) - (d.tax || 0);
    }
    return Object.entries(map).map(([k, v]) => ({ k, v })).sort((a, b) => unit === 'stock' ? b.v - a.v : a.k.localeCompare(b.k));
  }
  function realizedBy(s, unit) {
    const { realized } = portfolio(s); const map = {};
    for (const r of realized) { const k = unit === 'month' ? r.date.slice(0, 7) : r.date.slice(0, 4); map[k] = (map[k] || 0) + r.pl; }
    return map;
  }

  // ---------- 순자산 ----------
  function netWorth(s) {
    const bal = balances(s);
    const inv = investSummary(s);
    let assets = 0, debts = 0; const rows = [];
    for (const a of s.accounts) {
      const v = bal[a.id] || 0;
      if (isLiability(a)) { debts += v; rows.push({ ...a, v, liability: true }); }
      else { assets += v; rows.push({ ...a, v, liability: false }); }
    }
    // 주식 평가액은 별도 항목 (증권계좌 잔액에는 예수금만 포함 → 중복 합산 없음)
    assets += inv.evalSum;
    return { assets, debts, net: assets - debts, rows, stockEval: inv.evalSum, bal };
  }

  // 월말 스냅샷 기록 (자산 변화 그래프용)
  function recordSnapshot(s, ym) {
    const nw = netWorth(s); const inv = investSummary(s);
    s.snapshots[ym || monthOf(todayStr())] = { net: Math.round(nw.net), assets: Math.round(nw.assets), debts: Math.round(nw.debts), invest: Math.round(inv.total), principal: Math.round(inv.principal), at: todayStr() };
  }

  // ---------- 카드 결제 예정금액 ----------
  // card.payDay: 결제일, card.startDay: 이용기간 시작일(1 = 전월 1일~말일, 그 외 = 전전월 startDay ~ 전월 startDay-1)
  function cardPeriod(card, payYm) {
    const sd = Number(card.startDay) || 1;
    const startYm = addMonths(payYm, sd === 1 ? -1 : -2);
    const from = clampDay(startYm, sd);
    const to = addDays(clampDay(addMonths(startYm, 1), sd), -1);
    return [from, sd === 1 ? monthRange(startYm)[1] : to];
  }
  function nextPayDate(card, today) {
    const pd = Number(card.payDay) || 14;
    let ym = monthOf(today);
    let d = clampDay(ym, pd);
    if (d < today) { ym = addMonths(ym, 1); d = clampDay(ym, pd); }
    return { ym, date: d };
  }
  function cardBill(s, card, today) {
    const { ym, date } = nextPayDate(card, today || todayStr());
    const [from, to] = cardPeriod(card, ym);
    let amount = 0; const items = [];
    for (const t of s.tx) {
      if (t.acct !== card.id || t.type !== 'out' || t.date < from || t.date > to) continue;
      if (t.cancelled || t.isCancel) continue;
      amount += t.amount; items.push(t);
    }
    const bal = balances(s)[card.id] || 0;
    return { payDate: date, from, to, amount, items, outstanding: bal };
  }

  // ---------- 고정지출 자동 등록 ----------
  function occurrences(f, from, to) {
    const out = [];
    const start = f.start || from; const end = f.end || to;
    if (f.cycle === 'weekly') {
      let d = start; while (d <= to && d <= end) { if (d >= from) out.push(d); d = addDays(d, 7); }
    } else if (f.cycle === 'yearly') {
      const m = Number(f.month) || Number(start.slice(5, 7));
      for (let y = +from.slice(0, 4); y <= +to.slice(0, 4); y++) {
        const d = clampDay(y + '-' + pad(m), Number(f.day) || 1);
        if (d >= from && d <= to && d >= start && d <= end) out.push(d);
      }
    } else {
      let ym = monthOf(from > start ? from : start);
      while (ym <= monthOf(to)) {
        const d = clampDay(ym, Number(f.day) || 1);
        if (d >= from && d <= to && d >= start && d <= end) out.push(d);
        ym = addMonths(ym, 1);
      }
    }
    return out;
  }
  // 오늘까지 아직 등록되지 않은 회차를 거래로 추가. 반환: 추가된 거래 목록
  function applyFixed(s, today) {
    today = today || todayStr(); const added = [];
    for (const f of s.fixed) {
      if (f.paused) continue;
      const from = f.last ? addDays(f.last, 1) : (f.start || today);
      if (from > today) continue;
      for (const d of occurrences(f, from, today)) {
        const key = 'fixed:' + f.id + ':' + d;
        if (s.seen[key]) continue;
        s.seen[key] = 1;
        const t = { id: uid(), date: d, type: f.type || 'out', amount: Number(f.amount), cat: f.cat || '기타', merchant: f.name, acct: f.acct || 'cash', toAcct: f.toAcct || '', memo: '고정지출 자동 등록', src: 'fixed', fixedId: f.id };
        s.tx.push(t); added.push(t);
      }
      f.last = today;
    }
    return added;
  }
  function upcomingFixed(s, today, days = 31) {
    today = today || todayStr(); const to = addDays(today, days); const out = [];
    for (const f of s.fixed) {
      if (f.paused) continue;
      for (const d of occurrences(f, addDays(today, 1), to)) out.push({ date: d, name: f.name, amount: f.amount, cat: f.cat, kind: 'fixed' });
    }
    return out.sort((a, b) => a.date.localeCompare(b.date));
  }

  // ---------- 자동 분류 학습 ----------
  const normMerchant = m => String(m || '').replace(/\s+/g, '').replace(/[()（）\[\]]/g, '').replace(/(주식회사|\(주\)|㈜)/g, '').toLowerCase();
  function learn(s, merchant, cat) { const k = normMerchant(merchant); if (k && cat) s.rules[k] = cat; }
  function guessCategory(s, merchant) {
    const k = normMerchant(merchant); if (!k) return '';
    if (s.rules[k]) return s.rules[k];
    // 부분 일치(지점명 차이 등): 가장 긴 키 우선
    let best = '', len = 0;
    for (const [rk, cat] of Object.entries(s.rules)) {
      if (rk.length >= 2 && (k.includes(rk) || rk.includes(k)) && rk.length > len) { best = cat; len = rk.length; }
    }
    return best;
  }

  // ---------- 자동 기록(문자·알림) 적용 ----------
  // parsed: Parser.parse() 결과. 반환 {status:'added'|'duplicate'|'cancelled'|'cancel-unmatched'|'ignored', tx}
  // 계좌의 카드사·은행: 등록 시 고른 issuer 우선, 없으면 이름에서 추정
  function issuerMatch(a, issuer) {
    if (!issuer) return false;
    if (a.issuer) return a.issuer === issuer;
    return a.name.replace(/\s/g, '').includes(issuer);
  }
  function findAccountFor(s, parsed) {
    if (!parsed.issuer) return null;
    const want = parsed.kind === 'card' ? ['card'] : ['bank', 'saving', 'deposit', 'broker'];
    const cands = s.accounts.filter(a => want.includes(a.kind) && issuerMatch(a, parsed.issuer));
    if (parsed.last4) {
      const m = cands.find(a => (a.last4 || '') === parsed.last4); if (m) return m;
      // 끝 4자리가 다른 카드로 등록돼 있으면 그 카드에는 넣지 않음
      const noLast = cands.find(a => !a.last4); if (noLast) return noLast;
      return null;
    }
    return cands[0] || null;
  }
  function ensureAccount(s, parsed) {
    let a = findAccountFor(s, parsed);
    if (!a) {
      a = { id: uid(), name: parsed.issuer + (parsed.kind === 'card' ? '카드' : '') + (parsed.last4 ? '(' + parsed.last4 + ')' : ''), issuer: parsed.issuer, kind: parsed.kind === 'card' ? 'card' : 'bank', open: 0, last4: parsed.last4 || '', payDay: 14, startDay: 1, auto: true };
      if (parsed.kind !== 'card' && /카드$/.test(a.name)) a.name = parsed.issuer;
      s.accounts.push(a);
    }
    return a;
  }
  function fingerprint(p) { return [p.kind, p.issuer, p.amount, p.date, p.time || '', normMerchant(p.merchant), p.cancel ? 'C' : 'A'].join('|'); }
  const minutes = (d, t) => { const dt = parseDate(d); const [h, m] = (t || '00:00').split(':').map(Number); return dt.getTime() / 60000 + h * 60 + m; };

  // 이미 자동 기록된 같은 결제(문자·알림 중복) 찾기: 금액·기관·시각(±3분)·상호 일치
  function findAutoDup(s, p) {
    return s.tx.find(t => t.auto && t.amount === p.amount && t.issuer === p.issuer && !!t.isCancel === !!p.cancel &&
      t.date === p.date && Math.abs(minutes(t.date, t.time) - minutes(p.date, p.time)) <= 3 &&
      (!p.merchant || !t.merchant || normMerchant(t.merchant) === normMerchant(p.merchant)));
  }
  // opts.acctId: 계좌를 직접 지정(문자 불러오기에서 선택한 카드)
  function applyParsed(s, p, src, opts) {
    opts = opts || {};
    if (!p || !p.amount) return { status: 'ignored' };
    const fp = fingerprint(p);
    if (s.seen[fp]) return { status: 'duplicate' };
    const dup = findAutoDup(s, p);
    s.seen[fp] = 1;
    if (dup) return { status: 'duplicate', tx: dup };
    const acc = (opts.acctId && s.accounts.find(a => a.id === opts.acctId)) || ensureAccount(s, p);
    if (p.cancel) {
      // 원 결제 찾기: 같은 계좌·금액, 30일 이내, 아직 취소되지 않음, 상호 일치 우선
      const cands = s.tx.filter(t => t.acct === acc.id && t.amount === p.amount && !t.cancelled && !t.isCancel && t.type === 'out' && t.date <= p.date && t.date >= addDays(p.date, -60));
      const m = cands.find(t => normMerchant(t.merchant) === normMerchant(p.merchant)) || cands[cands.length - 1];
      const ct = { id: uid(), date: p.date, time: p.time, type: 'out', amount: p.amount, cat: m ? m.cat : '기타', merchant: p.merchant || (m && m.merchant) || '', acct: acc.id, memo: '결제 취소', src, auto: true, issuer: p.issuer, isCancel: true, cancelOf: m ? m.id : '' };
      s.tx.push(ct);
      if (m) { m.cancelled = true; m.cancelledBy = ct.id; return { status: 'cancelled', tx: ct, orig: m }; }
      return { status: 'cancel-unmatched', tx: ct };
    }
    const type = p.dir === 'in' ? 'in' : 'out';
    const cat = guessCategory(s, p.merchant) || (type === 'in' ? '기타수입' : '기타');
    const t = { id: uid(), date: p.date, time: p.time, type, amount: p.amount, cat, merchant: p.merchant || '', acct: acc.id, memo: p.installment ? p.installment : '', src, auto: true, issuer: p.issuer, review: !guessCategory(s, p.merchant) };
    s.tx.push(t);
    return { status: 'added', tx: t };
  }

  // ---------- 문자함에서 카드 사용내역 불러오기 ----------
  // msgs: [{text, ts}], parse: Parser.parse, card: 카드 계좌, cardIssuer: 카드사
  // 반환: 화면에 보여줄 후보 목록 (status: new | dup | similar, checked 기본값)
  function planSmsImport(s, msgs, card, cardIssuer, parse, from, to) {
    const out = []; const seenLocal = {};
    const sorted = msgs.slice().sort((a, b) => (a.ts || 0) - (b.ts || 0));
    for (const m of sorted) {
      const p = parse(m.text, new Date(m.ts || Date.now()));
      if (!p || p.kind !== 'card' || p.issuer !== cardIssuer) continue;
      if (card.last4 && p.last4 && card.last4 !== p.last4) continue;
      if ((from && p.date < from) || (to && p.date > to)) continue;
      const fp = fingerprint(p);
      if (seenLocal[fp]) continue; seenLocal[fp] = 1;
      let status = 'new', note = '';
      if (s.seen[fp] || findAutoDup(s, p)) { status = 'dup'; note = '이미 등록됨'; }
      else if (s.tx.some(t => !t.auto && t.acct === card.id && t.type === 'out' && t.amount === p.amount && t.date === p.date && !t.cancelled)) { status = 'similar'; note = '같은 날 같은 금액의 직접 입력 거래 있음'; }
      out.push({ p, text: m.text, ts: m.ts, status, note, checked: status === 'new' });
    }
    return out;
  }
  // 선택된 후보를 시간순으로 등록 (취소 문자는 앞선 결제와 연결됨)
  function importPlanned(s, items, card, src) {
    const r = { added: 0, cancelled: 0, dup: 0 };
    items.filter(i => i.checked).sort((a, b) => (a.ts || 0) - (b.ts || 0)).forEach(i => {
      const res = applyParsed(s, i.p, src || 'sms', { acctId: card.id });
      if (res.status === 'added') r.added++; else if (res.status === 'cancelled' || res.status === 'cancel-unmatched') r.cancelled++; else r.dup++;
    });
    return r;
  }

  // 모든 카드 한 번에: 카드사·끝 4자리로 등록된 카드를 찾고, 없으면 새 카드로 표시(등록 시 자동 생성)
  function planSmsImportAll(s, msgs, parse, from, to) {
    const out = []; const seenLocal = {};
    const sorted = msgs.slice().sort((a, b) => (a.ts || 0) - (b.ts || 0));
    for (const m of sorted) {
      const p = parse(m.text, new Date(m.ts || Date.now()));
      if (!p || p.kind !== 'card' || !p.issuer || !p.amount) continue;
      if ((from && p.date < from) || (to && p.date > to)) continue;
      const fp = fingerprint(p);
      if (seenLocal[fp]) continue; seenLocal[fp] = 1;
      const card = findAccountFor(s, p);
      const acctName = card ? card.name : p.issuer + '카드' + (p.last4 ? '(' + p.last4 + ')' : '');
      let status = 'new', note = '';
      if (s.seen[fp] || findAutoDup(s, p)) { status = 'dup'; note = '이미 등록됨'; }
      else if (card && s.tx.some(t => !t.auto && t.acct === card.id && t.type === 'out' && t.amount === p.amount && t.date === p.date && !t.cancelled)) { status = 'similar'; note = '같은 날 같은 금액의 직접 입력 거래 있음'; }
      out.push({ p, text: m.text, ts: m.ts, status, note, checked: status === 'new', acctId: card ? card.id : '', acctName, newCard: !card });
    }
    return out;
  }
  function importPlannedAll(s, items, src) {
    const r = { added: 0, cancelled: 0, dup: 0, newCards: 0 };
    const before = s.accounts.length;
    items.filter(i => i.checked).sort((a, b) => (a.ts || 0) - (b.ts || 0)).forEach(i => {
      const res = applyParsed(s, i.p, src || 'sms', i.acctId ? { acctId: i.acctId } : {});
      if (res.status === 'added') r.added++; else if (res.status === 'cancelled' || res.status === 'cancel-unmatched') r.cancelled++; else r.dup++;
    });
    r.newCards = s.accounts.length - before;
    return r;
  }

  // ---------- 다른 앱 내역(파일·캡처) 가져오기 ----------
  const impKey = (acctId, r) => ['imp', acctId, r.date, r.time || '', r.amount, normMerchant(r.merchant), r.cancel ? 'C' : r.charge ? 'Q' : 'P'].join('|');
  // records: Importer 결과. 반환: 화면용 후보 (status: new | dup | similar)
  // 은행·현금 계좌의 + 금액은 입금(수입), 선불·지역화폐는 충전(이체), 카드는 기존대로 충전 취급
  const plusIsIncome = acct => !!acct && !['prepaid', 'card'].includes(acct.kind);
  function planRecordImport(s, records, acct) {
    const local = {};
    return records.map(r => {
      const k = impKey(acct.id, r);
      let status = 'new', note = '';
      if (local[k]) { status = 'dup'; note = '목록 안에서 중복'; }
      else if (s.seen[k]) { status = 'dup'; note = '이미 가져옴'; }
      else if (!r.charge && s.tx.some(t => t.acct === acct.id && t.type === 'out' && t.amount === r.amount && t.date === r.date && !!t.isCancel === !!r.cancel &&
        (!r.time || !t.time || Math.abs(minutes(t.date, t.time) - minutes(r.date, r.time)) <= 3))) { status = 'similar'; note = '같은 날 같은 금액 거래 있음'; }
      local[k] = 1;
      return { r: { ...r }, status, note, checked: status === 'new' && (!r.charge || plusIsIncome(acct)) };
    });
  }
  // fromAcct: 충전 시 돈이 빠져나간 계좌(선택). 충전은 수입이 아니라 이체로 기록
  function importRecords(s, items, acct, fromAcct) {
    const res = { added: 0, cancelled: 0, charged: 0, skipped: 0 };
    items.filter(i => i.checked).map(i => i.r).sort((a, b) => (a.date + (a.time || '')).localeCompare(b.date + (b.time || ''))).forEach(r => {
      const k = impKey(acct.id, r);
      if (s.seen[k] || !(r.amount > 0) || !r.date) { res.skipped++; return; }
      s.seen[k] = 1;
      if (r.charge && plusIsIncome(acct)) {
        const gi = guessCategory(s, r.merchant);
        s.tx.push({ id: uid(), date: r.date, time: r.time || '', type: 'in', amount: r.amount, cat: gi || '기타수입', merchant: r.merchant || '', acct: acct.id, memo: r.memo || '', src: 'import', review: !gi });
        res.income = (res.income || 0) + 1; return;
      }
      if (r.charge) {
        if (!fromAcct) { res.skipped++; return; }
        s.tx.push({ id: uid(), date: r.date, time: r.time || '', type: 'transfer', amount: r.amount, cat: '이체', merchant: r.merchant || '충전', acct: fromAcct, toAcct: acct.id, memo: '충전 (가져오기)', src: 'import' });
        res.charged++; return;
      }
      if (r.cancel) {
        const cands = s.tx.filter(t => t.acct === acct.id && t.type === 'out' && t.amount === r.amount && !t.cancelled && !t.isCancel && t.date <= r.date && t.date >= addDays(r.date, -60));
        const m = cands.find(t => normMerchant(t.merchant) === normMerchant(r.merchant)) || cands[cands.length - 1];
        const ct = { id: uid(), date: r.date, time: r.time || '', type: 'out', amount: r.amount, cat: m ? m.cat : '기타', merchant: r.merchant || (m && m.merchant) || '', acct: acct.id, memo: '결제 취소 (가져오기)', src: 'import', isCancel: true, cancelOf: m ? m.id : '' };
        s.tx.push(ct); if (m) { m.cancelled = true; m.cancelledBy = ct.id; }
        res.cancelled++; return;
      }
      const g = guessCategory(s, r.merchant);
      s.tx.push({ id: uid(), date: r.date, time: r.time || '', type: 'out', amount: r.amount, cat: g || '기타', merchant: r.merchant || '', acct: acct.id, memo: r.memo || '', src: 'import', review: !g });
      res.added++;
    });
    return res;
  }

  // 원 결제 취소 수동 처리/복구
  function setCancelled(s, id, on) { const t = s.tx.find(x => x.id === id); if (t) t.cancelled = !!on; }

  // ---------- 검색 ----------
  function search(s, q) {
    return s.tx.filter(t => {
      if (q.from && t.date < q.from) return false;
      if (q.to && t.date > q.to) return false;
      if (q.min != null && q.min !== '' && t.amount < Number(q.min)) return false;
      if (q.max != null && q.max !== '' && t.amount > Number(q.max)) return false;
      if (q.cat && t.cat !== q.cat) return false;
      if (q.type && t.type !== q.type) return false;
      if (q.acct && t.acct !== q.acct && t.toAcct !== q.acct) return false;
      if (q.text) { const k = q.text.toLowerCase(); if (!((t.merchant || '').toLowerCase().includes(k) || (t.memo || '').toLowerCase().includes(k))) return false; }
      return true;
    }).sort((a, b) => b.date.localeCompare(a.date) || (b.time || '').localeCompare(a.time || ''));
  }

  // ---------- 비밀번호 해시 (SHA-256, 순수 JS) ----------
  function sha256(str) {
    const K = [0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5, 0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da, 0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070, 0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2];
    const bytes = unescape(encodeURIComponent(str)).split('').map(c => c.charCodeAt(0));
    const l = bytes.length * 8; bytes.push(0x80); while (bytes.length % 64 !== 56) bytes.push(0);
    for (let i = 7; i >= 0; i--) bytes.push(i >= 4 ? 0 : (l >>> (i * 8)) & 0xff);
    let H = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];
    const rr = (x, n) => (x >>> n) | (x << (32 - n));
    for (let i = 0; i < bytes.length; i += 64) {
      const w = [];
      for (let j = 0; j < 16; j++) w[j] = (bytes[i + j * 4] << 24) | (bytes[i + j * 4 + 1] << 16) | (bytes[i + j * 4 + 2] << 8) | bytes[i + j * 4 + 3];
      for (let j = 16; j < 64; j++) { const s0 = rr(w[j - 15], 7) ^ rr(w[j - 15], 18) ^ (w[j - 15] >>> 3); const s1 = rr(w[j - 2], 17) ^ rr(w[j - 2], 19) ^ (w[j - 2] >>> 10); w[j] = (w[j - 16] + s0 + w[j - 7] + s1) | 0; }
      let [a, b, c, d, e, f, g, h] = H;
      for (let j = 0; j < 64; j++) {
        const S1 = rr(e, 6) ^ rr(e, 11) ^ rr(e, 25); const ch = (e & f) ^ (~e & g); const t1 = (h + S1 + ch + K[j] + w[j]) | 0;
        const S0 = rr(a, 2) ^ rr(a, 13) ^ rr(a, 22); const mj = (a & b) ^ (a & c) ^ (b & c); const t2 = (S0 + mj) | 0;
        h = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      H = H.map((x, k) => (x + [a, b, c, d, e, f, g, h][k]) | 0);
    }
    return H.map(x => (x >>> 0).toString(16).padStart(8, '0')).join('');
  }

  const Core = {
    VERSION, MENU_DEFS, HOME_CARD_DEFS, ACCOUNT_KINDS,
    pad, ymd, todayStr, parseDate, daysInMonth, monthOf, addMonths, addDays, clampDay, weekKey, monthRange, uid,
    defaults, migrate, normalize, validateBackup, isLiability,
    sumRange, sumMonth, byDay, byCategory, series, budgetFor, budgetStatus, budgetAlerts,
    balances, portfolio, investSummary, investByBroker, dividendsBy, realizedBy, netWorth, recordSnapshot,
    cardPeriod, nextPayDate, cardBill, occurrences, applyFixed, upcomingFixed,
    normMerchant, learn, guessCategory, applyParsed, fingerprint, issuerMatch, planSmsImport, importPlanned, planSmsImportAll, importPlannedAll, planRecordImport, importRecords, plusIsIncome, setCancelled, search, sha256
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = Core; else root.Core = Core;
})(typeof window !== 'undefined' ? window : globalThis);
