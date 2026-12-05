// 브라우저에서 앱 화면을 실제로 조작하는 기능 테스트 (Playwright, Chromium)
const { chromium } = require('playwright');
const path = require('path'); const fs = require('fs');
const URL = 'file://' + path.resolve(__dirname, '../app/src/main/assets/index.html');
let fail = 0; const ok = (c, m) => { if (!c) { fail++; console.log('FAIL', m); } else console.log('ok  ', m); };
(async () => {
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 390, height: 860 }, acceptDownloads: true });
  const p = await ctx.newPage(); const errs = []; p.on('pageerror', e => errs.push(e.message));
  // 가짜 Native: 저장소·대기열·알림 호출을 기록
  await p.addInitScript(() => {
    window.__store = null; window.__pending = []; window.__calls = [];
    window.Native = {
      load: () => window.__store, save: t => { window.__store = t; return true; },
      pullPending: () => { const a = JSON.stringify(window.__pending); window.__pending = []; return a; },
      permStatus: () => JSON.stringify({ sms: window.__permSms !== false, noti: !!window.__permNoti, read: !!window.__permRead, post: true, bio: true }),
      notify: (t, m) => window.__calls.push(['notify', t, m]), widget: j => window.__calls.push(['widget', j]),
      setDark: () => {}, launchAction: () => '', shortcut: n => { window.__calls.push(['shortcut', n]); return 'ok'; },
      requestSms: () => window.__calls.push(['requestSms']), openNotiSettings: () => window.__calls.push(['openNotiSettings']),
      biometric: (id) => setTimeout(() => App.cb(id, JSON.stringify({ ok: true })), 10),
      saveFile: (id, name, mime, b64) => { window.__calls.push(['saveFile', name, mime, b64]); setTimeout(() => App.cb(id, '{"ok":true}'), 10); },
      openFile: (id) => setTimeout(() => App.cb(id, JSON.stringify({ ok: true, text: window.__restore })), 10),
      readSms: (id, from, to) => { window.__calls.push(['readSms', from, to]); setTimeout(() => App.cb(id, JSON.stringify(window.__readSms || { ok: true, msgs: [], scanned: 0 })), 10); },
      openFileBytes: (id) => setTimeout(() => App.cb(id, JSON.stringify({ ok: true, b64: window.__fileB64, name: 'local.xlsx' })), 10),
      pickImagesOcr: (id) => setTimeout(() => App.cb(id, JSON.stringify({ ok: true, images: window.__ocr })), 10),
      openAppSettings: () => window.__calls.push(['openAppSettings']),
      http: (id) => setTimeout(() => App.cb(id, JSON.stringify({ ok: false, error: 'offline' })), 10)
    };
  });
  await p.goto(URL); await p.waitForTimeout(400);
  ok(await p.evaluate(() => JSON.parse(window.__store).tx.length === 0), '휴대폰 첫 실행은 빈 데이터 (예시 데이터 없음)');
  await p.evaluate(() => A.sheetCheck());
  ok(await p.$$eval('.sheet .check', r => r.filter(x => x.textContent.includes('아직 받은 적 없음')).length) === 2, '점검: 처음엔 받은 기록 없음');
  await p.evaluate(() => A.closeSheet());
  // 1. 빠른 추가로 지출 입력 + 자동 분류 학습
  await p.click('.nav .plus'); await p.fill('#t-amt', '12500'); await p.fill('#t-merchant', '스타벅스 역삼점');
  await p.click('#t-cats .chip:has-text("카페·간식")'); await p.click('text=저장'); await p.waitForSelector('.sheet', { state: 'detached' });
  let st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.tx.length === 1 && st.tx[0].amount === 12500 && st.tx[0].cat === '카페·간식', '지출 입력 저장');
  ok(Object.values(st.rules).includes('카페·간식'), '상호명 분류 학습');
  await p.click('.nav .plus'); await p.fill('#t-merchant', '스타벅스 역삼점'); await p.dispatchEvent('#t-merchant', 'input');
  ok(await p.$eval('#t-cats .chip.on', e => e.textContent) === '카페·간식', '같은 상호 입력 시 항목 자동 선택');
  await p.evaluate(() => A.closeSheet());
  // 2. 수정·삭제
  await p.click('.tx >> nth=0'); await p.fill('#t-amt', '13000'); await p.click('text=저장');
  ok(await p.evaluate(() => JSON.parse(window.__store).tx[0].amount === 13000), '거래 수정');
  // 3. 문자 대기열 처리: 결제 + 같은 결제 알림 + 취소
  await p.evaluate(() => { const now = Date.now(); const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0');
    window.__pending = [
      { src: 'sms', text: `[Web발신]\n신한카드(1234)승인 홍*동 45,000원(일시불)${md} 12:00 이마트 성수점 누적45,000원`, ts: now },
      { src: 'noti', text: `신한카드 승인 45,000원 일시불 ${md} 12:01 이마트 성수점`, ts: now },
      { src: 'sms', text: `[Web발신]\n신한카드(1234)취소 홍*동 45,000원(일시불)${md} 12:30 이마트 성수점`, ts: now },
      { src: 'sms', text: '엄마: 저녁 먹었어?', ts: now }]; App.onPending(); });
  st = await p.evaluate(() => JSON.parse(window.__store));
  const auto = st.tx.filter(t => t.auto);
  ok(auto.length === 2, '문자+알림 중복 1건으로, 취소 1건 기록 (총 2건)');
  ok(auto.find(t => !t.isCancel).cancelled === true, '취소 알림이 원 결제와 연결');
  ok(st.accounts.some(a => a.kind === 'card' && a.name.includes('신한')), '카드 계좌 자동 생성');
  // 4. 예산 초과 알림
  await p.evaluate(() => A.go('budget')); await p.fill('#b-total', '10000'); await p.click('text=저장 >> nth=0');
  ok(await p.evaluate(() => window.__calls.some(c => c[0] === 'notify' && /초과/.test(c[2]))), '예산 초과 시 휴대폰 알림 호출');
  // 5. 고정지출 자동 등록
  await p.evaluate(() => A.go('fixed')); await p.click('text=+ 고정지출 추가'); await p.fill('#f-name', '넷플릭스'); await p.fill('#f-amt', '17000');
  await p.fill('#f-day', '1'); await p.evaluate(() => { const d = new Date(); d.setMonth(d.getMonth() - 2); document.getElementById('f-start').value = d.toISOString().slice(0, 7) + '-01'; });
  await p.click('.sheet >> text=저장');
  st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.tx.filter(t => t.src === 'fixed').length === 3, '시작일부터 오늘까지 고정지출 3회 자동 등록');
  await p.evaluate(() => App.onResume(1000)); st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.tx.filter(t => t.src === 'fixed').length === 3, '앱 재진입 시 중복 등록 없음');
  // 6. 메뉴 숨기기·순서·하단 메뉴
  await p.evaluate(() => A.sheetMenus()); await p.evaluate(() => A.toggleMenu('dividend', false));
  await p.evaluate(() => A.moveItem('menus', 'stats', -1));
  st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.settings.menus.find(m => m.id === 'dividend').show === false, '메뉴 숨기기 저장');
  ok(st.settings.menus.findIndex(m => m.id === 'stats') < st.settings.menus.findIndex(m => m.id === 'list'), '메뉴 순서 변경 저장');
  await p.selectOption('#bt-0', 'stats'); st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.settings.bottom[1] === 'stats', '하단 메뉴 지정');
  await p.evaluate(() => A.closeSheet()); ok(await p.$$eval('.nav button', bs => bs.some(b => b.textContent.includes('통계'))), '하단 메뉴에 반영');
  ok(await p.evaluate(() => { A.sheetAll(); const t = document.querySelector('.menu-grid').textContent; A.closeSheet(); return !t.includes('배당금') && t.includes('설정') && t.includes('홈'); }), '숨긴 메뉴는 전체 메뉴에서 빠지고 홈·설정은 유지');
  // 7. 이체 → 수입·지출 아님
  await p.evaluate(() => { S_ = null; });
  const before = await p.evaluate(() => Core.sumMonth(JSON.parse(window.__store), Core.monthOf(Core.todayStr())).out);
  await p.evaluate(() => A.editAcct('', 'bank')); await p.fill('#a-name', '국민은행'); await p.fill('#a-open', '1000000'); await p.click('.sheet >> text=저장');
  await p.evaluate(() => A.go('debts')); await p.click('text=카드대금 납부'); await p.fill('#t-amt', '50000'); await p.click('.sheet >> text=저장');
  st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.tx.some(t => t.type === 'transfer') && require_same(before, await p.evaluate(() => Core.sumMonth(JSON.parse(window.__store), Core.monthOf(Core.todayStr())).out)), '카드대금 납부는 지출로 다시 집계 안 함');
  // 8. 비밀번호 잠금
  await p.evaluate(() => A.setPin()); await p.fill('#pin-new', '1234'); await p.fill('#pin-new2', '1234'); await p.click('.sheet >> text=저장');
  await p.evaluate(() => App.onResume(60000)); ok(await p.$('#lock') !== null, '30초 넘게 나갔다 오면 잠금 화면');
  for (const k of ['9', '9', '9', '9']) await p.click(`.pad button:text-is("${k}")`); await p.click('.lock >> text=확인');
  ok(await p.$('#lock') !== null, '틀린 비밀번호는 통과 못 함');
  for (const k of ['1', '2', '3', '4']) await p.click(`.pad button:text-is("${k}")`);
  ok(await p.$('#lock') === null, '맞는 비밀번호로 해제');
  // 9. 백업·엑셀·복원
  await p.evaluate(() => A.go('settings')); await p.click('text=백업 파일 저장'); await p.waitForTimeout(50);
  const bk = await p.evaluate(() => window.__calls.find(c => c[0] === 'saveFile' && c[2] === 'application/json'));
  const bkJson = JSON.parse(Buffer.from(bk[3], 'base64').toString('utf8'));
  ok(bkJson.tx.length === st.tx.length && bkJson.settings.kiwoom.secretKey === '', '백업 파일 생성 (키 제외)');
  await p.click('text=엑셀(.xlsx)로 내보내기'); await p.waitForTimeout(50);
  const xl = await p.evaluate(() => window.__calls.find(c => c[0] === 'saveFile' && c[1].endsWith('.xlsx')));
  const xlPath = process.argv[2] || path.join(__dirname, 'out.xlsx'); fs.writeFileSync(xlPath, Buffer.from(xl[3], 'base64'));
  ok(fs.statSync(xlPath).size > 1000, '엑셀 파일 생성: ' + xlPath);
  await p.evaluate(j => { window.__restore = j; }, JSON.stringify({ ...bkJson, tx: bkJson.tx.slice(0, 1) }));
  await p.click('text=백업 복원'); await p.waitForTimeout(50); await p.click('.sheet >> text=복원');
  ok(await p.evaluate(() => JSON.parse(window.__store).tx.length === 1), '백업 복원');
  // 10. 바로가기·위젯·다크모드
  await p.fill('#sc-name', '하늘'); await p.click('text=바로가기 만들기');
  ok(await p.evaluate(() => window.__calls.some(c => c[0] === 'shortcut' && c[1] === '하늘가계부')), "'하늘가계부' 바로가기 요청");
  ok(await p.$eval('.top h1', e => e.textContent) === '설정' && await p.evaluate(() => { A.go('home'); return document.querySelector('.top h1').textContent; }) === '가계부', '앱 안의 제목은 그대로 "가계부"');
  ok(await p.evaluate(() => window.__calls.some(c => c[0] === 'widget')), '위젯 갱신 호출');
  await p.evaluate(() => A.theme('dark')); ok(await p.evaluate(() => document.documentElement.dataset.theme === 'dark'), '다크모드');
  // 11. 폴드 펼침 화면(2단)
  await p.setViewportSize({ width: 880, height: 1000 }); await p.evaluate(() => A.go('home'));
  ok(await p.evaluate(() => getComputedStyle(document.querySelector('.cols')).gridTemplateColumns.split(' ').length === 2), '넓은 화면에서 2단 배치');
  await p.setViewportSize({ width: 344, height: 880 });
  for (const pg of ['home', 'calendar', 'list', 'stats', 'budget', 'fixed', 'assets', 'debts', 'invest', 'cards', 'settings']) { await p.evaluate(x => A.go(x), pg); if (await p.evaluate(() => document.documentElement.scrollWidth > innerWidth)) { fail++; console.log('FAIL 폴드 접힘(344px) 가로 넘침', pg); } }
  console.log('ok   폴드 접힘 화면(344px) 전 페이지 가로 넘침 점검');
  // 12. 카드 등록 → 이번 달 문자 불러오기
  await p.evaluate(() => { const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0'); const ts = d.getTime();
    window.__readSms = { ok: true, scanned: 120, msgs: [
      { text: `[Web발신]\n현대카드 승인 홍*동 33,000원 일시불 ${md} 09:10 쿠팡`, ts: ts - 3000 },
      { text: `[Web발신]\n현대카드 승인 홍*동 4,500원 일시불 ${md} 09:30 메가커피`, ts: ts - 2000 },
      { text: `[Web발신]\n현대카드 취소 홍*동 4,500원 ${md} 09:40 메가커피`, ts: ts - 1000 },
      { text: `[Web발신]\n삼성카드 승인 홍*동 9,000원 일시불 ${md} 10:00 다른카드`, ts: ts } ] }; window.__smsOk = window.__readSms; });
  await p.evaluate(() => A.go('cards')); await p.click('text=+ 카드 등록');
  await p.selectOption('#a-issuer', '현대');
  ok(await p.inputValue('#a-name') === '현대카드', '카드사 고르면 이름 자동 입력');
  await p.fill('#a-pay', '25'); await p.click('.sheet >> text=저장');
  ok(await p.isVisible('text=문자에서 불러오기'), '카드 등록 직후 불러오기 안내');
  await p.click('.sheet >> text=문자에서 불러오기'); await p.waitForTimeout(80);
  const rs = await p.evaluate(() => window.__calls.find(c => c[0] === 'readSms'));
  const fromD = new Date(Number(rs[1]));
  ok(fromD.getDate() === 1 && fromD.getHours() === 0 && typeof rs[1] === 'string', '이번 달 1일 0시부터 조회');
  ok(await p.$$eval('.sheet label.tx', l => l.length) === 3, '현대카드 문자만 3건 표시 (삼성 제외)');
  await p.click('.sheet >> text=/선택한 3건 등록/'); await p.waitForTimeout(50);
  st = await p.evaluate(() => JSON.parse(window.__store));
  const hd = st.accounts.find(a => a.name === '현대카드');
  ok(hd && hd.issuer === '현대' && hd.payDay === 25, '카드 등록 정보 저장');
  const hdTx = st.tx.filter(t => t.acct === hd.id);
  ok(hdTx.length === 3 && hdTx.find(t => t.merchant === '메가커피' && !t.isCancel).cancelled === true, '결제 2건 + 취소 1건 등록, 취소 연결');
  await p.evaluate(() => A.closeSheet());
  await p.evaluate(() => A.smsImport(JSON.parse(window.__store).accounts.find(a => a.name === '현대카드').id)); await p.waitForTimeout(80);
  ok(await p.$$eval('.sheet .tag', t => t.filter(x => x.textContent === '이미 등록됨').length) === 3 && await p.isVisible('text=선택한 0건 등록'), '다시 불러오면 모두 이미 등록됨');
  await p.evaluate(() => { window.__readSms = { ok: false, error: 'blocked' }; A.smsImport(JSON.parse(window.__store).accounts.find(a => a.name === '현대카드').id); }); await p.waitForTimeout(80);
  ok(await p.isVisible('text=앱 설정 열기'), '권한 거부 시 앱 설정 안내');
  await p.evaluate(() => A.closeSheet());
  // 13. 지역화폐 앱 내역 가져오기 (내보내기 파일 + 캡처)
  const xlsxPath = process.argv[3];
  if (xlsxPath) {
    await p.evaluate(b64 => { window.__fileB64 = b64; }, fs.readFileSync(xlsxPath).toString('base64'));
    await p.evaluate(() => A.go('assets')); await p.click('text=지역화폐·카드 앱 내역 가져오기');
    await p.click('.sheet >> text=+ 지역화폐·선불카드 계좌 추가'); await p.fill('#a-name', '경기지역화폐'); await p.click('.sheet >> text=저장');
    await p.evaluate(() => A.sheetImport(JSON.parse(window.__store).accounts.find(a => a.name === '경기지역화폐').id));
    await p.click('text=내보내기 파일 선택 (CSV·엑셀)'); await p.waitForTimeout(150);
    ok(await p.$$eval('.sheet .card', c => c.length) === 4, '엑셀 4건 인식 (결제 2, 취소 1, 충전 1)');
    ok(await p.isVisible('text=선택한 3건 등록'), '충전은 기본 체크 해제');
    await p.fill('.sheet .card >> nth=0 >> input[aria-label="가맹점"]', '김밥나라'); await p.press('.sheet .card >> nth=0 >> input[aria-label="가맹점"]', 'Tab');
    await p.click('.sheet .card >> nth=3 >> input[type=checkbox]'); await p.waitForTimeout(80);
    ok(await p.isVisible('#ri-from'), '충전 체크 시 출금 계좌 선택 표시');
    await p.click('text=선택한 4건 등록'); await p.waitForTimeout(80);
    st = await p.evaluate(() => JSON.parse(window.__store));
    const gg = st.accounts.find(a => a.name === '경기지역화폐');
    const gtx = st.tx.filter(t => t.acct === gg.id || t.toAcct === gg.id);
    ok(gg.kind === 'prepaid' && gtx.length === 4, '지역화폐 계좌로 4건 등록');
    ok(gtx.some(t => t.merchant === '김밥나라') && gtx.some(t => t.type === 'transfer' && t.toAcct === gg.id), '고친 가맹점명 반영, 충전은 이체');
    ok(gtx.find(t => t.merchant === '동네약국' && !t.isCancel).cancelled === true, '취소 연결');
    await p.evaluate(() => A.closeSheet());
    // 캡처
    await p.evaluate(() => { const L = (text, x, y) => ({ text, x, y, w: 100, h: 20 }); const d = new Date(); const md = (d.getMonth() + 1) + '.' + String(d.getDate()).padStart(2, '0');
      window.__ocr = [{ lines: [L(md + ' (목)', 20, 60), L('수원 통닭', 20, 100), L('-18,000원', 260, 100), L('19:30 결제', 20, 125)] }]; });
    await p.evaluate(() => A.sheetImport(JSON.parse(window.__store).accounts.find(a => a.name === '경기지역화폐').id));
    await p.click('text=캡처 화면 선택 (여러 장 가능)'); await p.waitForTimeout(100);
    ok(await p.inputValue('.sheet .card >> nth=0 >> input[aria-label="가맹점"]') === '수원 통닭', '캡처에서 가맹점·금액 인식');
    await p.click('text=선택한 1건 등록'); await p.waitForTimeout(50);
    st = await p.evaluate(() => JSON.parse(window.__store));
    ok(st.tx.some(t => t.merchant === '수원 통닭' && t.amount === 18000 && t.time === '19:30'), '캡처 거래 등록');
    await p.evaluate(() => A.closeSheet());
  }
  // 14. 홈: 문자 권한 안내 + 모든 카드 문자 한 번에 불러오기
  await p.setViewportSize({ width: 390, height: 860 });
  await p.evaluate(() => { window.__permSms = false; A.go('home'); });
  ok(await p.isVisible('text=눌러서 문자 권한 허용'), '문자 권한 없으면 홈에 안내');
  await p.click('text=눌러서 문자 권한 허용');
  ok(await p.evaluate(() => window.__calls.some(c => c[0] === 'requestSms')), '안내 누르면 권한 요청');
  await p.evaluate(() => { window.__permSms = true; App.onPerm('sms', true, false); }); await p.waitForTimeout(50);
  ok(!(await p.isVisible('text=눌러서 문자 권한 허용')), '허용 후 안내 사라짐');
  await p.evaluate(() => { window.__permSms = false; App.onPerm('sms', false, true); }); await p.waitForTimeout(50);
  ok(await p.isVisible('.sheet >> text=앱 설정 열기'), '권한 막힘이면 앱 설정 안내');
  await p.evaluate(() => { window.__permSms = true; window.__readSms = window.__smsOk; A.closeSheet(); A.go('home'); });
  await p.click('text=카드 문자 불러오기 (이번 달)'); await p.waitForTimeout(100);
  ok(await p.$$eval('.sheet label.tx', l => l.length) === 4, '홈 버튼: 모든 카드 문자 4건 표시');
  ok(await p.$$eval('.sheet .tag', t => t.filter(x => x.textContent === '이미 등록됨').length) === 3, '이미 등록된 현대카드 3건 표시만');
  ok(await p.isVisible('.sheet >> text=삼성카드 (새 카드)') && await p.isVisible('text=선택한 1건 등록'), '처음 보는 카드는 새 카드로 표시');
  await p.click('.sheet label.tx >> nth=0 >> input'); await p.waitForTimeout(50);
  ok(await p.isVisible('text=선택한 2건 등록'), '체크 변경 반영');
  await p.click('.sheet label.tx >> nth=0 >> input'); await p.click('text=선택한 1건 등록'); await p.waitForTimeout(80);
  st = await p.evaluate(() => JSON.parse(window.__store));
  const ss = st.accounts.find(a => a.issuer === '삼성' && a.kind === 'card');
  ok(ss && st.tx.some(t => t.acct === ss.id && t.amount === 9000), '삼성카드 자동 추가 + 결제 등록');
  await p.evaluate(() => A.closeSheet());
  // 15. 알림 접근 안내 (문자 권한이 있을 때 다음 순서로)
  await p.waitForTimeout(700); await p.evaluate(() => { A.closeSheet(); A.go('home'); });
  ok(await p.isVisible('text=알림 접근 허용') && !(await p.isVisible('text=눌러서 문자 권한 허용')), '문자 권한 있으면 알림 접근 안내');
  await p.click('text=알림 접근 허용'); await p.click('.sheet >> text=알림 접근 설정 열기');
  ok(await p.evaluate(() => window.__calls.some(c => c[0] === 'openNotiSettings')) && !(await p.isVisible('.sheet')), '알림 접근 설정 열기');
  await p.evaluate(() => { window.__permNoti = true; App.onResume(1000); });
  ok(!(await p.isVisible('text=알림 접근 허용')), '허용하고 돌아오면 안내 사라짐');
  await p.evaluate(() => { window.__permNoti = false; App.onResume(1000); });
  await p.click('text=알림 접근 허용'); await p.click('.sheet >> text=알림 인식은 쓰지 않기');
  ok(!(await p.isVisible('text=알림 접근 허용')) && await p.evaluate(() => JSON.parse(window.__store).settings.autoRecord.noti === false), '안 쓰기 선택 시 안내 숨김·설정 꺼짐');
  // 16. 자동 기록 점검
  await p.evaluate(() => { A.go('settings'); }); await p.click('text=자동 기록 점검 (안 될 때 원인 보기)');
  ok(await p.isVisible('.sheet >> text=켜짐 · 권한 허용됨') && await p.isVisible('.sheet >> text=설정이 꺼져 있어요'), '점검: 문자 켜짐, 알림 꺼짐 표시');
  ok(await p.isVisible('.sheet >> text=/이미 기록된 결제라 건너뜀/'), '점검: 같은 결제 알림은 건너뜀으로 표시');
  await p.evaluate(() => { const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0');
    window.__pending = [{ src: 'sms', pkg: 'sms', text: `[Web발신]\n국민카드 승인 홍*동 5,500원 일시불 ${md} 11:11 파리바게뜨`, ts: Date.now() },
      { src: 'noti', pkg: 'com.kakao.talk', text: 'OO페이 결제 완료 12,000원 이용해 주셔서 감사', ts: Date.now() }];
    A.closeSheet(); App.onPending(); A.sheetCheck(); });
  ok(await p.isVisible('.sheet >> text=/문자 · 기록됨|기록됨/'), '점검: 마지막 문자 기록됨');
  ok(await p.isVisible('.sheet >> text=/카카오톡 · 설정이 꺼져 있어 무시함/'), '점검: 알림 꺼져서 무시한 것 표시');
  await p.click('.sheet >> button:has-text("켜기")');
  ok(await p.isVisible('.sheet >> text=알림 접근 설정 열기') && await p.evaluate(() => JSON.parse(window.__store).settings.autoRecord.noti === true), '점검: 켜기 누르면 알림 설정 켜고 안내');
  await p.evaluate(() => A.closeSheet());
  // 17. NH농협카드 여러 줄 문자(LMS) 불러오기 + 모르는 형식은 인식 실패 목록으로
  await p.evaluate(() => { const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0'); const ts = d.getTime();
    window.__readSms = { ok: true, scanned: 40, msgs: [
      { text: `[Web발신]\nNH카드1*3*승인\n안*우\n21,000원 일시불\n${md} 00:01\n한국도로교통공단 청주운전면허시험장`, ts: ts - 2000, mms: true },
      { text: `[Web발신]\nNH카드1*3*승인\n안*우 4,500원 일시불\nNH포인트 9적립예정\n${md} 00:02\n이마트24 하복대점`, ts: ts - 1000, mms: true },
      { text: 'XX페이 결제완료 7,700원 감사합니다', ts } ] }; A.go('home'); });
  await p.click('text=카드 문자 불러오기 (이번 달)'); await p.waitForTimeout(100);
  ok(await p.isVisible('.sheet >> text=농협카드 (새 카드)') && await p.isVisible('text=선택한 2건 등록'), 'NH카드 여러 줄 문자 2건 인식 (새 카드)');
  ok(await p.isVisible('.sheet >> text=/형식을 몰라 빠진 결제 문자 1건/'), '모르는 형식 1건 안내');
  await p.click('text=선택한 2건 등록'); await p.waitForTimeout(80);
  st = await p.evaluate(() => JSON.parse(window.__store));
  const nh = st.accounts.find(a => a.issuer === '농협' && a.kind === 'card');
  ok(nh && st.tx.filter(t => t.acct === nh.id).length === 2 && st.tx.some(t => t.merchant === '이마트24 하복대점' && t.amount === 4500), 'NH카드 결제 2건 등록');
  ok(st.unparsed.some(u => u.text.startsWith('XX페이')), '모르는 형식은 인식 실패 목록에 저장');
  await p.waitForTimeout(700); await p.evaluate(() => A.closeSheet());
  // 18. 앱을 열 때 문자함 자동 확인 (권한 있을 때만, 이미 등록된 건 제외)
  const callsBefore = await p.evaluate(() => window.__calls.filter(c => c[0] === 'readSms').length);
  await p.evaluate(() => { const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0'); const ts = d.getTime();
    window.__readSms.msgs.push({ text: `[Web발신]\nNH카드1*3*승인\n안*우\n18,000원 일시불\n${md} 00:03\n공주칼국수`, ts: ts, mms: true }); App.onResume(1000); });
  await p.waitForTimeout(500);
  ok(await p.evaluate(n => window.__calls.filter(c => c[0] === 'readSms').length === n, callsBefore), '문자 읽기 권한 없으면 자동 확인 안 함');
  await p.evaluate(() => { window.__permRead = true; App.onResume(1000); }); await p.waitForTimeout(500);
  st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.tx.filter(t => t.merchant === '공주칼국수' && t.amount === 18000).length === 1 && st.tx.filter(t => t.merchant === '이마트24 하복대점').length === 1, '앱 열 때 새 문자만 자동 기록 (이미 등록된 건 그대로)');
  ok(st.autoLog.scan && st.autoLog.scan.added === 1 && st.autoScan > 0, '자동 확인 기록 저장');
  await p.evaluate(() => App.onResume(1000)); await p.waitForTimeout(300);
  ok(await p.evaluate(() => JSON.parse(window.__store).tx.filter(t => t.merchant === '공주칼국수').length === 1), '연속으로 열어도 중복 등록 없음');
  await p.evaluate(() => { A.closeSheet(); A.sheetCheck(); });
  ok(await p.isVisible('.sheet >> text=/1건 자동 기록/'), '점검 화면에 문자함 확인 결과 표시');
  await p.evaluate(() => A.closeSheet());
  // 19. 채팅+ 문자: 문자함에 없을 때 안내 → 문자 화면 캡처로 가져오기
  await p.evaluate(() => { window.__readSms = { ok: true, scanned: 14, msgs: [] }; A.go('home'); });
  await p.click('text=카드 문자 불러오기 (이번 달)'); await p.waitForTimeout(100);
  ok(await p.isVisible('.sheet >> text=/이번 달 문자 14건 안에는 카드 결제 문자가 없어요/') && await p.isVisible('.sheet >> text=/채팅\+/'), '문자함에 없으면 채팅+ 이유 안내');
  await p.evaluate(() => { const L = (text, x, y, w = 100, h = 20) => ({ text, x, y, w, h }); const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0');
    window.__ocr = [{ lines: [L('확인된 발신번호', 50, 200), L('알림', 45, 240), L('[Web발신]', 45, 270), L('NH카드1*3*승인', 45, 292), L('안*우', 45, 314),
      L('31.000원 일시불', 45, 336), L(md + ' 00:05', 45, 358), L('청주 오리집', 45, 380), L('오후 12:05', 30, 410),
      L('[Web발신]', 45, 460), L('NH카드1*3*승인', 45, 482), L('안*우', 45, 504), L('18,000원 일시불', 45, 526), L(md + ' 00:03', 45, 548), L('공주칼국수', 45, 570)] }]; });
  await p.click('.sheet >> text=문자 화면 캡처로 가져오기'); await p.waitForTimeout(150);
  ok(await p.isVisible('.sheet >> text=/캡처 1장에서 카드 결제 문자 2건/'), '문자 캡처에서 말풍선 2건 인식');
  ok(await p.isVisible('text=선택한 1건 등록') && await p.$$eval('.sheet .tag', t => t.some(x => x.textContent === '이미 등록됨')), '이미 기록된 공주칼국수는 제외');
  await p.click('text=선택한 1건 등록'); await p.waitForTimeout(80);
  st = await p.evaluate(() => JSON.parse(window.__store));
  ok(st.tx.some(t => t.merchant === '청주 오리집' && t.amount === 31000 && t.acct === st.accounts.find(a => a.issuer === '농협' && a.kind === 'card').id), '캡처 결제 NH카드로 등록 (쉼표 오인식 보정)');
  await p.waitForTimeout(700); await p.evaluate(() => A.closeSheet());
  // 일반 '캡처 화면 선택'에 문자 캡처를 넣어도 문자 방식으로 처리
  await p.evaluate(() => A.sheetImport()); await p.click('text=캡처 화면 선택 (여러 장 가능)'); await p.waitForTimeout(150);
  ok(await p.isVisible('.sheet >> text=/카드 결제 문자 2건/') && await p.isVisible('text=선택한 0건 등록'), '일반 캡처 가져오기에서도 문자 캡처 자동 인식 (모두 이미 등록됨)');
  await p.evaluate(() => A.closeSheet());
  // 20. 복사한 결제 문자 감지
  const md0 = await p.evaluate(() => { const d = new Date(); return (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0'); });
  await p.evaluate(() => App.onClip('오늘 저녁 7시에 만나요'));
  ok(!(await p.isVisible('.sheet')), '결제 문자가 아닌 복사는 무시');
  await p.evaluate(md => App.onClip(`[Web발신]\nNH카드1*3*승인\n안*우\n9,900원 일시불\n${md} 00:07\n청주 빵집\n[Web발신]\nNH카드1*3*승인\n안*우\n18,000원 일시불\n${md} 00:03\n공주칼국수`), md0);
  await p.waitForTimeout(80);
  ok(await p.isVisible('.sheet >> text=/복사한 문자에서 카드 결제 2건/') && await p.isVisible('text=선택한 1건 등록'), '여러 개 복사 → 2건 인식, 이미 등록된 1건 제외');
  await p.click('text=선택한 1건 등록'); await p.waitForTimeout(80);
  ok(await p.evaluate(() => JSON.parse(window.__store).tx.some(t => t.merchant === '청주 빵집' && t.amount === 9900 && t.src === 'clip')), '복사한 결제 등록');
  await p.waitForTimeout(700); await p.evaluate(() => A.closeSheet());
  await p.evaluate(() => A.sheetAll());
  await p.evaluate(md => App.onClip(`[Web발신]\nNH카드1*3*승인\n안*우\n2,500원 일시불\n${md} 00:09\n동네 문구`), md0);
  ok(!(await p.isVisible('.sheet >> text=/복사한 문자에서/')), '다른 창이 열려 있으면 기다림');
  await p.evaluate(() => A.closeSheet()); await p.waitForTimeout(400);
  ok(await p.isVisible('.sheet >> text=/복사한 문자에서 카드 결제 1건/'), '창을 닫으면 이어서 물어봄');
  await p.evaluate(() => A.closeSheet());
  await p.evaluate(() => { A.go('settings'); }); await p.click('#s-clip + span');
  await p.evaluate(md => App.onClip(`[Web발신]\nNH카드1*3*승인\n안*우\n3,300원 일시불\n${md} 00:11\n꽃집`), md0);
  ok(!(await p.isVisible('.sheet')) && await p.evaluate(() => JSON.parse(window.__store).settings.autoRecord.clip === false), '설정 끄면 감지 안 함');
  // 21. + 입력 화면에서 캡처로 입력
  await p.evaluate(() => { const L = (text, x, y, w = 100, h = 20) => ({ text, x, y, w, h }); const d = new Date(); const md = (d.getMonth() + 1) + '/' + String(d.getDate()).padStart(2, '0');
    window.__ocr = [{ lines: [L('[Web발신]', 45, 270), L('NH카드1*3*승인', 45, 292), L('안*우', 45, 314), L('6,600원 일시불', 45, 336), L(md + ' 00:13', 45, 358), L('청주 분식', 45, 380)] }];
    A.closeSheet(); A.go('home'); });
  await p.click('.nav .plus'); ok(await p.isVisible('.sheet >> text=캡처로 입력 (결제 문자·이용내역 화면)'), '+ 입력 화면에 캡처 버튼');
  await p.click('.sheet >> text=캡처로 입력 (결제 문자·이용내역 화면)'); await p.waitForTimeout(150);
  ok(await p.isVisible('.sheet >> text=/캡처 1장에서 카드 결제 문자 1건/'), '+ 에서 결제 문자 캡처 인식');
  await p.click('text=선택한 1건 등록'); await p.waitForTimeout(80);
  ok(await p.evaluate(() => JSON.parse(window.__store).tx.some(t => t.merchant === '청주 분식' && t.amount === 6600)), '+ 캡처 결제 등록');
  await p.waitForTimeout(700); await p.evaluate(() => A.closeSheet());
  // 이용내역(앱 화면) 캡처는 입력 화면에서 고른 결제 수단으로
  await p.evaluate(() => { const L = (text, x, y) => ({ text, x, y, w: 100, h: 20 }); const d = new Date(); const md = (d.getMonth() + 1) + '.' + String(d.getDate()).padStart(2, '0');
    window.__ocr = [{ lines: [L(md + ' (토)', 20, 60), L('시장 떡집', 20, 100), L('-7,000원', 260, 100), L('10:30 결제', 20, 125)] }]; });
  await p.click('.nav .plus'); await p.selectOption('#t-acct', { label: '경기지역화폐' }).catch(async () => { const v = await p.evaluate(() => JSON.parse(window.__store).accounts.find(a => a.name === '경기지역화폐').id); await p.selectOption('#t-acct', v); });
  await p.click('.sheet >> text=캡처로 입력 (결제 문자·이용내역 화면)'); await p.waitForTimeout(150);
  ok(await p.isVisible('.sheet >> text=/경기지역화폐 · 가져오기/') && await p.inputValue('.sheet .card >> nth=0 >> input[aria-label="가맹점"]') === '시장 떡집', '+ 에서 이용내역 캡처는 고른 결제 수단으로');
  await p.evaluate(() => A.closeSheet());
  // 기존 거래 수정 화면에는 버튼 없음
  await p.evaluate(() => A.go('list')); await p.click('.tx >> nth=0'); ok(!(await p.isVisible('.sheet >> text=캡처로 입력 (결제 문자·이용내역 화면)')), '수정 화면에는 캡처 버튼 없음');
  await p.evaluate(() => A.closeSheet());
  // 22. 은행 앱 이용내역 캡처 (+ 입력에서 은행 선택): 잔액 줄 제외, 입금은 수입
  await p.evaluate(() => { const B = (text, x, y, w = 150, h = 40) => ({ text, x, y, w, h }); const d = new Date(); const md = (d.getMonth() + 1) + '.' + String(d.getDate()).padStart(2, '0');
    window.__ocr = [{ lines: [B(md, 60, 65), B('문성웅', 60, 180, 140, 50), B('-10,000원', 780, 180, 240, 50), B('14:59', 60, 265), B('680,970원', 825, 268, 195),
      B('유종인', 60, 550, 140, 50), B('-50,000원', 780, 550, 240, 50), B('10:18 #자동이체', 60, 642, 300), B('670,970원', 825, 642, 195),
      B('이자', 60, 932, 140, 50), B('+120원', 800, 932, 220, 50), B('10:11', 60, 1023), B('670,850원', 825, 1023, 195)] }]; A.go('home'); });
  await p.click('.nav .plus'); { const v = await p.evaluate(() => JSON.parse(window.__store).accounts.find(a => a.name === '국민은행').id); await p.selectOption('#t-acct', v); }
  await p.click('.sheet >> text=캡처로 입력 (결제 문자·이용내역 화면)'); await p.waitForTimeout(150);
  ok(await p.$$eval('.sheet .card', c => c.length) === 3 && await p.isVisible('text=선택한 3건 등록'), '은행 캡처: 잔액 줄 빼고 3건 (입금 포함 체크)');
  ok(await p.isVisible('.sheet >> text=#자동이체') && await p.$$eval('.sheet .card select', ss => ss.map(x => x.options[x.selectedIndex].text).join(',')) === '출금,출금,입금', '은행 캡처: 태그 표시, 출금/입금 구분');
  await p.click('text=선택한 3건 등록'); await p.waitForTimeout(80);
  st = await p.evaluate(() => JSON.parse(window.__store));
  const kb = st.accounts.find(a => a.name === '국민은행');
  ok(st.tx.some(t => t.acct === kb.id && t.merchant === '문성웅' && t.type === 'out' && t.amount === 10000 && t.time === '14:59') &&
     st.tx.some(t => t.acct === kb.id && t.merchant === '유종인' && t.memo === '자동이체') && st.tx.some(t => t.acct === kb.id && t.type === 'in' && t.amount === 120), '은행 캡처: 출금 2·입금 1 등록, 시간·메모');
  ok(!st.tx.some(t => t.amount === 680970 || t.amount === 670970), '잔액은 거래로 등록 안 됨');
  await p.waitForTimeout(700); await p.evaluate(() => A.closeSheet());
  ok(errs.length === 0, '스크립트 오류 없음 ' + errs.join(' | '));
  await b.close(); console.log(fail ? fail + ' failures' : 'e2e: all passed'); process.exit(fail ? 1 : 0);
})();
function require_same(a, b) { return a === b; }
