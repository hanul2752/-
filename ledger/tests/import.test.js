const I = require('../app/src/main/assets/js/import.js'); const fs = require('fs');
const SP = process.argv[2]; const now = new Date(2026, 11, 3, 15, 0);
let fail = 0; const eq = (a, b, m) => { if (JSON.stringify(a) !== JSON.stringify(b)) { fail++; console.log('FAIL', m, JSON.stringify(a), '!=', JSON.stringify(b)); } };
(async () => {
  const brief = r => r.map(x => [x.date, x.time, x.merchant, x.amount, x.cancel ? 'C' : x.charge ? 'Q' : 'P'].join('|'));
  // XLSX (openpyxl로 만든 압축 파일, 날짜 셀, 제목 줄 포함)
  if (SP) {
    const x = await I.fromFile(new Uint8Array(fs.readFileSync(SP + '/local.xlsx')), 'local.xlsx', now);
    eq(brief(x.records), ['2026-12-01|12:30|김밥나라 수원점|6500|P', '2026-12-02|09:05|동네약국|12000|P', '2026-12-02|10:00|동네약국|12000|C', '2026-12-02|18:00|충전|100000|Q'], 'xlsx 지역화폐 내역');
    const c = await I.fromFile(new Uint8Array(fs.readFileSync(SP + '/local-euckr.csv')), 'a.csv', now);
    eq(brief(c.records), ['2026-12-01|12:30|김밥나라, 수원점|6500|P', '2026-12-03|08:10|빵집|4200|P', '2026-12-03|08:20|빵집|4200|C'], 'EUC-KR CSV');
  }
  const r2 = await I.fromFile(new TextEncoder().encode('날짜\t내용\t금액\n12/02\t편의점\t-3,300원\n12/02\t충전\t+50,000원\n12/01\t카페\t-4,500원'), 'x.txt', now);
  eq(brief(r2.records), ['2026-12-02||편의점|3300|P', '2026-12-02||충전|50000|Q', '2026-12-01||카페|4500|P'], '탭 구분, +/- 금액(+는 충전)');
  eq((await I.fromFile(new TextEncoder().encode('a,b\n1,2'), 'x.csv', now)).error, 'header', '열을 못 찾으면 오류');
  // OCR 레이아웃 1: 날짜 머리 + [가맹점 ... 금액] + 아래 시간 줄
  const L = (text, x, y, w = 100, h = 20) => ({ text, x, y, w, h });
  const ocr1 = [L('사용내역', 20, 10), L('12.03 (수)', 20, 60), L('GS25 수원역점', 20, 100), L('-4,800원', 260, 101), L('14:22 결제', 20, 125),
    L('파리바게뜨', 20, 170), L('-12,000원', 260, 170), L('09:10 결제취소', 20, 195),
    L('12.02 (화)', 20, 240), L('충전', 20, 280), L('+100,000원', 260, 280), L('잔액 93,200원', 20, 600)];
  eq(brief(I.fromOcr(ocr1, now)), ['2026-12-03|14:22|GS25 수원역점|4800|P', '2026-12-03|09:10|파리바게뜨|12000|C', '2026-12-02||충전|100000|Q'], 'OCR 날짜 머리형');
  // OCR 레이아웃 2: 가맹점 줄, 그 아래 [날짜 시간 | 금액]
  const ocr2 = [L('동백식당', 20, 100), L('2026.12.01 12:05', 20, 125), L('9,000원', 260, 126), L('씨유 부산점', 20, 170), L('2026.12.02 08:40', 20, 195), L('1,500원', 260, 195)];
  eq(brief(I.fromOcr(ocr2, now)), ['2026-12-01|12:05|동백식당|9000|P', '2026-12-02|08:40|씨유 부산점|1500|P'], 'OCR 가맹점 위·날짜 아래형');
  eq(I.parseDateStr(46357.5).date, '2026-12-01', '엑셀 날짜 일련번호');
  // 문자 앱 캡처 (채팅+ NH카드 말풍선, 화면 녹화 프레임 모양: 위쪽 잘린 말풍선, 날짜 칩 겹침, 보낸 시각 줄)
  const P = require('../app/src/main/assets/js/parser.js');
  const msg = [L('12/03 13:45', 40, 100), L('(사)경찰공제회', 40, 125), L('오후 1:45', 30, 160),
    L('확인된 발신번호', 50, 200), L('알림', 45, 240), L('[Web발신]', 45, 270), L('NH카드1*3*승인', 45, 292), L('2026년 12월 3일', 230, 292, 120), L('안*우', 45, 314),
    L('21.000원 일시불', 45, 336), L('12/03 13:57', 45, 358), L('한국도로교통공단 청주운전면허시험장', 45, 380, 260), L('오후 1:57', 30, 410),
    L('12월 4일 금요일', 150, 450), L('확인된 발신번호', 50, 490), L('알림', 45, 530), L('[Web발신]', 45, 560), L('NH카드1*3*승인', 45, 582), L('안*우 4,500원 일시불', 45, 604),
    L('NH포인트 9적립예정', 45, 626), L('12/04 13:00', 45, 648), L('공주칼국수', 45, 670), L('오후 1:00', 30, 700),
    L('[Web발신]', 45, 760), L('NH카드1*3*승인', 45, 782), L('안*우', 45, 804)];
  const blocks = I.msgBlocks(msg);
  eq(blocks.map(b => { const p = P.parse(b.text, now); return p && [p.issuer, p.amount, p.date, p.time, p.merchant].join('|'); }),
    ['농협|21000|2026-12-03|13:57|한국도로교통공단 청주운전면허시험장', '농협|4500|2026-12-04|13:00|공주칼국수'], '문자 캡처: 말풍선 2건 복원 (잘린 말풍선·날짜 칩·쉼표 오인식 처리)');
  eq(I.msgBlocks(msg.concat(msg)).length, 2, '문자 캡처: 겹친 캡처 중복 제거');
  console.log(fail ? fail + ' failures' : 'import: all checks passed'); process.exit(fail ? 1 : 0);
})();
