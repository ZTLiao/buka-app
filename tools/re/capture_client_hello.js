// Capture raw TLS ClientHello records emitted by libc send/write/sendto.
// Used for ground-truth JA3/JA4 extraction from the original Flutter app.
'use strict';

const seen = new Set();

function hexOf(bytes) {
  let out = '';
  for (let i = 0; i < bytes.length; i++) {
    out += ('0' + (bytes[i] & 0xff).toString(16)).slice(-2);
  }
  return out;
}

let debugCount = 0;

function inspect(fd, buf, len, api) {
  if (buf.isNull() || len < 6) return;
  let head;
  try {
    head = Memory.readByteArray(buf, Math.min(len, 64));
  } catch (e) {
    return;
  }
  if (!head) return;
  const h = new Uint8Array(head);
  if (debugCount < 30 && len > 20 && (h[0] === 0x16 || h[0] === 0x17 || h[0] === 0x80)) {
    debugCount++;
    send({ type: 'debug', api: api, len: len, head: hexOf(h.slice(0, 16)) });
  }
  // TLS record: 0x16 0x03 0x01/0x03 <len_hi> <len_lo>, handshake type 0x01 (ClientHello)
  if (h[0] !== 0x16 || h[1] !== 0x03 || (h[2] !== 0x01 && h[2] !== 0x03) || h[5] !== 0x01) return;
  const recLen = (h[3] << 8) | h[4];
  const readLen = Math.min(len, 5 + recLen);
  let data;
  try {
    data = Memory.readByteArray(buf, readLen);
  } catch (e) {
    return;
  }
  if (!data) return;
  const bytes = new Uint8Array(data);
  const hex = hexOf(bytes);
  if (seen.has(hex)) return;
  seen.add(hex);
  send({ type: 'clienthello', api: api, fd: fd, len: readLen, hex: hex });
}

const libc = Process.findModuleByName('libc.so');
send({ type: 'info', libc: libc ? libc.path : 'null', modules: Process.enumerateModules().length });
for (const api of ['send', 'write', 'sendto', 'writev', 'connect', 'syscall']) {
  let addr = null;
  try { addr = libc.findExportByName(api); } catch (e) { addr = null; }
  send({ type: 'hook', api: api, addr: addr ? addr.toString() : 'null' });
  if (!addr) continue;
  Interceptor.attach(addr, {
    onEnter: function (args) {
      if (api === 'connect') {
        try {
          const sa = args[1];
          const family = Memory.readU16(sa);
          if (family === 2) {
            const port = (Memory.readU8(sa.add(2)) << 8) | Memory.readU8(sa.add(3));
            const ip = [Memory.readU8(sa.add(4)), Memory.readU8(sa.add(5)),
                        Memory.readU8(sa.add(6)), Memory.readU8(sa.add(7))].join('.');
            send({ type: 'connect', ip: ip, port: port });
          }
        } catch (e) {}
        return;
      }
      if (api === 'syscall' || api === 'writev') return;
      inspect.call(this, args[0].toInt32(), args[1], args[2].toInt32(), api);
    }
  });
}
send({ type: 'ready', pid: Process.id, arch: Process.arch });
