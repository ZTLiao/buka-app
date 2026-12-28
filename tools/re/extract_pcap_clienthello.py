"""Extract raw TLS ClientHello records from a pcap without external dependencies."""
import argparse
import json
import struct
from pathlib import Path


def parse_pcap(path):
    data = Path(path).read_bytes()
    magic = data[:4]
    if magic == b"\xd4\xc3\xb2\xa1":
        endian = "<"; linktype_off = 20
    elif magic == b"\xa1\xb2\xc3\xd4":
        endian = ">"; linktype_off = 20
    elif magic == b"\x4d\x3c\xb2\xa1":
        endian = "<"; linktype_off = 20
    elif magic == b"\xa1\xb2\x3c\x4d":
        endian = ">"; linktype_off = 20
    elif magic == b"\x0a\x0d\x0d\x0a":
        # pcapng: parse SHB and IDBs for linktype
        return parse_pcapng(data)
    else:
        raise ValueError(f"unknown pcap magic {magic.hex()}")
    linktype = struct.unpack_from(endian + "I", data, linktype_off)[0]
    off = 24
    while off + 16 <= len(data):
        ts_sec, ts_usec, incl_len, orig_len = struct.unpack_from(endian + "IIII", data, off)
        off += 16
        pkt = data[off:off + incl_len]
        off += incl_len
        yield linktype, pkt


def parse_pcapng(data):
    off = 0
    linktype = 1
    while off + 12 <= len(data):
        btype, blen, _ = struct.unpack_from("<III", data, off)
        body = data[off + 8:off + blen - 4]
        if btype == 0x0A0D0D0A:
            pass
        elif btype == 1:  # IDB
            linktype = struct.unpack_from("<H", body, 0)[0]
        elif btype == 6:  # EPB
            _, _, _, caplen, _ = struct.unpack_from("<IIIII", body, 0)
            yield linktype, body[20:20 + caplen]
        off += blen
        if blen == 0:
            break


def ipv4_tcp_payload(linktype, pkt):
    if linktype == 1:  # Ethernet
        if len(pkt) < 14:
            return None
        etype = struct.unpack_from("!H", pkt, 12)[0]
        if etype != 0x0800:
            return None
        ip = pkt[14:]
    elif linktype == 101:  # RAW IPv4
        ip = pkt
    elif linktype in (113, 276):  # Linux SLL / SLL2
        if linktype == 113:
            if len(pkt) < 16:
                return None
            etype = struct.unpack_from("!H", pkt, 14)[0]
            ip = pkt[16:] if etype == 0x0800 else None
        else:
            if len(pkt) < 20:
                return None
            etype = struct.unpack_from("!H", pkt, 0)[0]
            ip = pkt[20:] if etype == 0x0800 else None
    else:
        return None
    if not ip or len(ip) < 20:
        return None
    ver_ihl = ip[0]
    if (ver_ihl >> 4) != 4:
        return None
    ihl = (ver_ihl & 0x0f) * 4
    if ip[9] != 6 or len(ip) < ihl + 20:
        return None
    tcp = ip[ihl:]
    doff = (tcp[12] >> 4) * 4
    if doff < 20 or len(tcp) < doff:
        return None
    return tcp[doff:]


def extract(pcap_path, out_json):
    seen = {}
    for linktype, pkt in parse_pcap(pcap_path):
        payload = ipv4_tcp_payload(linktype, pkt)
        if not payload or len(payload) < 10:
            continue
        # Search for TLS record header with handshake ClientHello
        idx = payload.find(b"\x16\x03\x01")
        while idx != -1 and idx + 6 <= len(payload):
            rec_len = (payload[idx + 3] << 8) | payload[idx + 4]
            if payload[idx + 5] == 0x01 and 40 <= rec_len <= 16384 and idx + 5 + rec_len <= len(payload):
                ch = payload[idx:idx + 5 + rec_len]
                hexstr = ch.hex()
                if hexstr not in seen:
                    seen[hexstr] = {"api": "tcpdump", "len": len(ch), "hex": hexstr}
            idx = payload.find(b"\x16\x03\x01", idx + 1)
    items = list(seen.values())
    Path(out_json).parent.mkdir(parents=True, exist_ok=True)
    Path(out_json).write_text(json.dumps(items, indent=2), encoding="utf-8")
    print(f"[+] extracted {len(items)} unique ClientHello records -> {out_json}")
    return len(items)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("pcap")
    ap.add_argument("--out", default="docs/research/clienthello_original.json")
    args = ap.parse_args()
    extract(args.pcap, args.out)
