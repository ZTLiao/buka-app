@echo off
rem ---------------------------------------------------------------------------
rem Drop-in shim for BoringSSL's crypto/err/err_data_generate.go.
rem The 2023 BoringSSL tree normally needs a Go toolchain at build time; this
rem script calls the equivalent Python generator (gen_err_data.py) instead.
rem ---------------------------------------------------------------------------
python "%~dp0gen_err_data.py" "%~dp0boringssl\crypto\err"
