#!/usr/bin/env bash
# Compile the unmodified LAME encoder as a replaceable shared library. No CLI, network or decoder.
set -euo pipefail
cd "$(dirname "$0")/.."
work="$PWD/.work"
mkdir -p "$work"
archive="$work/lame.tar.gz"
if [[ ! -e "$archive" ]]; then
    curl -q -fsSL --proto '=https' --max-time 100 --retry 2 \
        https://deb.debian.org/debian/pool/main/l/lame/lame_3.100.orig.tar.gz -o "$archive.part"
    mv "$archive.part" "$archive"
fi
printf '%s  %s\n' ddfe36cab873794038ae2c1210557ad34857a4b6bdc515785d1da9e175b1da1e "$archive" | sha256sum -c --status
src="$work/lame-src"
mkdir -p "$src"
tar -xzf "$archive" --strip-components=1 -C "$src"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
tools="${ANDROID_NDK_HOME:-$sdk/ndk/28.0.13004108}/toolchains/llvm/prebuilt/linux-x86_64/bin"
out="$PWD/app/build/generated/mp3"
mkdir -p "$out/assets/lame"
cp "$src/COPYING" "$src/LICENSE" "$out/assets/lame/"
build_mp3() {
    local abi=$1 target=$2 cc="$tools/${2}26-clang" cfg="$work/mp3-$1" dest="$out/jni/$1"
    mkdir -p "$cfg" "$dest"
    if [[ ! -f "$cfg/config.h" ]]; then
        (cd "$cfg"
        CC="$cc" AR="$tools/llvm-ar" RANLIB="$tools/llvm-ranlib" CFLAGS="-Os -fPIC" \
            "$src/configure" --host="$target" --disable-decoder --disable-frontend --disable-nasm \
            --disable-analyzer-hooks --disable-static --enable-shared >configure.log 2>&1) || {
            tail -25 "$cfg/configure.log"; exit 1;
        }
    fi
    local vector=()
    if [[ $abi == x86_64 ]]; then vector=("$src/libmp3lame/vector/xmm_quantize_sub.c"); fi
    local flags=(-shared -fPIC -O2 -Wl,-z,max-page-size=16384 -Wl,--no-undefined -Wl,--gc-sections -I"$src/include")
    "$cc" "${flags[@]}" -DNDEBUG -DHAVE_CONFIG_H "${vector[@]}" -I"$cfg" -I"$src/libmp3lame" -I"$src/mpglib" \
        -Wno-deprecated-non-prototype -Wno-unused-command-line-argument \
        "$src"/libmp3lame/{VbrTag,bitstream,encoder,fft,gain_analysis,id3tag,lame,newmdct,presets,psymodel,quantize,quantize_pvt,reservoir,set_get,tables,takehiro,util,vbrquantize,version,mpglib_interface}.c \
        -Wl,-soname,libmp3lame.so -lm -o "$dest/libmp3lame.so"
    "$cc" "${flags[@]}" native/mp3.c -L"$dest" -lmp3lame -Wl,-soname,libsodamp3.so -o "$dest/libsodamp3.so"
    "$tools/llvm-strip" --strip-unneeded "$dest"/{libmp3lame,libsodamp3}.so
}
build_mp3 x86_64 x86_64-linux-android
build_mp3 arm64-v8a aarch64-linux-android
