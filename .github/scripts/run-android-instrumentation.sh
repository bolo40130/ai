#!/usr/bin/env bash
set -euo pipefail

diag="$PWD/.ci/android-test-diagnostics"
mkdir -p "$diag"
serial="emulator-5554"

capture_failure_diagnostics() {
  local status=$?
  if [[ "$status" -ne 0 ]]; then
    echo "Instrumentation setup/test failed with exit code $status; collecting emulator diagnostics." >&2
    adb devices -l > "$diag/adb-devices-failure.txt" 2>&1 || true
    timeout 30s adb -s "$serial" logcat -b all -d -v threadtime > "$diag/failure-logcat.txt" 2>&1 || true
    timeout 30s adb -s "$serial" shell dumpsys package > "$diag/failure-package-service.txt" 2>&1 || true
    timeout 30s adb -s "$serial" shell dumpsys activity activities > "$diag/failure-activities.txt" 2>&1 || true
    timeout 30s adb -s "$serial" shell dumpsys meminfo com.personalassistant.ai > "$diag/failure-app-meminfo.txt" 2>&1 || true
  fi
  return "$status"
}
trap capture_failure_diagnostics EXIT

adb start-server
online=""
for attempt in $(seq 1 60); do
  state="$(adb devices | awk -v serial="$serial" '$1 == serial {print $2; exit}')"
  if [[ "$state" == "device" ]]; then
    online="yes"
    break
  fi
  sleep 5
done
if [[ "$online" != "yes" ]]; then
  adb devices -l > "$diag/adb-devices.txt" 2>&1 || true
  echo "Emulator did not become online within five minutes." >&2
  exit 1
fi

booted=""
for attempt in $(seq 1 60); do
  booted="$(adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | awk 'NF {print $1; exit}')"
  if [[ "$booted" == "1" ]]; then
    break
  fi
  sleep 5
done
if [[ "$booted" != "1" ]]; then
  adb -s "$serial" logcat -d -v threadtime > "$diag/boot-logcat.txt" 2>&1 || true
  adb devices -l > "$diag/adb-devices.txt" 2>&1 || true
  echo "Emulator did not finish booting." >&2
  exit 1
fi

install_with_retry() {
  local description="$1"
  shift
  local attempt
  for attempt in 1 2 3; do
    echo "Installing $description (attempt $attempt/3)."
    if adb -s "$serial" install "$@"; then
      return 0
    fi
    echo "Install attempt $attempt failed; checking emulator/package service before retry." >&2
    adb devices -l > "$diag/adb-devices-install-attempt-$attempt.txt" 2>&1 || true
    timeout 20s adb -s "$serial" logcat -b all -d -v threadtime > "$diag/install-attempt-$attempt-logcat.txt" 2>&1 || true
    timeout 30s adb -s "$serial" wait-for-device || true
    sleep 8
  done
  echo "Failed to install $description after three attempts." >&2
  return 1
}

install_with_retry "application APK" -r artifacts/debug/app-debug.apk
install_with_retry "instrumentation APK" -r -t artifacts/androidTest/debug/app-debug-androidTest.apk
# Keep the emulator run free of unrelated Bluetooth startup churn.
adb -s "$serial" shell svc bluetooth disable >/dev/null 2>&1 || true
adb -s "$serial" logcat -c >/dev/null 2>&1 || true

set +e
test_scope="${ANDROID_INSTRUMENTATION_TEST_SCOPE:-focused}"
case "$test_scope" in
  focused)
    # Fast emulator gate: six Tool Center cards, provider settings, bilingual Voice Center cards, Test Center navigation/module/history, chat touch targets, and bounded learning-data regressions.
    test_filter="com.personalassistant.ai.AppDesignSystemInstrumentedTest#lightAndDarkSelectionsResolveTheirOwnSemanticPalettes,com.personalassistant.ai.AppDesignSystemInstrumentedTest#followSystemUsesTheCurrentAndroidNightConfiguration,com.personalassistant.ai.ToolsSettingsUiInstrumentedTest#toolCategoryCardsCanGrowBeyondTheirMinimumHeight,com.personalassistant.ai.ToolsSettingsUiInstrumentedTest#toolsCenterOpensCurrentGeminiGroqSettings,com.personalassistant.ai.ToolsSettingsUiInstrumentedTest#voiceCenterShowsIndependentChineseAndItalianProfileCards,com.personalassistant.ai.ToolsSettingsUiInstrumentedTest#testCenterIsReachableAndShowsUnifiedModuleAndHistoryEntries,com.personalassistant.ai.MainActivityNavigationInstrumentedTest#chatMessageActionsMeetMinimumTouchTarget,com.personalassistant.ai.MainActivityNavigationInstrumentedTest#chatComposerActionsMeetMinimumTouchTarget,com.personalassistant.ai.LocalMemoryStoreInstrumentedTest#dueVocabularyExcludesCardsThatHaveBeenSuccessfullyRescheduled,com.personalassistant.ai.LocalMemoryStoreInstrumentedTest#lessonStageStartAndCompletionPersistAndEnforcePrerequisites"
    echo "Running focused Android instrumentation regressions."
    timeout --signal=TERM --kill-after=30s 20m adb -s "$serial" shell am instrument -w -r -e class "$test_filter" com.personalassistant.ai.test/androidx.test.runner.AndroidJUnitRunner > "$diag/instrumentation.txt" 2>&1
    ;;
  full)
    echo "Running the complete Android instrumentation suite."
    timeout --signal=TERM --kill-after=30s 20m adb -s "$serial" shell am instrument -w -r com.personalassistant.ai.test/androidx.test.runner.AndroidJUnitRunner > "$diag/instrumentation.txt" 2>&1
    ;;
  *)
    echo "Unknown ANDROID_INSTRUMENTATION_TEST_SCOPE: $test_scope" >&2
    exit 2
    ;;
esac
test_status=$?
set -e

cat "$diag/instrumentation.txt"
if ! grep -Eq '^OK \([1-9][0-9]* tests?\)$' "$diag/instrumentation.txt"; then
  test_status=1
fi

adb devices -l > "$diag/adb-devices.txt" 2>&1 || true
timeout 30s adb -s "$serial" logcat -b all -d -v threadtime > "$diag/logcat.txt" 2>&1 || true
# Capture supported, targeted state dumps. "dumpsys activity instrumentation" is not
# a valid subcommand on the API 34 emulator; unrestricted meminfo can also time out.
timeout 30s adb -s "$serial" shell dumpsys activity activities > "$diag/activity-activities.txt" 2>&1 || true
timeout 30s adb -s "$serial" shell dumpsys activity processes > "$diag/activity-processes.txt" 2>&1 || true
timeout 30s adb -s "$serial" shell dumpsys meminfo com.personalassistant.ai > "$diag/app-meminfo.txt" 2>&1 || true
exit "$test_status"
