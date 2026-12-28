#!/usr/bin/env sh
# ---------------------------------------------------------------------------
# POSIX 版 Go 生成器替代品：BoringSSL 构建时用它生成 err_data.c。
# ---------------------------------------------------------------------------
DIR=$(cd "$(dirname "$0")" && pwd)
exec python3 "$DIR/gen_err_data.py" "$DIR/boringssl/crypto/err"
