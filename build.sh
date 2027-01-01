#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_PLATFORM:?Set ANDROID_PLATFORM to SDK platform directory containing android.jar}"
: "${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS to SDK build tools directory}"
: "${TEXTPOCKET_KEYSTORE:?Set TEXTPOCKET_KEYSTORE to a local signing keystore}"
B="$ANDROID_BUILD_TOOLS"; A="$ANDROID_PLATFORM/android.jar"
mkdir -p build/classes build/dex build/test
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 -d build/test src/main/java/io/mutanex/textpocket/Codec.java
java -m jdk.compiler/com.sun.tools.javac.Main -source 11 -target 11 -encoding UTF-8 -cp build/test -d build/test tests/CodecTest.java
java -Xmx128m -cp build/test io.mutanex.textpocket.CodecTest
"$B/aapt2" compile --dir src/main/res -o build/res.zip
"$B/aapt2" link -I "$A" --manifest src/main/AndroidManifest.xml --java build -o build/resources.apk build/res.zip
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 -classpath "$A" -d build/classes $(find src/main/java -name '*.java')
"$B/d8" --min-api 26 --lib "$A" --output build/dex $(find build/classes -name '*.class')
cp build/resources.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$B/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$B/apksigner" sign --ks "$TEXTPOCKET_KEYSTORE" --ks-key-alias textpocket --ks-pass env:TEXTPOCKET_STOREPASS --key-pass env:TEXTPOCKET_KEYPASS --out build/TextPocket.apk build/aligned.apk
"$B/apksigner" verify --verbose --print-certs build/TextPocket.apk
"$B/aapt2" dump badging build/TextPocket.apk
