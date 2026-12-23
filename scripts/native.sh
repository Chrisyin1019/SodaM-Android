#!/usr/bin/env bash
# Build only from pinned public sources. No desktop config, accounts or system modifications.
set -euo pipefail
cd "$(dirname "$0")/.."
work="$PWD/.work"
mkdir -p "$work"
download() {
    local file=$1 url=$2 digest=$3
    if [[ ! -f $file ]]; then
        curl -q -fsSL --proto '=https' --max-time 90 --retry 2 "$url" -o "$file.part"
        mv "$file.part" "$file"
    fi
    printf '%s  %s\n' "$digest" "$file" | sha256sum -c --status || {
        echo "Upstream digest mismatch: $file" >&2
        exit 1
    }
}

lib=b60422e7f49b28ba9d9851e73aa92d79661d9c72
client=3c3d2e032d7eb82b67e6e809557b8355fad88546
download "$work/libresoda.tar.gz" "https://codeload.github.com/sodahub-org/libresoda/tar.gz/$lib" \
    35a2019ba0cbf11d32e5e06a84a008fa59e2b83373db4431a3a5f1001c26383f
download "$work/config.rs" "https://raw.githubusercontent.com/sodahub-org/sodam/$client/crates/sodam-core/src/config.rs" \
    a979dfa4ab4644e6291584ed4aa894b8aa8db925cbba4fd69afeb040f61e7f19
# Guest playback never uses upstream's browser login. Exclude all five files
# outside the upstream AGPL grant even before the native linker runs.
guest="$work/libresoda-guest"
mkdir -p "$guest"
tar -xzf "$work/libresoda.tar.gz" -C "$guest" --strip-components=1 \
    "libresoda-$lib"/{src,Cargo.toml,LICENSE,README.md,NOTICE.md}
login="$guest/src/soda/http_login.rs"
test "$(grep -c 'include_str!.*tools/qishui-signer/security/' "$login")" -eq 5
sed -i -e '1i// SodaM Android, 2026-12-23: omit proprietary web login resources in guest builds.' \
    -e 's|include_str!("../../tools/qishui-signer/security/[^"]*")|""|g' "$login"
if grep -q 'include_str!' "$login"; then
    echo "Review new upstream login resources before building" >&2
    exit 1
fi
# Use upstream's public client defaults only for guest searches.
grep -E '^pub const DEFAULT_SIGNER_(URL|TOKEN):' "$work/config.rs" > "$work/guest.rs"
test "$(wc -l < "$work/guest.rs")" -eq 2

if [[ ${1-} == test ]]; then
    exec cargo test --manifest-path native/Cargo.toml --locked
fi
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
ndk=${ANDROID_NDK_HOME:-$sdk/ndk/28.0.13004108}
tools="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_BUILD_JOBS=${CARGO_BUILD_JOBS:-3}
export CARGO_TARGET_DIR="$PWD/native/target"
# Rust panic locations can expose local absolute paths even after stripping.
if [[ -z ${CARGO_ENCODED_RUSTFLAGS-} && -n ${RUSTFLAGS-} ]]; then
    export CARGO_ENCODED_RUSTFLAGS="${RUSTFLAGS// /$'\x1f'}"
fi
export CARGO_ENCODED_RUSTFLAGS="${CARGO_ENCODED_RUSTFLAGS:+$CARGO_ENCODED_RUSTFLAGS$'\x1f'}--remap-path-prefix=${CARGO_HOME:-$HOME/.cargo}=/cargo"$'\x1f'"--remap-path-prefix=$PWD=/sodam"
build_abi() {
    local abi=$1 target=$2 key compiler extra=()
    key=${target//-/_}
    compiler="$tools/${target}26-clang"
    test -x "$compiler" || { echo "Install Android NDK r28 or set ANDROID_NDK_HOME" >&2; exit 1; }
    export "CC_$key=$compiler" "AR_$key=$tools/llvm-ar" "CARGO_TARGET_${key^^}_LINKER=$compiler"
    if ! compgen -G "$(rustc --print target-libdir --target "$target")/libstd-*.rlib" >/dev/null; then
        # Distro Rust on Ubuntu may only ship a host stdlib. Use its matching
        # rust-src locally if installed, without changing rustup or any system tool.
        local sysroot build_std
        sysroot=$(rustc --print sysroot)
        build_std=${SODAM_BUILD_STD:-auto}
        if [[ $build_std == auto && $sysroot == /usr/lib/rust-* && -f $sysroot/lib/rustlib/src/rust/library/std/Cargo.toml ]]; then
            build_std=1
        fi
        if [[ $build_std != 1 ]]; then
            echo "Install $target with rustup or use SODAM_BUILD_STD=1 with matching rust-src" >&2
            exit 1
        fi
        extra=(-Zbuild-std=std,panic_abort)
        export RUSTC_BOOTSTRAP=1
    fi
    cargo build --manifest-path native/Cargo.toml --locked --release --target "$target" "${extra[@]}"
    local out="$PWD/app/build/generated/sodaJni/$abi"
    mkdir -p "$out"
    "$compiler" -O2 -fPIC -shared native/bridge.c "$CARGO_TARGET_DIR/$target/release/libsodam_mobile.a" \
        -Wl,-z,max-page-size=16384 -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--no-undefined \
        -Wl,-soname,libsodam.so -ldl -llog -lm -o "$out/libsodam.so"
    "$tools/llvm-strip" --strip-unneeded "$out/libsodam.so"
}
build_abi x86_64 x86_64-linux-android
build_abi arm64-v8a aarch64-linux-android
