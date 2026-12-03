const X = require('../app/src/main/assets/js/xlsx.js');
const fs = require('fs');
const out = process.argv[2] || 'test.xlsx';
const u8 = X.build([{name:'거래내역',widths:[12,8,20],rows:[['날짜','유형','상호명','금액'],['2026-12-03','지출','스타벅스 <역삼> & "점"',12500],['2026-12-01','수입','급여',3850000]]},{name:'자산/부채',rows:[['계좌','잔액'],['국민은행',1000]]}]);
fs.writeFileSync(out, u8);
console.log('written', u8.length);
