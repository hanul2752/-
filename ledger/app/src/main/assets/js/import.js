/* 다른 앱(지역화폐·카드 앱)의 사용내역 가져오기
 * 1) 내보내기 파일: CSV / XLSX → 열 자동 인식
 * 2) 캡처 화면: 기기 안 글자 인식(OCR) 결과의 줄 위치로 거래를 묶음
 * 결과는 모두 {date, time, merchant, amount, cancel, charge} 목록으로 통일한다. */
(function (root) {
  'use strict';
  const pad = n => String(n).padStart(2, '0');

  // ---------- 공통: 날짜·금액 해석 ----------
  function parseDateStr(v, now) {
    now = now || new Date();
    if (v == null || v === '') return null;
    if (typeof v === 'number' && v > 20000 && v < 80000) { // 엑셀 날짜 일련번호
      const d = new Date(Math.round((v - 25569) * 86400000)); const frac = v % 1;
      const date = d.getUTCFullYear() + '-' + pad(d.getUTCMonth() + 1) + '-' + pad(d.getUTCDate());
      const mins = Math.round(frac * 1440); return { date, time: frac ? pad(Math.floor(mins / 60)) + ':' + pad(mins % 60) : '' };
    }
    const s = String(v).trim();
    let y, m, d, time = '';
    const tm = s.match(/(\d{1,2}):(\d{2})/); if (tm) time = pad(+tm[1]) + ':' + tm[2];
    let a = s.match(/(\d{4})\s*[.\-\/년]\s*(\d{1,2})\s*[.\-\/월]\s*(\d{1,2})/);
    if (a) { y = +a[1]; m = +a[2]; d = +a[3]; }
    else if ((a = s.match(/^(\d{4})(\d{2})(\d{2})/))) { y = +a[1]; m = +a[2]; d = +a[3]; }
    else if ((a = s.match(/(?:^|\D)(\d{2})\s*[.\-\/]\s*(\d{1,2})\s*[.\-\/]\s*(\d{1,2})(?:\D|$)/)) && +a[1] > 12) { y = 2000 + +a[1]; m = +a[2]; d = +a[3]; }
    else if ((a = s.match(/(\d{1,2})\s*[.\-\/월]\s*(\d{1,2})\s*일?/))) {
      m = +a[1]; d = +a[2]; y = now.getFullYear();
      if (new Date(y, m - 1, d).getTime() - now.getTime() > 3 * 86400000) y -= 1;
    }
    if (!y || !m || !d || m > 12 || d > 31) return null;
    return { date: y + '-' + pad(m) + '-' + pad(d), time };
  }
  // 금액 칸: "-12,500", "12,500원", "(12,500)" 등
  function parseAmountStr(v) {
    if (typeof v === 'number') return v;
    if (v == null) return NaN;
    const s = String(v).replace(/\s/g, '');
    const m = s.match(/^\(?([+\-−]?)\(?([\d,]+)(?:\.\d+)?\)?원?$/);
    if (!m) return NaN;
    const n = Number(m[2].replace(/,/g, ''));
    return (m[1] === '-' || m[1] === '−' || /^\(/.test(s)) ? -n : n;
  }
  const isCancel = s => /취소|환불|반품/.test(s || '');
  const isCharge = s => /충전|입금|적립|캐시백|인센티브/.test(s || '');

  // ---------- 1) 표(CSV·XLSX) ----------
  const COLS = {
    date: /^(거래|이용|승인|결제|사용)?\s*(일자|일시|날짜|일)$|날짜|일자|일시/,
    time: /^(거래|이용|승인|결제|사용)?\s*시간$|시각/,
    merchant: /가맹점|상호|사용처|이용처|거래처|내용|적요|사용내역|매장|가게/,
    amount: /금액|결제액|이용액|사용액|출금|거래액/,
    kind: /구분|상태|유형|종류|승인\s*여부|취소/
  };
  function detectHeader(rows) {
    for (let r = 0; r < Math.min(rows.length, 15); r++) {
      const row = rows[r].map(c => String(c == null ? '' : c).replace(/\s+/g, ' ').trim());
      const map = {};
      row.forEach((h, i) => {
        if (!h || h.length > 20) return;
        for (const k of ['time', 'date', 'merchant', 'amount', 'kind']) {
          if (map[k] == null && COLS[k].test(h) && !Object.values(map).includes(i)) {
            if (k === 'amount' && /잔액|누적|한도|포인트|할인/.test(h)) continue;
            if (k === 'date' && COLS.time.test(h) && !/일시/.test(h)) continue;
            map[k] = i; break;
          }
        }
      });
      if (map.date != null && map.amount != null) return { row: r, map, headers: row };
    }
    return null;
  }
  function rowsToRecords(rows, map, startRow, now) {
    const out = [];
    for (let r = startRow; r < rows.length; r++) {
      const row = rows[r]; if (!row || !row.some(c => c !== '' && c != null)) continue;
      const dt = parseDateStr(row[map.date], now); if (!dt) continue;
      let amt = parseAmountStr(row[map.amount]); if (!isFinite(amt) || amt === 0) continue;
      const kind = map.kind != null ? String(row[map.kind] || '') : '';
      const merchant = map.merchant != null ? String(row[map.merchant] || '').trim() : '';
      let time = dt.time;
      if (map.time != null) { const t = parseDateStr('1/1 ' + row[map.time]) || {}; if (t.time) time = t.time; else if (typeof row[map.time] === 'number' && row[map.time] < 1) { const mm = Math.round(row[map.time] * 1440); time = pad(Math.floor(mm / 60)) + ':' + pad(mm % 60); } }
      const cancel = isCancel(kind) || isCancel(merchant);
      const charge = !cancel && (isCharge(kind) || (isCharge(merchant) && amt > 0 && map.kind == null));
      out.push({ date: dt.date, time, merchant: merchant.slice(0, 40), amount: Math.abs(amt), cancel, charge, sign: amt < 0 ? -1 : 1 });
    }
    // 금액이 +/-로 섞여 있으면: 사용(-)이 대부분인 형식 → +는 충전·환불로 판단
    const neg = out.filter(x => x.sign < 0).length, pos = out.length - neg;
    if (neg && pos && neg >= pos) out.forEach(x => { if (x.sign > 0 && !x.cancel && !x.charge) x.charge = true; });
    out.forEach(x => delete x.sign);
    return out;
  }

  function parseCSV(text) {
    const rows = []; let row = [], cur = '', q = false;
    const t = text.replace(/^﻿/, '');
    const delim = (t.split('\n')[0].match(/\t/g) || []).length > (t.split('\n')[0].match(/,/g) || []).length ? '\t' : ',';
    for (let i = 0; i < t.length; i++) {
      const c = t[i];
      if (q) { if (c === '"') { if (t[i + 1] === '"') { cur += '"'; i++; } else q = false; } else cur += c; }
      else if (c === '"') q = true;
      else if (c === delim) { row.push(cur); cur = ''; }
      else if (c === '\n' || c === '\r') { if (c === '\r' && t[i + 1] === '\n') i++; row.push(cur); rows.push(row); row = []; cur = ''; }
      else cur += c;
    }
    if (cur !== '' || row.length) { row.push(cur); rows.push(row); }
    return rows.map(r => r.map(c => c.trim()));
  }
  // 바이트 → 문자열 (UTF-8 실패 시 EUC-KR: 국내 앱 CSV에 흔함)
  function decodeText(u8) {
    const utf = new TextDecoder('utf-8').decode(u8);
    if (!/\uFFFD/.test(utf)) return utf;
    try { return new TextDecoder('euc-kr').decode(u8); } catch (e) { return utf; }
  }

  // XLSX 읽기: ZIP 중앙 디렉터리 → (deflate 해제) → sharedStrings + 첫 시트
  async function unzip(u8) {
    const dv = new DataView(u8.buffer, u8.byteOffset, u8.byteLength);
    let eocd = -1; for (let i = u8.length - 22; i >= Math.max(0, u8.length - 65557); i--) if (dv.getUint32(i, true) === 0x06054b50) { eocd = i; break; }
    if (eocd < 0) throw new Error('zip');
    const n = dv.getUint16(eocd + 10, true); let p = dv.getUint32(eocd + 16, true); const files = {};
    for (let k = 0; k < n; k++) {
      const method = dv.getUint16(p + 10, true), csize = dv.getUint32(p + 20, true), nlen = dv.getUint16(p + 28, true), elen = dv.getUint16(p + 30, true), clen = dv.getUint16(p + 32, true), off = dv.getUint32(p + 42, true);
      const name = new TextDecoder().decode(u8.subarray(p + 46, p + 46 + nlen));
      const lnlen = dv.getUint16(off + 26, true), lelen = dv.getUint16(off + 28, true);
      files[name] = { method, data: u8.subarray(off + 30 + lnlen + lelen, off + 30 + lnlen + lelen + csize) };
      p += 46 + nlen + elen + clen;
    }
    return async name => {
      const f = files[name]; if (!f) return null;
      if (f.method === 0) return new TextDecoder().decode(f.data);
      const ds = new Blob([f.data]).stream().pipeThrough(new DecompressionStream('deflate-raw'));
      return new TextDecoder().decode(new Uint8Array(await new Response(ds).arrayBuffer()));
    };
  }
  const xmlText = s => s.replace(/<[^>]+>/g, '').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16))).replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(+d)).replace(/&amp;/g, '&');
  async function parseXLSX(u8) {
    const get = await unzip(u8);
    const ss = [];
    const sst = await get('xl/sharedStrings.xml');
    if (sst) for (const m of sst.matchAll(/<si>([\s\S]*?)<\/si>/g)) ss.push(xmlText((m[1].match(/<t[^>]*>[\s\S]*?<\/t>/g) || []).join('')));
    // 첫 번째 시트 경로
    let sheetPath = 'xl/worksheets/sheet1.xml';
    const wb = await get('xl/workbook.xml'), rels = await get('xl/_rels/workbook.xml.rels');
    if (wb && rels) { const rid = (wb.match(/<sheet [^>]*r:id="([^"]+)"/) || [])[1]; const tgt = rid && (rels.match(new RegExp('Id="' + rid + '"[^>]*Target="([^"]+)"')) || rels.match(new RegExp('Target="([^"]+)"[^>]*Id="' + rid + '"')) || [])[1]; if (tgt) sheetPath = 'xl/' + tgt.replace(/^\/?xl\//, '').replace(/^\//, ''); }
    const xml = await get(sheetPath); if (!xml) throw new Error('sheet');
    const rows = [];
    for (const rm of xml.matchAll(/<row[^>]*?(?:\/>|>([\s\S]*?)<\/row>)/g)) {
      const row = [];
      for (const cm of (rm[1] || '').matchAll(/<c ([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g)) {
        const attrs = cm[1], body = cm[2] || '';
        const ref = (attrs.match(/r="([A-Z]+)\d+"/) || [])[1] || '';
        let ci = 0; for (const ch of ref) ci = ci * 26 + ch.charCodeAt(0) - 64; ci = ci ? ci - 1 : row.length;
        const t = (attrs.match(/t="([^"]+)"/) || [])[1];
        const v = (body.match(/<v>([\s\S]*?)<\/v>/) || [])[1];
        let val = '';
        if (t === 's') val = ss[+v] || '';
        else if (t === 'inlineStr') val = xmlText((body.match(/<is>([\s\S]*?)<\/is>/) || [])[1] || '');
        else if (t === 'str' || t === 'e') val = v != null ? xmlText(v) : '';
        else if (t === 'b') val = v === '1';
        else val = v != null && v !== '' ? Number(v) : '';
        row[ci] = val;
      }
      for (let i = 0; i < row.length; i++) if (row[i] === undefined) row[i] = '';
      rows.push(row);
    }
    return rows;
  }

  // 파일 → {records, header} (실패 시 error)
  async function fromFile(u8, name, now) {
    let rows;
    const isZip = u8[0] === 0x50 && u8[1] === 0x4b;
    if (isZip) rows = await parseXLSX(u8);
    else if (/\.xls$/i.test(name || '') || (u8[0] === 0xd0 && u8[1] === 0xcf)) return { error: 'xls' };
    else rows = parseCSV(decodeText(u8));
    const h = detectHeader(rows);
    if (!h) return { error: 'header', rows: rows.slice(0, 5) };
    return { records: rowsToRecords(rows, h.map, h.row + 1, now), header: h.headers, map: h.map };
  }

  // ---------- 2) 캡처 화면 글자 인식 결과 ----------
  // lines: [{text, x, y, w, h}] (이미지 한 장의 OCR 줄들)
  const AMT_RE = /([+\-−]?\s?\d{1,3}(?:[,.]\d{3})+|[+\-−]?\s?\d{3,7})\s*원/;
  const DATE_ONLY_RE = /^\s*(?:\d{4}\s*[.\-\/년]\s*)?\d{1,2}\s*[.\-\/월]\s*\d{1,2}\s*일?\s*(?:\(?[월화수목금토일]\)?(?:요일)?)?\s*$/;
  function groupRows(lines) {
    const ls = lines.filter(l => l && l.text && l.text.trim()).map(l => ({ ...l, cy: l.y + l.h / 2 })).sort((a, b) => a.cy - b.cy);
    const rows = [];
    for (const l of ls) {
      const r = rows[rows.length - 1];
      if (r && Math.abs(r.cy - l.cy) < Math.max(8, Math.min(r.h, l.h) * 0.6)) { r.items.push(l); r.cy = (r.cy + l.cy) / 2; r.h = Math.max(r.h, l.h); }
      else rows.push({ cy: l.cy, h: l.h, y: l.y, items: [l] });
    }
    rows.forEach(r => { r.items.sort((a, b) => a.x - b.x); r.text = r.items.map(i => i.text.trim()).join(' '); });
    return rows;
  }
  function fromOcr(lines, now) {
    const rows = groupRows(lines); const out = []; let curDate = null; let pending = null; // 금액 없이 먼저 나온 가맹점 줄
    const isNoise = t => /^(전체|사용|충전|내역|조회|기간|필터|합계|총|잔액|이번\s*달|1개월|3개월|이용내역|사용내역|결제내역|선택)$/.test(t) || /잔액|보유|합계|총\s*사용|총\s*결제/.test(t);
    const signed = m => m && /^[+\-−]/.test(m[1].trim());
    // 거래 금액에 +/− 부호가 붙는 화면(은행 앱 등)에서는 부호 없는 금액이 거래 후 잔액이므로 금액으로 쓰지 않음
    const hasSigned = rows.some(r => signed(r.text.match(AMT_RE)));
    const TAG_RE = /#\S+/g;
    for (const r of rows) {
      let t = r.text.replace(/\s+/g, ' ').trim();
      if (DATE_ONLY_RE.test(t)) { const d = parseDateStr(t, now); if (d) { curDate = d.date; pending = null; continue; } }
      let am = t.match(AMT_RE);
      if (am && hasSigned && !signed(am)) { t = t.replace(am[0], '').trim(); am = null; if (!t) continue; }
      const tags = (t.match(TAG_RE) || []).map(x => x.slice(1));
      const dt = parseDateStr(t.replace(AMT_RE, ''), now);
      if (!am) {
        // 시간·상태만 있는 줄(예: '14:22 결제', '09:10 결제취소')은 바로 위 거래에 붙임
        const rest = t.replace(TAG_RE, '').replace(/\d{1,2}:\d{2}(:\d{2})?/, '').replace(/결제|승인|사용|완료|취소|환불|충전|일시불|체크|신용|[·|()\s]/g, '');
        const tmm = t.match(/(\d{1,2}):(\d{2})/);
        if (!dt && !rest && out.length && !pending) {
          const last = out[out.length - 1];
          if (tmm && !last.time) last.time = pad(+tmm[1]) + ':' + tmm[2];
          if (tags.length) last.memo = [last.memo, ...tags].filter(Boolean).join(' ');
          if (isCancel(t)) { last.cancel = true; last.charge = false; }
          continue;
        }
        if (dt && !/[가-힣A-Za-z]{2,}/.test(t.replace(/\d|[.:\-\/()월일요]/g, ''))) { // 날짜·시간만 있는 줄 (가맹점 아래)
          if (pending) pending.dt = dt; else curDate = dt.date;
          const last = out[out.length - 1]; if (last && last._needDate) { last.date = dt.date; last.time = dt.time || last.time; last._needDate = false; }
          continue;
        }
        if (!isNoise(t) && /[가-힣A-Za-z]/.test(t) && t.length <= 40) pending = { merchant: t, dt: null };
        continue;
      }
      if (/잔액|보유|합계|총/.test(t.slice(0, am.index))) continue;
      const amt = parseAmountStr(am[1].replace(/\./g, ',').replace(/\s/g, '') + '원');
      if (!isFinite(amt) || amt === 0) continue;
      let merchant = t.replace(am[0], '').replace(TAG_RE, '').replace(/(\d{4}\s*[.\-\/]\s*)?\d{1,2}\s*[.\-\/]\s*\d{1,2}(\s*\(?[월화수목금토일]\)?)?/, '').replace(/\d{1,2}:\d{2}(:\d{2})?/, '').replace(/결제|승인|사용|완료/g, '').replace(/\s+/g, ' ').trim();
      let d = dt;
      if ((!merchant || merchant.length < 2) && pending) { merchant = pending.merchant; d = d || pending.dt; }
      pending = null;
      const rec = { date: d ? d.date : curDate, time: d ? d.time : '', merchant: merchant.replace(/^[·\-|]+|[·\-|]+$/g, '').trim().slice(0, 40), amount: Math.abs(amt), cancel: isCancel(t), charge: isCharge(t) || (amt > 0 && /^\+/.test(am[1].trim())), _needDate: !d && !curDate };
      out.push(rec);
    }
    // 날짜를 못 찾은 줄은 바로 다음 줄의 날짜를 받는 경우가 있어 위에서 채움. 끝까지 없으면 오늘.
    const today = now || new Date(); const td = today.getFullYear() + '-' + pad(today.getMonth() + 1) + '-' + pad(today.getDate());
    out.forEach(r => { if (!r.date) { r.date = td; r.guessDate = true; } delete r._needDate; });
    return out.filter(r => r.merchant || r.amount);
  }

  // 문자 앱 화면 캡처(채팅+ 등으로 와서 문자함에서 못 읽는 카드 결제 문자): 말풍선마다 문자 원문으로 복원.
  // 반환: [{text, ts}] → 문자 불러오기와 같은 방식(Parser)으로 처리
  function msgBlocks(lines) {
    const noise = t => /^(오전|오후)\s*\d{1,2}:\d{2}$/.test(t) || /^\d{1,2}월\s*\d{1,2}일\s*.요일$/.test(t) || /^\d{4}년\s*\d{1,2}월\s*\d{1,2}일$/.test(t) ||
      /확인된\s*발신번호|챗봇|상담하기/.test(t) || /^알림$/.test(t);
    const rows = groupRows(lines.filter(l => l && l.text && !noise(l.text.trim())));
    const blocks = []; let cur = null;
    const isStart = t => /Web\s*발신/i.test(t) || (/카드/.test(t) && /승인|취소/.test(t));
    for (const r of rows) {
      // 같은 높이에 겹친 날짜 칩 등 잡음 제거, OCR이 쉼표를 점으로 읽은 금액 보정(21.000원 → 21,000원)
      let t = r.text.replace(/\d{4}년\s*\d{1,2}월\s*\d{1,2}일/g, '').replace(/(\d)[.](\d{3})(?=\s*원)/g, '$1,$2').trim();
      if (!t) continue;
      if (isStart(t) && !(cur && cur.length === 1 && /Web\s*발신/i.test(cur[0]) && !/Web\s*발신/i.test(t))) { cur = []; blocks.push(cur); }
      if (cur) cur.push(t);
    }
    const seen = {}; const out = [];
    for (const b of blocks) {
      const text = b.join('\n');
      // 잘린 말풍선(날짜나 금액이 없음)은 날짜를 오늘로 잘못 잡을 수 있어 제외
      if (!/\d{1,2}\/\d{1,2}/.test(text) || !/\d\s*원/.test(text)) continue;
      if (seen[text]) continue; seen[text] = 1;
      out.push({ text, ts: Date.now() });
    }
    return out;
  }

  const Importer = { parseDateStr, parseAmountStr, parseCSV, decodeText, parseXLSX, detectHeader, rowsToRecords, fromFile, groupRows, fromOcr, msgBlocks };
  if (typeof module !== 'undefined' && module.exports) module.exports = Importer; else root.Importer = Importer;
})(typeof window !== 'undefined' ? window : globalThis);
