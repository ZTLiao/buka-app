"""Compare restored BoringSSL ClientHello against the original Flutter ground truth."""
import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from parse_client_hello import parse


def pick(items, label):
    parsed = []
    for item in items:
        try:
            r = parse(item["hex"])
            r["label"] = label
            parsed.append(r)
        except Exception:
            pass
    return parsed


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--original", default="docs/research/clienthello_original.json")
    ap.add_argument("--restored", default="docs/research/clienthello_buka.json")
    ap.add_argument("--out", default="docs/research/ja3_comparison.json")
    args = ap.parse_args()

    orig = pick(json.loads(Path(args.original).read_text(encoding="utf-8")), "original")
    restored = pick(json.loads(Path(args.restored).read_text(encoding="utf-8")), "restored")

    def summarize(items):
        seen = {}
        for r in items:
            key = r["ja3"]
            seen.setdefault(key, r)
        return seen

    o = summarize(orig)
    n = summarize(restored)
    report = {
        "original_fingerprints": [
            {"sni": r["sni"], "ja3": r["ja3"], "ja4": r["ja4"],
             "ciphers": len(r["ciphers"]), "extensions": r["extensions"],
             "groups": r["groups"], "sig_algs": r["signature_algorithms"],
             "alpn": r["alpn"], "grease": r["grease_present"]}
            for r in o.values()
        ],
        "restored_fingerprints": [
            {"sni": r["sni"], "ja3": r["ja3"], "ja4": r["ja4"],
             "ciphers": len(r["ciphers"]), "extensions": r["extensions"],
             "groups": r["groups"], "sig_algs": r["signature_algorithms"],
             "alpn": r["alpn"], "grease": r["grease_present"]}
            for r in n.values()
        ],
    }
    # Match the CopyManga API fingerprint from both sides
    target_ja3s = {r["ja3"] for r in o.values() if r["sni"] and "copy" in r["sni"]}
    matches = [r for r in n.values() if r["ja3"] in target_ja3s]
    report["exact_match"] = bool(matches)
    report["matched"] = [
        {"sni": r["sni"], "ja3": r["ja3"], "ja4": r["ja4"]} for r in matches
    ]
    Path(args.out).write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(report, indent=2, ensure_ascii=False))
    return 0 if report["exact_match"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
