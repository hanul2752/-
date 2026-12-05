const C = require('../app/src/main/assets/js/core.js');
const P = require('../app/src/main/assets/js/parser.js');
let fail = 0; const eq = (a, b, m) => { if (JSON.stringify(a) !== JSON.stringify(b)) { fail++; console.log('FAIL', m, JSON.stringify(a), '!=', JSON.stringify(b)); } };
const s = C.defaults();
s.accounts.push({id:'bank',name:'국민은행',kind:'bank',open:1000000},{id:'card',name:'신한카드',kind:'card',open:0,payDay:14,startDay:1},
 {id:'broker',name:'키움증권',kind:'broker',open:0},{id:'loan',name:'신용대출',kind:'loan',open:0});
const add = (t) => s.tx.push({id:C.uid(),acct:'cash',memo:'',src:'manual',...t});
add({date:'2026-11-01',type:'in',amount:3000000,cat:'급여',merchant:'회사',acct:'bank'});
add({date:'2026-11-05',type:'out',amount:50000,cat:'식비',merchant:'마트',acct:'card'});
add({date:'2026-11-06',type:'out',amount:20000,cat:'교통',merchant:'택시',acct:'card'});
// 카드대금 납부 = 이체 (지출 아님)
add({date:'2026-12-14',type:'transfer',amount:70000,cat:'',merchant:'카드대금',acct:'bank',toAcct:'card'});
// 증권계좌 입금 = 이체
add({date:'2026-11-02',type:'transfer',amount:1000000,acct:'bank',toAcct:'broker'});
// 대출 실행: 대출계좌 → 은행
add({date:'2026-11-03',type:'transfer',amount:5000000,acct:'loan',toAcct:'bank'});
// 상환: 원금 이체 + 이자 지출
add({date:'2026-11-30',type:'transfer',amount:100000,acct:'bank',toAcct:'loan'});
add({date:'2026-11-30',type:'out',amount:20000,cat:'이자',merchant:'대출이자',acct:'bank'});
// 주식: 10주@50,000 매수 수수료 100, 5주@60,000 매도 수수료 100 세금 500
s.trades.push({id:'t1',date:'2026-11-04',acct:'broker',code:'005930',name:'삼성전자',side:'buy',qty:10,price:50000,fee:100,tax:0});
s.trades.push({id:'t2',date:'2026-11-20',acct:'broker',code:'005930',name:'삼성전자',side:'sell',qty:5,price:60000,fee:100,tax:500});
s.prices['005930'] = {price:70000,at:'2026-12-01'};
s.dividends.push({id:'d1',date:'2026-11-25',acct:'broker',code:'005930',name:'삼성전자',amount:1000,tax:154});

