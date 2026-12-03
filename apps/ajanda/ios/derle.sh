#!/bin/sh
# Ajanda iOS/iPadOS derlemesi.
#
#   ./derle.sh hazirla     Rust çekirdeği (iOS + simülatör) -> XCFramework, Swift bağlamaları, Xcode projesi
#   ./derle.sh test        hazirla + simülatörde birim testleri
#   ./derle.sh simulator   hazirla + simülatör .app (cikti/Ajanda-simulator.app.zip)
#   ./derle.sh ipa         hazirla + imzasız .ipa (cikti/Ajanda-unsigned.ipa; AltStore/Sideloadly ile imzalanır)
#   ./derle.sh hepsi       test + simulator + ipa
#
# Gereksinimler: Xcode 16+, xcodegen, rustup araç zinciri ve hedefleri:
#   rustup target add aarch64-apple-ios aarch64-apple-ios-sim
set -eu

KOMUT="${1:-hepsi}"
IOS_DIZINI="$(cd "$(dirname "$0")" && pwd)"
AJANDA_DIZINI="$(cd "$IOS_DIZINI/.." && pwd)"
URETILEN="$IOS_DIZINI/Uretilen"
CIKTI="$IOS_DIZINI/cikti"
DERLEME="$IOS_DIZINI/build"
HEDEFLER="aarch64-apple-ios aarch64-apple-ios-sim"
SIM_HEDEF="${AJANDA_SIMULATOR:-iPhone 17 Pro}"

# Rust'ın bağlayıcısı ve `cc` crate'i PATH'teki `cc` adlı başka bir araca takılmasın.
export CC=/usr/bin/clang
# Yayın ikilisine derleyen makinenin yolları (ev dizini, kullanıcı adı) girmesin: panik konumları yeniden adlanır.
export RUSTFLAGS="${RUSTFLAGS:-} --remap-path-prefix=${CARGO_HOME:-$HOME/.cargo}=/cargo --remap-path-prefix=$(cd "$(dirname "$0")/../../.." && pwd)=/eren-kit --remap-path-prefix=$HOME=/home"
export CARGO_TARGET_AARCH64_APPLE_DARWIN_LINKER=/usr/bin/clang
export CARGO_TARGET_X86_64_APPLE_DARWIN_LINKER=/usr/bin/clang
export IPHONEOS_DEPLOYMENT_TARGET=17.0
# Simülatörde geçici (ad-hoc) imza: imzasız derlemede anahtarlık yetkisi yok (errSecMissingEntitlement
# -34018), cihaz anahtarı saklanamaz. Ekip gerekmez.
SIM_IMZA="CODE_SIGN_STYLE=Manual CODE_SIGN_IDENTITY=- DEVELOPMENT_TEAM="

hazirla() {
    sysroot="$(rustc --print sysroot)"
    for h in $HEDEFLER; do
        if [ ! -d "$sysroot/lib/rustlib/$h" ]; then
            echo "Eksik Rust hedefi: $h  ->  rustup target add $h" >&2
            exit 1
        fi
    done
    cd "$AJANDA_DIZINI"
    for h in $HEDEFLER; do
        echo "== Rust çekirdeği: $h"
        cargo rustc -p ajanda-cekirdek --lib --release --target "$h" --crate-type staticlib
    done
    echo "== Bağlama üreticisi ve masaüstü kitaplığı"
    cargo build -p ajanda-cekirdek -p uniffi-bindgen --release

    rm -rf "$URETILEN"
    mkdir -p "$URETILEN/Swift" "$URETILEN/basliklar"
    dylib="target/release/libajanda_cekirdek.dylib"
    ./target/release/uniffi-bindgen generate --library "$dylib" --language swift --out-dir "$URETILEN/gecici"
    mv "$URETILEN/gecici/ajanda_cekirdek.swift" "$URETILEN/Swift/"
    mv "$URETILEN/gecici/ajanda_cekirdekFFI.h" "$URETILEN/basliklar/"
    mv "$URETILEN/gecici/ajanda_cekirdekFFI.modulemap" "$URETILEN/basliklar/module.modulemap"
    rm -rf "$URETILEN/gecici"

    echo "== XCFramework"
    xcodebuild -create-xcframework \
        -library target/aarch64-apple-ios/release/libajanda_cekirdek.a -headers "$URETILEN/basliklar" \
        -library target/aarch64-apple-ios-sim/release/libajanda_cekirdek.a -headers "$URETILEN/basliklar" \
        -output "$URETILEN/AjandaCekirdek.xcframework" >/dev/null

    echo "== Xcode projesi"
    cd "$IOS_DIZINI"
    xcodegen generate --quiet
}

test_et() {
    cd "$IOS_DIZINI"
    xcodebuild test -project Ajanda.xcodeproj -scheme Ajanda \
        -destination "platform=iOS Simulator,name=$SIM_HEDEF" \
        -derivedDataPath "$DERLEME" $SIM_IMZA -quiet
}

simulator() {
    cd "$IOS_DIZINI"
    xcodebuild build -project Ajanda.xcodeproj -scheme Ajanda -configuration Release \
        -sdk iphonesimulator -destination "generic/platform=iOS Simulator" \
        -derivedDataPath "$DERLEME" $SIM_IMZA -quiet
    mkdir -p "$CIKTI"
    app="$DERLEME/Build/Products/Release-iphonesimulator/Ajanda.app"
    rm -f "$CIKTI/Ajanda-simulator.app.zip"
    (cd "$(dirname "$app")" && ditto -c -k --keepParent Ajanda.app "$CIKTI/Ajanda-simulator.app.zip")
    echo "-> $CIKTI/Ajanda-simulator.app.zip"
}

ipa() {
    cd "$IOS_DIZINI"
    xcodebuild build -project Ajanda.xcodeproj -scheme Ajanda -configuration Release \
        -sdk iphoneos -destination "generic/platform=iOS" \
        -derivedDataPath "$DERLEME" CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" -quiet
    mkdir -p "$CIKTI"
    paket="$(mktemp -d)"
    mkdir -p "$paket/Payload"
    cp -R "$DERLEME/Build/Products/Release-iphoneos/Ajanda.app" "$paket/Payload/"
    rm -f "$CIKTI/Ajanda-unsigned.ipa"
    (cd "$paket" && zip -qry "$CIKTI/Ajanda-unsigned.ipa" Payload)
    rm -rf "$paket"
    echo "-> $CIKTI/Ajanda-unsigned.ipa"
}

case "$KOMUT" in
    hazirla) hazirla ;;
    test) hazirla; test_et ;;
    simulator) hazirla; simulator ;;
    ipa) hazirla; ipa ;;
    hepsi) hazirla; test_et; simulator; ipa ;;
    *) echo "kullanım: $0 [hazirla|test|simulator|ipa|hepsi]" >&2; exit 2 ;;
esac
