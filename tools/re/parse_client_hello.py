"""Parse a raw TLS ClientHello record and compute JA3 / JA4 fingerprints."""
import argparse
import hashlib
import json
import struct
from pathlib import Path

GREASE = {
    0x0a0a, 0x1a1a, 0x2a2a, 0x3a3a, 0x4a4a, 0x5a5a,
    0x6a6a, 0x7a7a, 0x8a8a, 0x9a9a, 0xaaaa, 0xbaba,
    0xcaca, 0xdada, 0xeaea, 0xfafa,
}

CIPHER_NAMES = {
    0x1301: "TLS_AES_128_GCM_SHA256",
    0x1302: "TLS_AES_256_GCM_SHA384",
    0x1303: "TLS_CHACHA20_POLY1305_SHA256",
    0x1304: "TLS_AES_128_CCM_SHA256",
    0xc02b: "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
    0xc02f: "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
    0xcca9: "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
    0xcca8: "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
    0xc02c: "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
    0xc030: "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
    0xc013: "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA",
    0xc014: "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA",
    0xc009: "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA",
    0xc00a: "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA",
    0x009c: "TLS_RSA_WITH_AES_128_GCM_SHA256",
    0x009d: "TLS_RSA_WITH_AES_256_GCM_SHA384",
    0x002f: "TLS_RSA_WITH_AES_128_CBC_SHA",
    0x0035: "TLS_RSA_WITH_AES_256_CBC_SHA",
    0x000a: "TLS_RSA_WITH_3DES_EDE_CBC_SHA",
}

EXT_NAMES = {
    0x0000: "server_name",
    0x0005: "status_request",
    0x000a: "supported_groups",
    0x000b: "ec_point_formats",
    0x000d: "signature_algorithms",
    0x0010: "application_layer_protocol_negotiation",
    0x0012: "signed_certificate_timestamp",
    0x0015: "padding",
    0x0016: "encrypt_then_mac",
    0x0017: "extended_master_secret",
    0x0023: "session_ticket",
    0x002b: "supported_versions",
    0x002d: "psk_key_exchange_modes",
    0x0033: "key_share",
    0x0037: "pre_shared_key",
    0x0022: "delegated_credentials",
    0x001b: "compressed_certificate",
}

GROUP_NAMES = {
    0x001d: "x25519", 0x0017: "secp256r1", 0x0018: "secp384r1",
    0x0019: "secp521r1", 0x011d: "x25519mlkem768", 0xfe0d: "x25519mlkem768",
    0x0a0a: "GREASE", 0x1a1a: "GREASE",
}
SIG_NAMES = {
    0x0403: "ecdsa_secp256r1_sha256", 0x0804: "rsa_pss_rsae_sha256",
    0x0401: "rsa_pkcs1_sha256", 0x0503: "ecdsa_secp384r1_sha384",
    0x0805: "rsa_pss_rsae_sha384", 0x0501: "rsa_pkcs1_sha384",
    0x0603: "ecdsa_secp521r1_sha512", 0x0806: "rsa_pss_rsae_sha512",
    0x0601: "rsa_pkcs1_sha512", 0x0201: "rsa_pkcs1_sha1",
    0x0203: "ecdsa_sha1",
}


def read_u16(buf, off):
    return struct.unpack_from("!H", buf, off)[0]


