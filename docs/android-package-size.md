# Android package size

The default debug APK now contains only ARM64 native libraries, for most modern physical phones. This avoids putting several copies of the full Agora SDK into one sideloaded APK. Firebase, Agora audio/video, Compose resources and signing behavior are unchanged.

- Default: `./gradlew :app:assembleDebug` (ARM64).
- Emulator: `./gradlew :app:assembleDebug -PjaanifyDebugAbi=x86_64`.
- 32-bit ARM phone, when supported by dependencies: `./gradlew :app:assembleDebug -PjaanifyDebugAbi=armeabi-v7a`.
- Universal debug APK (larger): `./gradlew :app:assembleDebug -PjaanifyDebugAbi=all`.
- Verify a connected Android device with `adb shell getprop ro.product.cpu.abilist`.
- Inspect the artifact with Android Studio **Build > Analyze APK**, or run `python3 scripts/report-apk-size.py app/build/outputs/apk/debug/app-debug.apk`.
- The signed release AAB retains all supported architectures; Google Play distributes optimized packages for the target device. Keep using the original signing instructions from the README and release script.

APK download size, archive size, installed storage, data/cache, and Android App Bundle upload size are separate metrics. Do not use the size of the repository or Gradle caches as an app-size metric.

Further release optimization (R8/resource shrinking or switching Agora SDK editions) needs an instrumented and real-device regression test for sign-in and incoming/outgoing voice/video calls before release. Do not remove native libraries or change RTC features blindly.
