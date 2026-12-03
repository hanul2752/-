const P = require('../app/src/main/assets/js/parser.js');
const now = new Date(2026, 11, 3, 15, 0);
const cases = [
 ['[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)12/03 14:22 스타벅스 역삼점 누적1,234,000원', {issuer:'신한',kind:'card',amount:12500,date:'2026-12-03',time:'14:22',merchant:'스타벅스 역삼점',cancel:false,last4:'1234'}],
 ['[Web발신]\nKB국민카드1234승인\n홍*동님\n45,000원 일시불\n12/03 13:05\n이마트 성수점\n누적 1,500,000원', {issuer:'국민',kind:'card',amount:45000,date:'2026-12-03',time:'13:05',merchant:'이마트 성수점'}],
 ['삼성카드 승인 홍*동 8,900원 일시불 12/02 21:10 GS25 선릉점', {issuer:'삼성',kind:'card',amount:8900,date:'2026-12-02',time:'21:10',merchant:'GS25 선릉점'}],
 ['[현대카드] 취소 홍*동 12,500원 12/03 15:01 스타벅스 역삼점', {issuer:'현대',cancel:true,amount:12500,merchant:'스타벅스 역삼점'}],
 ['[Web발신]\n신한카드(1234)취소 홍*동 12,500원(일시불)12/03 14:40 스타벅스 역삼점', {issuer:'신한',cancel:true,amount:12500,merchant:'스타벅스 역삼점'}],
 ['[KB]12/01 09:00\n123456**789\n입금\n3,850,000\n(주)한빛\n잔액5,120,000', {issuer:'국민',kind:'bank',dir:'in',amount:3850000,date:'2026-12-01'}],
 ['[Web발신]\n[신한은행] 12/02 10:11 출금 550,000원 월세 잔액 1,200,000원', {issuer:'신한',kind:'bank',dir:'out',amount:550000}],
 ['롯데카드 1,200,000원 3개월 12/01 11:00 삼성전자 디지털프라자 승인', {issuer:'롯데',amount:1200000,installment:'3개월'}],
 ['[Web발신] 인증번호 [123456]를 입력해주세요', null],
 ['신한카드 승인거절 잔액부족 12,000원', null],
 ['(광고) 신한카드 이벤트 당첨 1,000원', null],
 ['[우리카드] 12/31 23:50 33,000원 일시불 쿠팡 승인', {issuer:'우리',date:'2025-12-31'}], // now=12/03 → 12/31 is future → last year
];
let fail = 0;
for (const [txt, exp] of cases) {
  const r = P.parse(txt, now);
  if (exp === null) { if (r !== null) { fail++; console.log('FAIL expected null', txt, r); } continue; }
  if (!r) { fail++; console.log('FAIL null', txt); continue; }
  for (const k in exp) if (r[k] !== exp[k]) { fail++; console.log('FAIL', k, JSON.stringify(r[k]), '!=', JSON.stringify(exp[k]), '|', txt.replace(/\n/g,' / ')); }
}
console.log(fail ? fail + ' failures' : 'parser: all ' + cases.length + ' cases passed');
process.exit(fail ? 1 : 0);