def parse(hex_str: str) -> dict:
    raw = bytes.fromhex(hex_str)
    if raw[0] != 0x16:
        raise ValueError("not a TLS handshake record")
    rec_len = (raw[3] << 8) | raw[4]
    hs = raw[5:5 + rec_len]
    if hs[0] != 0x01:
        raise ValueError("not a ClientHello")
    hs_len = (hs[1] << 16) | (hs[2] << 8) | hs[3]
    body = hs[4:4 + hs_len]
    off = 0
    legacy_version = read_u16(body, off); off += 2
    off += 32  # random
    sid_len = body[off]; off += 1 + sid_len
    cipher_len = read_u16(body, off); off += 2
    ciphers = [read_u16(body, off + i) for i in range(0, cipher_len, 2)]
    off += cipher_len
    comp_len = body[off]; off += 1
    comps = list(body[off:off + comp_len]); off += comp_len

    extensions = []
    ext_data = {}
    if off + 2 <= len(body):
        ext_len = read_u16(body, off); off += 2
        end = off + ext_len
        while off + 4 <= end:
            etype = read_u16(body, off); off += 2
            elen = read_u16(body, off); off += 2
            edata = body[off:off + elen]
            off += elen
            extensions.append(etype)
            ext_data[etype] = edata

    sni = None
    if 0x0000 in ext_data:
        d = ext_data[0x0000]
        if len(d) >= 5:
            sni = d[5:5 + read_u16(d, 3)].decode("ascii", "replace")

    groups = []
    if 0x000a in ext_data:
        d = ext_data[0x000a]
        if len(d) >= 2:
            glen = read_u16(d, 0)
            groups = [read_u16(d, 2 + i) for i in range(0, glen, 2)]

    point_formats = list(ext_data.get(0x000b, b"")[1:1 + ext_data.get(0x000b, b"\x00")[0]]) if 0x000b in ext_data else []

    sig_algs = []
    if 0x000d in ext_data:
        d = ext_data[0x000d]
        if len(d) >= 2:
            slen = read_u16(d, 0)
            sig_algs = [read_u16(d, 2 + i) for i in range(0, slen, 2)]

    alpn = []
    if 0x0010 in ext_data:
        d = ext_data[0x0010]
        if len(d) >= 2:
            llen = read_u16(d, 0)
            p = 2
            end = min(len(d), 2 + llen)
            while p + 1 <= end:
                plen = d[p]; p += 1
                alpn.append(d[p:p + plen].decode("ascii", "replace"))
                p += plen

    supported_versions = []
    if 0x002b in ext_data:
        d = ext_data[0x002b]
        if len(d) >= 1:
            vlen = d[0]
            supported_versions = [read_u16(d, 1 + i) for i in range(0, vlen, 2)]

    key_share_groups = []
    if 0x0033 in ext_data:
        d = ext_data[0x0033]
        if len(d) >= 2:
            klen = read_u16(d, 0)
            p = 2
            end = min(len(d), 2 + klen)
            while p + 4 <= end:
                g = read_u16(d, p)
                glen = read_u16(d, p + 2)
                key_share_groups.append(g)
                p += 4 + glen

    non_grease_ciphers = [c for c in ciphers if c not in GREASE]
    non_grease_exts = [e for e in extensions if e not in GREASE]
    non_grease_groups = [g for g in groups if g not in GREASE]

    ja3_str = ",".join(
        [str(legacy_version)]
        + [str(c) for c in ciphers]
        + [str(e) for e in extensions]
        + [str(g) for g in groups]
        + [str(f) for f in point_formats]
    )
    ja3 = hashlib.md5(ja3_str.encode()).hexdigest()

    # JA4_a: t + version(13/12/11/10) + d/i + cipher count (2) + ext count (2) + alpn first/last char
    ver_code = {0x0304: "13", 0x0303: "12", 0x0302: "11", 0x0301: "10"}.get(
        max(supported_versions) if supported_versions else legacy_version, "00"
    )
    sni_flag = "d" if sni else "i"
    alpn_code = (alpn[0][0] + alpn[0][-1]) if alpn else "00"
    ja4_a = f"t{ver_code}{sni_flag}{min(len(non_grease_ciphers), 99):02d}{min(len(non_grease_exts), 99):02d}{alpn_code}"

    # JA4_b: sorted cipher hex codes (12-bit) joined by comma, or hash if > 99
    ciphers_sorted = sorted(f"{c:04x}" for c in non_grease_ciphers)
    ja4_b = ",".join(ciphers_sorted)

    # JA4_c: sorted extensions (excluding SNI/ALPN) + '_' + sorted signature algorithms
    exts_sorted = sorted(f"{e:04x}" for e in non_grease_exts if e not in (0x0000, 0x0010))
    sigs_sorted = sorted(f"{s:04x}" for s in sig_algs)
    ja4_c = ",".join(exts_sorted) + "_" + ",".join(sigs_sorted)
    ja4_raw = f"{ja4_a}_{ja4_b}_{ja4_c}"
    ja4 = hashlib.sha256(ja4_raw.encode()).hexdigest()[:12]

    return {
        "record_version": f"0x{legacy_version:04x}",
        "supported_versions": [f"0x{v:04x}" for v in supported_versions],
        "sni": sni,
        "ciphers": [f"0x{c:04x} {CIPHER_NAMES.get(c, '')}".strip() for c in ciphers],
        "compression": comps,
        "extensions": [f"{e:04x} {EXT_NAMES.get(e, '')}".strip() for e in extensions],
        "groups": [f"0x{g:04x} {GROUP_NAMES.get(g, '')}".strip() for g in groups],
        "point_formats": point_formats,
        "signature_algorithms": [f"0x{s:04x} {SIG_NAMES.get(s, '')}".strip() for s in sig_algs],
        "alpn": alpn,
        "key_share_groups": [f"0x{g:04x} {GROUP_NAMES.get(g, '')}".strip() for g in key_share_groups],
        "grease_present": any(c in GREASE for c in ciphers) or any(e in GREASE for e in extensions),
        "ja3": ja3,
        "ja3_string": ja3_str,
        "ja4": ja4,
        "ja4_raw": ja4_raw,
        "client_hello_hex": hex_str,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("input", help="JSON capture file or hex string")
    ap.add_argument("--out", default="docs/research/clienthello_parsed.json")
    args = ap.parse_args()
    p = Path(args.input)
    text = p.read_text(encoding="utf-8") if p.exists() else args.input
    if text.lstrip().startswith("["):
        items = json.loads(text)
    else:
        items = [{"hex": text.strip()}]
    results = []
    for i, item in enumerate(items):
        try:
            r = parse(item["hex"])
            r["capture_index"] = i
            r["api"] = item.get("api")
            r["stack"] = item.get("stack", "")
            results.append(r)
        except Exception as e:
            results.append({"capture_index": i, "parse_error": str(e)})
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(results, indent=2, ensure_ascii=False), encoding="utf-8")
    for r in results:
        if "parse_error" in r:
            print(f"#{r['capture_index']} ERROR {r['parse_error']}")
        else:
            print(f"#{r['capture_index']} sni={r['sni']} ja3={r['ja3']} ja4={r['ja4']} "
                  f"ciphers={len(r['ciphers'])} exts={len(r['extensions'])} "
                  f"alpn={r['alpn']} grease={r['grease_present']}")
    print(f"[+] wrote {out}")


if __name__ == "__main__":
    main()
