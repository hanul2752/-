/* 카드 결제·은행 입출금 문자/앱 알림 파서.
 * 카드사·은행마다 문구가 달라 규칙 기반으로 최대한 넓게 인식한다.
 * 인식하지 못한 문자는 null을 돌려주며, 앱에서 '인식 실패' 목록으로 보여준다. */
(function (root) {
  'use strict';

  const CARD_ISSUERS = ['신한', 'KB국민', '국민', '삼성', '현대', '롯데', '하나', '우리', 'BC', '비씨', 'NH농협', 'NH', '농협', 'IBK기업', '기업', '씨티', '카카오뱅크', '카카오페이', '토스', '케이뱅크', '수협', '광주', '전북', '제주', '부산', '경남', '대구', 'DGB', 'BNK', '우체국', '새마을', '신협'];
  const BANKS = ['KB국민', '국민', '신한', '우리', '하나', 'NH농협', '농협', 'IBK기업', '기업', '카카오뱅크', '토스뱅크', '케이뱅크', 'SC제일', '제일', '씨티', '수협', '부산', '경남', '대구', 'iM뱅크', '광주', '전북', '제주', '우체국', '새마을', '신협', '키움', '미래에셋', '삼성증권', '한국투자', 'NH투자'];
  const CANON = { 'KB국민': '국민', 'KB': '국민', '비씨': 'BC', 'NH농협': '농협', 'NH': '농협', 'IBK기업': '기업', 'IBK': '기업', 'SC제일': '제일', 'DGB': '대구', 'iM뱅크': '대구', 'BNK': '부산' };
  const canon = x => CANON[x] || x;

  function detectIssuer(text) {
    const t = text.replace(/\s/g, '');
    // [KB], [신한카드], 삼성카드(1234) 등
    const bracket = t.match(/\[(?:Web발신\])?\[?([^\]\[]{1,10}?)(?:카드|은행|뱅크)?\]/);
    for (const name of CARD_ISSUERS) {
      if (new RegExp(name + '(?:카드|체크)').test(t)) return { issuer: canon(name), kind: 'card' };
    }
    if (/\[KB\]|KB국민|국민은행/.test(t) && /입금|출금|이체/.test(t)) return { issuer: '국민', kind: 'bank' };
    for (const name of BANKS) {
      if (t.includes(name + '은행') || t.includes(name + '뱅크') || t.includes(name)) {
        if (/입금|출금|이체|잔액/.test(t)) return { issuer: canon(name.replace(/뱅크$/, '')), kind: 'bank' };
      }
    }
    if (bracket) {
      const b = bracket[1].replace(/Web발신/, '');
      if (b && /입금|출금/.test(t)) return { issuer: canon(b), kind: 'bank' };
      if (b) return { issuer: canon(b), kind: 'card' };
    }
    return null;
  }

  function parseAmount(text) {
    // '12,500원' 우선, 없으면 '입금 3,850,000' 형태
    const all = [...text.matchAll(/(\d{1,3}(?:,\d{3})+|\d+)\s*원/g)];
    if (all.length) {
      // '누적', '잔액', '한도' 뒤의 금액은 제외
      for (const m of all) {
        const before = text.slice(Math.max(0, m.index - 6), m.index);
        if (/누적|잔액|한도|잔여|총/.test(before)) continue;
        return Number(m[1].replace(/,/g, ''));
      }
    }
    const io = text.match(/(?:입금|출금|이체|결제|승인)\s*(\d{1,3}(?:,\d{3})+|\d+)/);
    if (io) return Number(io[1].replace(/,/g, ''));
    return 0;
  }

  function parseDateTime(text, now) {
    now = now || new Date();
    let y = now.getFullYear(), mo, d, time = '';
    const dm = text.match(/(\d{1,2})[\/.\-월]\s?(\d{1,2})일?/);
    if (dm) { mo = +dm[1]; d = +dm[2]; }
    const tm = text.match(/(\d{1,2}):(\d{2})/);
    if (tm) time = String(+tm[1]).padStart(2, '0') + ':' + tm[2];
    if (!mo || mo > 12 || d > 31) { mo = now.getMonth() + 1; d = now.getDate(); }
    // 연말에 받은 1월 문자 등 연도 보정: 미래 날짜면 작년
    const cand = new Date(y, mo - 1, d);
    if (cand.getTime() - now.getTime() > 3 * 86400000) y -= 1;
    const p = n => String(n).padStart(2, '0');
    return { date: y + '-' + p(mo) + '-' + p(d), time };
  }

  const NOISE = /^(?:\[?Web발신\]?|일시불|할부|승인|사용|결제|취소|체크|신용|누적|잔액|국내|해외|님|원)$/;
  function parseMerchant(text, amountStr) {
    let t = text.replace(/\[Web발신\]/g, ' ').replace(/\r/g, '');
    // 줄 단위 문자에서 마지막 의미 있는 줄 (금액·시간·누적 제외)
    const lines = t.split(/\n/).map(x => x.trim()).filter(Boolean);
    if (lines.length >= 3) {
      for (let i = lines.length - 1; i >= 0; i--) {
        const L = lines[i];
        if (/누적|잔액|한도|^\d|원$|승인|카드|\*|님/.test(L)) continue;
        if (L.length >= 1 && L.length <= 30) return L;
      }
    }
    // 한 줄 문자: 시각(HH:MM) 뒤 또는 일시불/할부 뒤 토큰
    let m = t.match(/\d{1,2}:\d{2}\s+(.+?)(?:\s+(?:누적|잔액|사용|승인|일시불)|$)/);
    if (m) { const v = m[1].trim().split(/\s{2,}/)[0]; if (v && !/^\d/.test(v) && !/원/.test(v)) return clean(v); }
    m = t.match(/(?:일시불|할부\s*\d*개?월?|\d+개월)\s+(?!\d{1,2}[\/.])(.+?)(?:\s+(?:사용|승인|누적|잔액)|$)/);
    if (m) return clean(m[1]);
    m = t.match(/원\s+(?:일시불\s+)?(?:\d{1,2}[\/.]\d{1,2}\s+\d{1,2}:\d{2}\s+)?(.+?)(?:\s+사용|\s+누적|$)/);
    if (m && !/^\d/.test(m[1])) return clean(m[1]);
    return '';
  }
  function clean(v) {
    return v.replace(/\s*(사용|승인|결제|누적.*|잔액.*)$/, '').replace(/^\s*[-:]\s*/, '').trim().slice(0, 30);
  }

  // 메인 파서. text: 문자/알림 본문(알림은 제목+본문), now: 수신 시각
  function parse(text, now) {
    if (!text || typeof text !== 'string') return null;
    const t = text.replace(/ /g, ' ');
    if (/인증번호|본인확인|광고|\(광고\)|이벤트|당첨|무료거부/.test(t)) return null;
    if (/승인거절|거절|한도초과|잔액부족/.test(t)) return null;
    const iss = detectIssuer(t);
    const amount = parseAmount(t);
    if (!iss || !amount) return null;
    const isTransaction = /승인|사용|결제|일시불|할부|입금|출금|취소|이체|체크/.test(t);
    if (!isTransaction) return null;
    const cancel = /취소/.test(t) && !/취소\s*가능/.test(t);
    let dir = 'out';
    if (iss.kind === 'bank') {
      if (/입금/.test(t) && !/출금/.test(t)) dir = 'in';
      else if (/출금|이체|결제/.test(t)) dir = 'out';
      else return null;
    }
    const { date, time } = parseDateTime(t, now);
    const last4m = t.match(/\((\d{4})\)|(\d{4})\s*승인|\*+(\d{3,4})/);
    const installment = (t.match(/(\d{1,2})\s*개월/) || [])[0] || '';
    let merchant = parseMerchant(t);
    if (iss.kind === 'bank' && !merchant) {
      const nm = t.match(/(?:입금|출금)\s*[\d,]+\s*원?\s*([^\s\d][^\n]*?)(?:\s+잔액|$)/);
      if (nm) merchant = clean(nm[1]);
    }
    if (iss.kind === 'bank' && /잔액/.test(merchant)) merchant = '';
    return {
      issuer: iss.issuer, kind: iss.kind, amount, date, time, merchant, cancel, dir,
      last4: last4m ? (last4m[1] || last4m[2] || last4m[3] || '').slice(-4) : '', installment
    };
  }

  const Parser = { parse, detectIssuer, parseAmount, parseDateTime, parseMerchant };
  if (typeof module !== 'undefined' && module.exports) module.exports = Parser; else root.Parser = Parser;
})(typeof window !== 'undefined' ? window : globalThis);
