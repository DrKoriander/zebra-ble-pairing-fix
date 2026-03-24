#!/bin/bash
# Build script for BLE Pairing Fix APK
# Requires: JDK 11+, Android SDK (platforms;android-30, build-tools;34.0.0)

set -e

# Configure paths
JAVA_HOME="${JAVA_HOME:-/path/to/jdk}"
ANDROID_SDK="${ANDROID_SDK:-$HOME/android-sdk}"
ANDROID_JAR="$ANDROID_SDK/platforms/android-30/android.jar"
BUILD_TOOLS="$ANDROID_SDK/build-tools/34.0.0"

export PATH="$JAVA_HOME/bin:$PATH"

echo "=== Building BLE Pairing Fix APK ==="

# Clean
rm -rf build
mkdir -p build/classes build/apk

# Step 1: Compile Java
echo "Compiling..."
javac -source 11 -target 11 \
  -cp "$ANDROID_JAR" \
  -d build/classes \
  src/com/blepair/tool/MainActivity.java

# Step 2: Create DEX
echo "Creating DEX..."
"$BUILD_TOOLS/d8" \
  --output build/apk/ \
  build/classes/com/blepair/tool/*.class

# Step 3: Package APK
echo "Packaging APK..."
"$BUILD_TOOLS/aapt" package -f \
  -M AndroidManifest.xml \
  -I "$ANDROID_JAR" \
  -F build/blepair-unsigned.apk \
  build/apk/

# Step 4: Align
echo "Aligning..."
"$BUILD_TOOLS/zipalign" -f 4 \
  build/blepair-unsigned.apk \
  build/blepair-aligned.apk

# Step 5: Sign
if [ ! -f debug.keystore ]; then
  echo "Generating debug keystore..."
  keytool -genkeypair -v -keystore debug.keystore \
    -alias debug -keyalg RSA -keysize 2048 -validity 365 \
    -storepass android -keypass android -dname "CN=Debug"
fi

echo "Signing APK..."
"$BUILD_TOOLS/apksigner" sign \
  --ks debug.keystore --ks-pass pass:android \
  --out build/blepair.apk \
  build/blepair-aligned.apk

echo ""
echo "=== Build complete: build/blepair.apk ==="
echo ""
echo "Install: adb install -r build/blepair.apk"
echo "Run:     adb shell am start -n com.blepair.tool/.MainActivity"