const m = C.sumMonth(s,'2026-11');
eq(m, {inc:3000000,out:90000,net:2910000}, '11월 수입/지출 (이체·매매·배당 제외)');
eq(C.sumMonth(s,'2026-12').out, 0, '카드대금 납부는 지출 아님');
const bal = C.balances(s);
eq(bal.bank, 1000000+3000000-70000-1000000+5000000-100000-20000, '은행 잔액');
eq(bal.card, 0, '카드 미결제 잔액(70,000 사용 후 납부)');
eq(bal.loan, 4900000, '대출 잔액(원금만 감소)');
// 예수금: 1,000,000 - 500,100 + 299,400 + 846
eq(bal.broker, 1000000-500100+299400+846, '예수금');
const inv = C.investSummary(s);
eq(Math.round(inv.realizedPL), Math.round(5*(60000-50010)-600), '실현손익(매수수수료 포함 원가)');
eq(inv.evalSum, 350000, '평가금액');
eq(Math.round(inv.evalPL), 350000-250050, '평가손익');
eq(inv.principal, 1000000, '투자원금=순입금');
eq(Math.round(inv.total), 350000+800146, '총투자자산=평가+예수금');
eq(Math.round(inv.profit), Math.round(inv.realizedPL+inv.evalPL+846), '총손익=실현+평가+배당');
const nw = C.netWorth(s);
eq(Math.round(nw.net), Math.round(bal.bank+bal.broker+350000-4900000), '순자산(예수금·평가액 중복 없음)');
// 카드 결제 예정: 12/14 결제, 11월 이용분
const bill = C.cardBill(s, s.accounts.find(a=>a.id==='card'), '2026-12-03');
eq([bill.payDate,bill.from,bill.to,bill.amount], ['2026-12-14','2026-11-01','2026-11-30',70000], '카드 결제 예정');
const card2 = {id:'card',payDay:14,startDay:18};
eq(C.cardPeriod(card2,'2026-12'), ['2026-10-18','2026-11-17'], '이용기간 시작일 18일');
// 고정지출
s.fixed.push({id:'f1',name:'넷플릭스',amount:17000,type:'out',cat:'구독',acct:'card',cycle:'monthly',day:31,start:'2026-09-01'});
let added = C.applyFixed(s,'2026-11-30');
eq(added.map(t=>t.date), ['2026-09-30','2026-10-31','2026-11-30'], '월말 고정지출 (말일 보정)');
eq(C.applyFixed(s,'2026-11-30').length, 0, '고정지출 중복 등록 방지');
eq(C.applyFixed(s,'2026-12-31').map(t=>t.date), ['2026-12-31'], '다음 달 등록');
// 자동 분류 학습
C.learn(s,'스타벅스 역삼점','카페·간식');
eq(C.guessCategory(s,'스타벅스역삼점'), '카페·간식', '공백 차이 무시');
C.learn(s,'스타벅스','카페·간식');
eq(C.guessCategory(s,'스타벅스 강남R점'), '카페·간식', '부분 일치');
// 문자·알림 자동 기록 + 중복 + 취소
const now = new Date(2026,11,3,15,0);
const sms = '[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)12/03 14:22 스타벅스 역삼점 누적1,234,000원';
const noti = '신한카드 승인 12,500원 일시불 12/03 14:23 스타벅스 역삼점';
let r1 = C.applyParsed(s, P.parse(sms, now), 'sms');
eq(r1.status, 'added', '문자 등록'); eq(r1.tx.acct, 'card', '기존 신한카드 계좌 연결'); eq(r1.tx.cat, '카페·간식', '학습된 분류 적용');
eq(C.applyParsed(s, P.parse(sms, now), 'sms').status, 'duplicate', '같은 문자 재수신');
eq(C.applyParsed(s, P.parse(noti, now), 'noti').status, 'duplicate', '같은 결제 앱 알림(1분 차이)');
const cancel = '[Web발신]\n신한카드(1234)취소 홍*동 12,500원(일시불)12/03 14:40 스타벅스 역삼점';
let r2 = C.applyParsed(s, P.parse(cancel, now), 'sms');
eq([r2.status, r2.orig && r2.orig.id], ['cancelled', r1.tx.id], '취소 알림 원 결제 연결');
eq(C.sumMonth(s,'2026-12').out, 17000, '취소된 결제는 지출에서 제외(넷플릭스만 남음)');
eq(C.applyParsed(s, P.parse('삼성카드 승인 9,000원 일시불 12/03 10:00 김밥천국', now), 'sms').tx.acct !== undefined, true, '새 카드사 자동 계좌 생성');
eq(s.accounts.some(a=>a.name==='삼성카드' && a.kind==='card'), true, '삼성카드 계좌 생성');
// 예산 알림
s.budgets.total = 100000; s.budgets.cats['식비'] = 40000;
let al = C.budgetAlerts(s,'2026-11');
eq(al.map(a=>a.key+':'+a.level).sort(), ['cat:식비:1','total:1'], '예산 알림 단계');
eq(C.budgetAlerts(s,'2026-11').length, 0, '같은 알림 반복 안 함');
// 검색
eq(C.search(s,{text:'스타벅스'}).length, 2, '상호명 검색(결제+취소)');
eq(C.search(s,{min:1000000}).length, 3, '금액 검색');
// 통계 시계열
const wk = C.series(s,'week','2026-11-01','2026-11-30');
eq(wk.reduce((a,x)=>a+x.out,0), C.sumMonth(s,'2026-11').out, '주별 합계 = 월 합계');
eq(C.series(s,'year','2026-01-01','2026-12-31')[0].k, '2026', '연도별');
// 이전 버전 데이터
const old = {tx:[{date:'2026-10-01',type:'지출',amount:5000,name:'편의점',cat:'식비',pay:'신용카드',memo:''},{date:'2026-10-02',type:'수입',amount:100,name:'A',cat:'배당금',pay:'은행'}],assets:[{name:'통장',kind:'은행',amount:100}],stocks:[{name:'삼성',qty:2,cost:100,price:150}],trades:[],fixed:[{name:'통신',amount:50000}],budget:500000,menus:[],dark:true,cats:['식비','반려동물'],rules:{'편의점':'식비'}};
const mg = C.migrate(old);
eq([mg.tx.length, mg.dividends.length, mg.budgets.total, mg.settings.theme, mg.cats.out.includes('반려동물'), mg.trades.length, mg.fixed.length], [1,1,500000,'dark',true,1,1], 'v0.1 데이터 이전');
eq(C.investSummary(mg).evalSum, 300, '이전 보유종목 평가');
eq(C.sha256('abc'), 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad', 'sha256');
eq(C.sha256('가계부').length, 64, 'sha256 한글');
const n = C.normalize({ver:2,tx:[],accounts:[],settings:{menus:[{id:'stats',show:false},{id:'bogus'}]}});
eq([n.settings.menus[0].id, n.settings.menus.length, n.accounts[0].id], ['stats', C.MENU_DEFS.length, 'cash'], 'normalize');
// 문자함 불러오기
{
  const t = C.defaults();
  t.accounts.push({id:'sh1',name:'신한 딥드림',kind:'card',issuer:'신한',last4:'1234',open:0},{id:'sh2',name:'신한 체크',kind:'card',issuer:'신한',last4:'9999',open:0});
  t.tx.push({id:'m1',date:'2026-12-02',type:'out',amount:8000,cat:'식비',merchant:'김밥',acct:'sh1',src:'manual'});
  const ts = (d,h)=>new Date(2026,11,d,h,0).getTime();
  const msgs = [
    {text:'[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)12/01 10:00 스타벅스 누적12,500원', ts:ts(1,10)},
    {text:'[Web발신]\n신한카드(1234)승인 홍*동 8,000원(일시불)12/02 12:00 김밥천국', ts:ts(2,12)},
    {text:'[Web발신]\n신한카드(9999)승인 홍*동 5,000원(일시불)12/02 13:00 다른카드', ts:ts(2,13)},
    {text:'[Web발신]\n삼성카드 승인 홍*동 7,000원 일시불 12/02 14:00 GS25', ts:ts(2,14)},
    {text:'[Web발신]\n신한카드(1234)취소 홍*동 12,500원(일시불)12/02 18:00 스타벅스', ts:ts(2,18)},
    {text:'[Web발신]\n신한카드(1234)승인 홍*동 3,000원(일시불)11/30 09:00 지난달', ts:ts(2,19)},
  ];
  const plan = C.planSmsImport(t, msgs, t.accounts.find(a=>a.id==='sh1'), '신한', P.parse, '2026-12-01', '2026-12-03');
  eq(plan.map(i=>i.p.amount+':'+i.status+':'+i.checked), ['12500:new:true','8000:similar:false','12500:new:true'], '불러오기 후보(다른 카드·다른 카드사·지난달 제외, 직접 입력과 비슷한 건 체크 해제)');
  const r = C.importPlanned(t, plan, t.accounts.find(a=>a.id==='sh1'));
  eq([r.added, r.cancelled], [1,1], '결제 1건 등록 + 취소 연결');
  eq(t.tx.filter(x=>x.auto).every(x=>x.acct==='sh1'), true, '선택한 카드로 등록');
  const plan2 = C.planSmsImport(t, msgs, t.accounts.find(a=>a.id==='sh1'), '신한', P.parse, '2026-12-01', '2026-12-03');
  // 모든 카드 한 번에: 등록된 신한(sh1)은 그 카드로, 처음 보는 카드는 새 카드
  { const t2 = JSON.parse(JSON.stringify(t));
    const extra = msgs.concat([{ text: '[Web발신]\n롯데카드(5678)승인 홍*동 7,000원 일시불 12/02 12:00 김밥천국', ts: Date.parse('2026-12-02T12:00:00') }]);
    const all = C.planSmsImportAll(t2, extra, P.parse, '2026-12-01', '2026-12-03');
    const lotte = all.find(i => i.p.issuer === '롯데');
    eq(!!(lotte && lotte.newCard && lotte.acctName === '롯데카드(5678)' && lotte.checked), true, '모든 카드: 처음 보는 카드는 새 카드로 표시');
    eq(!!(all.filter(i => i.p.issuer === '신한').every(i => i.acctId === 'sh1' || i.acctId)), true, '모든 카드: 등록된 카드에 연결');
    const n0 = t2.accounts.length; const r = C.importPlannedAll(t2, all, 'sms');
    eq(!!(r.newCards >= 1 && t2.accounts.length === n0 + r.newCards && t2.accounts.some(a => a.issuer === '롯데' && a.last4 === '5678')), true, '모든 카드: 등록 시 카드 자동 추가');
    eq(!!(C.planSmsImportAll(t2, extra, P.parse, '2026-12-01', '2026-12-03').filter(i => i.checked).length === 0), true, '모든 카드: 다시 불러오면 새 항목 없음');
  }
  eq(plan2.filter(i=>i.status==='dup').length, 2, '다시 불러오면 이미 등록됨 표시');
  // 끝 4자리 다른 카드가 있으면 자동 기록 시 엉뚱한 카드에 넣지 않음
  const r3 = C.applyParsed(t, P.parse('신한카드(5555)승인 홍*동 1,000원(일시불)12/03 09:00 편의점', new Date(2026,11,3,10)), 'sms');
  eq(t.accounts.find(a=>a.id===r3.tx.acct).last4, '5555', '끝 4자리 다른 신한카드는 새 카드로 생성');
}
// 다른 앱 내역 가져오기
{
  const t = C.defaults();
  t.accounts.push({id:'gg',name:'경기지역화폐',kind:'prepaid',open:0},{id:'bk',name:'국민은행',kind:'bank',open:500000});
  t.tx.push({id:'x1',date:'2026-12-01',time:'',type:'out',amount:6500,cat:'식비',merchant:'김밥',acct:'gg',src:'manual'});
  const recs = [
    {date:'2026-12-01',time:'12:30',merchant:'김밥나라 수원점',amount:6500,cancel:false,charge:false},
    {date:'2026-12-02',time:'09:05',merchant:'동네약국',amount:12000,cancel:false,charge:false},
    {date:'2026-12-02',time:'10:00',merchant:'동네약국',amount:12000,cancel:true,charge:false},
    {date:'2026-12-02',time:'18:00',merchant:'충전',amount:100000,cancel:false,charge:true}];
  const plan = C.planRecordImport(t, recs, t.accounts[1]);
  eq(plan.map(p=>p.status+':'+p.checked), ['similar:false','new:true','new:true','new:false'], '가져오기 후보(직접 입력과 비슷→해제, 충전→기본 해제)');
  plan[3].checked = true;
  const r = C.importRecords(t, plan, t.accounts[1], 'bk');
  eq([r.added, r.cancelled, r.charged], [1,1,1], '결제·취소·충전 등록');
  eq(t.tx.find(x=>x.merchant==='동네약국' && !x.isCancel).cancelled, true, '취소 연결');
  const bal = C.balances(t);
  eq([bal.gg, bal.bk], [100000-6500, 400000], '충전은 이체(은행→지역화폐), 지역화폐 잔액 반영');
  eq(C.sumMonth(t,'2026-12').inc, 0, '충전은 수입 아님');
  eq(C.planRecordImport(t, recs, t.accounts[1]).filter(p=>p.status==='dup').length, 3, '다시 가져오면 이미 가져옴');
}
// 은행 계좌로 가져오기: +는 입금(수입), 메모 유지
{ const t3 = C.defaults(); t3.accounts.push({ id: 'kb', name: '국민은행', kind: 'bank', open: 0 });
  const items = C.planRecordImport(t3, [{ date: '2026-12-01', time: '10:18', merchant: '유종인', amount: 50000, memo: '자동이체' }, { date: '2026-12-02', time: '', merchant: '월급', amount: 2000000, charge: true }], t3.accounts.find(a => a.id === 'kb'));
  eq(items.map(i => i.checked), [true, true], '은행: 입금도 기본 체크');
  const r = C.importRecords(t3, items, t3.accounts.find(a => a.id === 'kb'), '');
  eq([r.added, r.income], [1, 1], '은행: 출금 1 + 입금 1');
  eq(t3.tx.map(x => x.type + ':' + x.memo), ['out:자동이체', 'in:'], '은행: 출금 메모 유지, 입금은 수입');
}
console.log(fail ? fail + ' failures' : 'core: all checks passed');
process.exit(fail ? 1 : 0);
