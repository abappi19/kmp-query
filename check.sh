#!/usr/bin/env bash
# Runs every check CI runs, plus the ones CI can't: iOS tests on a Mac, Linux tests on Linux, the wasm and js compiles, and the js and wasm browser tests when CHROME_BIN is set.
# Run it before opening a pull request: ./check.sh
set -euo pipefail
cd "$(dirname "$0")"

tasks=(
  spotlessCheck
  :library:jvmTest :compose:jvmTest
  :library:checkLegacyAbi :compose:checkLegacyAbi
  :library:compileKotlinWasmJs :compose:compileKotlinWasmJs
  :library:compileKotlinJs :compose:compileKotlinJs
)
case "$(uname -s)" in
  Darwin) tasks+=(:library:iosSimulatorArm64Test :compose:compileKotlinIosSimulatorArm64 :library:compileTestKotlinLinuxX64) ;;
  Linux) tasks+=(:library:linuxX64Test) ;;
esac
[ -n "${CHROME_BIN:-}" ] && tasks+=(:library:jsBrowserTest :library:wasmJsBrowserTest)

./gradlew "${tasks[@]}" "$@"
