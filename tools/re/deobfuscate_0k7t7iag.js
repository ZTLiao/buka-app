const fs = require('fs');
const vm = require('vm');

const src = fs.readFileSync(process.argv[2] || '0k7t7iag.js', 'utf8');
const begin = src.indexOf('/* JIEQI_READER_RULES_BEGIN */');
const end = src.indexOf('/* JIEQI_READER_RULES_END */');
if (begin < 0 || end < 0) throw new Error('rules markers not found');
const block = src.slice(begin, end);

const decoderStart = block.indexOf('function rp_4b1e90d6_0x23c0');
const bizStart = block.indexOf('(function(){var _0x4af2f5');
if (decoderStart < 0 || bizStart < 0) throw new Error('structure changed');

const decoderSrc = block.slice(decoderStart, bizStart) + 'function(){})();\nrp_4b1e90d6_0x23c0;';
const decode = vm.runInNewContext(decoderSrc, { console });

const aliases = [
  'rp_4b1e90d6_0x23c0', '_0x27fd78', '_0x4af2f5', '_0x306cc5',
  '_0x222147', '_0x59aa55', '_0x2f15e5',
];

let out = block.slice(bizStart);
for (const alias of aliases) {
  const re = new RegExp(alias + '\\(\\s*(0x[0-9a-fA-F]+)\\s*\\)', 'g');
  out = out.replace(re, (_, hex) => JSON.stringify(decode(parseInt(hex, 16))));
}

// 折叠纯数字算术表达式（如 0x1ad*-0x11+-0x16f*-0x7+-0x93a*-0x2）
const numRe = /-?\s*(?:0x[0-9a-fA-F]+|\d+)(?:\s*[+\-*/]\s*-?\s*(?:0x[0-9a-fA-F]+|\d+))+/g;
let prev;
do {
  prev = out;
  out = out.replace(numRe, (expr) => String(Function('return (' + expr + ')')()));
} while (out !== prev);

// 去掉转义的十六进制字符字面量 '\\x20' -> ' '
out = out.replace(/'\\x([0-9a-fA-F]{2})'/g, (_, h) => JSON.stringify(String.fromCharCode(parseInt(h, 16))));

fs.writeFileSync(process.argv[3] || 'deobfuscated.js', out, 'utf8');
console.log('written', process.argv[3] || 'deobfuscated.js', out.length);
