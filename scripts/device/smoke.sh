#!/usr/bin/env bash
# Emulator smoke test for the release APK (run by CI inside reactivecircus/android-emulator-runner).
#
# Installs the APK and, through the real UI:
#   - opens every main screen,
#   - opens every game mode twice: career level 1 and a free-play Insane puzzle,
#   - swipes on a 2048 board,
#   - plays a shared-puzzle code,
#   - solves a 4x4 Mini Sudoku from a code and shares the result picture,
#   - checks that an unfinished game survives a process kill,
#   - switches to the dark theme, rotates in the middle of a game, and checks landscape layouts,
# then records start-up time, generation timings, memory and frame statistics, and fails on any
# crash, ANR or missing screen.
#
# Usage: smoke.sh <apk> <output dir>
set -u
APK="$1"
OUT="$2"
HERE="$(cd "$(dirname "$0")" && pwd)"
PKG=com.mindgrid.app
mkdir -p "$OUT/shots"
SUMMARY="$OUT/summary.txt"
: > "$SUMMARY"
FAILS=0

ui() { python3 "$HERE/ui.py" "$@"; }
log() { echo "$*" | tee -a "$SUMMARY"; }
shot() { adb exec-out screencap -p > "$OUT/shots/$1.png"; }
fail() { FAILS=$((FAILS + 1)); log "FAIL: $*"; shot "fail-$FAILS"; }
alive() { [ -n "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.2; }
launch() { adb shell am start -W -n "$PKG/.MainActivity" | tr -d '\r'; }
rotate() { adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation "$1"; sleep 3; }
to_library() { ui tap "text:See all" --scroll 4 --timeout 40; }
recover() {
  log "  recovering: restarting the app"
  adb shell am force-stop "$PKG"
  sleep 1
  launch > /dev/null
  sleep 2
  to_library || log "  could not reach the library after the restart"
}
# Waits for the puzzle board (dismissing a tutorial if one opens), then takes a screenshot.
open_board() {
  if ! ui wait id:board --timeout 150 --dismiss "text:Let's play"; then fail "$1: the board did not appear"; return 1; fi
  sleep 1.5
  if ui exists "text:Let's play"; then ui tap "text:Let's play" --timeout 5; sleep 1; fi
  shot "$1"
  if ! alive; then fail "$1: the app process died"; return 1; fi
  return 0
}

# Keep the screen on and unlocked: with the display off, screenshots are black and taps are lost.
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard > /dev/null 2>&1 || true
adb shell input keyevent 82
# Give the freshly booted system a moment, and close any system dialog left over from boot.
sleep 15
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1 || true
sleep 2
adb logcat -G 16M > /dev/null 2>&1 || true
adb logcat -c
adb install -r "$APK" > /dev/null || { log "FAIL: adb install"; exit 1; }
adb logcat -v threadtime > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

log "device: $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r')), $(adb shell wm size | tail -1 | tr -d '\r')"
log "apk: $(basename "$APK"), $(stat -c %s "$APK") bytes"

# ---- Cold start and home ----
start_ms=$(launch | awk '/TotalTime/ {print $2}')
log "cold start: ${start_ms:-?} ms (am start -W TotalTime, includes the splash)"
if ui wait "text:Statistics" --timeout 40; then sleep 2; shot 01-home; else fail "the home screen did not appear"; fi

# ---- Every game mode ----
to_library || fail "the game library could not be opened"
sleep 1
shot 02-library
MODES="dot_connect zip number_trail one_line maze mini_sudoku classic_sudoku number_path game_2048 patches n_queens light_up nonogram memory_grid pattern_logic color_sort"
for m in $MODES; do
  log "== $m"
  if ! ui tap "id:mode-$m" --scroll 10 --timeout 90; then fail "$m: not found in the library"; recover; continue; fi
  if [ "$m" = "patches" ] || [ "$m" = "mini_sudoku" ]; then sleep 1; shot "$m-mode-screen"; fi
  if ! ui tap id:play-career --scroll 2 --timeout 20; then fail "$m: career button not found"; recover; continue; fi
  if ui wait "text:Let's play" --timeout 8; then sleep 1; shot "$m-tutorial"; ui tap "text:Let's play" --timeout 5; fi
  open_board "$m-career" || { recover; continue; }
  if [ "$m" = "game_2048" ]; then
    for d in left up right down left up; do ui swipe id:board "$d"; done
    sleep 1
    shot "$m-after-swipes"
  fi
  back
  if ! ui tap id:tier-INSANE --scroll 4 --timeout 20; then fail "$m: Insane chip not found"; recover; continue; fi
  sleep 0.5
  if ! ui tap id:play-free --scroll 4 --timeout 20; then fail "$m: free-play button not found"; recover; continue; fi
  open_board "$m-insane" || { recover; continue; }
  back
  back
done
back # library -> home
sleep 1

# ---- Main screens ----
for s in Statistics Achievements Settings; do
  if ui tap "text:$s" --timeout 15; then sleep 1.5; shot "screen-$s"; back; else fail "home: $s button not found"; fi
done
if ui tap "text:All dailies" --scroll 3 --timeout 20; then sleep 1.5; shot screen-daily; back; else fail "home: All dailies not found"; fi

# ---- Shared puzzle code ----
if ui tap "text:Play a shared puzzle" --scroll 4 --timeout 20; then
  ui tap class:android.widget.EditText --timeout 5
  adb shell input text "GG1-DOT-N-3F9A2C"
  sleep 1
  shot share-dialog
  if ui tap "text:Play" --timeout 10; then open_board shared-puzzle; back; else fail "share dialog: Play button not found"; fi
else
  fail "home: shared-puzzle card not found"
fi
# ---- Result picture ----
# GG1-SDM-B-SHARE always makes the same 4x4 Mini Sudoku. Its answers (cell:digit, cells numbered row by
# row from 0) were worked out with the puzzle engine.
SUDOKU_ANSWERS="0:4 2:1 6:2 8:3 10:4 12:2 14:3 15:1"
if ui tap "text:Play a shared puzzle" --scroll 4 --timeout 20; then
  ui tap class:android.widget.EditText --timeout 5
  adb shell input text "GG1-SDM-B-SHARE"
  sleep 1
  if ui tap "text:Play" --timeout 10 && open_board share-sudoku; then
    # shellcheck disable=SC2086
    ui keypad id:board 4 $SUDOKU_ANSWERS || fail "share: could not enter the Sudoku answers"
    if ui wait id:share-result --timeout 20; then
      sleep 2
      shot share-results
      ui tap id:share-result --timeout 10
      sleep 5
      shot share-sheet
      top=$(adb shell dumpsys activity activities | tr -d '\r' | grep -m1 -E "topResumedActivity|mResumedActivity")
      case "$top" in
        *Chooser*) log "share sheet: open" ;;
        *) fail "share: the share sheet did not open ($top)" ;;
      esac
      picture=$(grep -E " MindGrid *: share: picture" "$OUT/logcat.txt" | tail -1 | sed -E 's/.* MindGrid *: //')
      if [ -n "$picture" ]; then log "$picture"; else fail "share: no result picture was made"; fi
      back # close the share sheet
      back # leave the results
    else
      fail "share: the results card did not appear after solving"
    fi
  fi
else
  fail "home: shared-puzzle card not found (result picture)"
fi
# Restart the app: unfinished games must still be offered for resuming afterwards.
adb shell am force-stop "$PKG"
sleep 1
launch > /dev/null

# ---- Autosave across a process kill ----
log "== autosave across a process kill"
if ui tap "text:Resume" --scroll 2 --timeout 40; then
  open_board resume-before-kill
  adb shell input keyevent KEYCODE_HOME
  sleep 2
  adb shell am kill "$PKG"
  sleep 2
  if alive; then log "  note: the process was still alive after am kill"; fi
  launch > /dev/null
  if ui tap "text:Resume" --scroll 2 --timeout 40; then open_board resume-after-kill; back; else fail "no resume card after the process was killed"; fi
else
  fail "home: no resume card although games were left unfinished"
fi

# ---- Dark theme, rotation and landscape layouts ----
log "== dark theme, rotation, landscape"
if ui tap "text:Settings" --timeout 15 && ui tap "text:Dark" --scroll 2 --timeout 15; then
  sleep 1
  shot settings-dark
  back
else
  fail "settings: could not choose the dark theme"
fi
sleep 1
shot 03-home-dark
if to_library && ui tap id:mode-n_queens --scroll 10 --timeout 60 && ui tap id:play-career --scroll 2 --timeout 20 && open_board n_queens-dark; then
  # Rotating recreates the activity; the game in progress has to survive it.
  rotate 1
  if ui wait id:board --timeout 20; then shot n_queens-landscape; else fail "the board is missing after rotating to landscape"; fi
  back
  sleep 1
  shot mode-landscape
  back
  if ui tap id:mode-classic_sudoku --scroll 10 --timeout 60 && ui tap id:play-career --scroll 3 --timeout 20 && open_board classic_sudoku-landscape; then
    back
    back
  else
    fail "could not open Classic Sudoku in landscape"
  fi
  shot library-landscape
  rotate 0
  if ui wait "text:Game library" --timeout 15; then shot library-portrait-again; else fail "the library is gone after rotating back"; fi
  back
else
  fail "could not open N-Queens in dark mode"
  rotate 0
fi
if ui tap "text:Settings" --timeout 15 && ui tap "text:System" --scroll 2 --timeout 15; then back; else fail "settings: could not switch back to the system theme"; fi

# System-wide dark mode: with the theme on "System" the app follows it (this shell command has no
# effect on some Android 10 emulator images, so this is a screenshot only).
adb shell cmd uimode night yes
sleep 3
shot 04-home-system-dark
adb shell cmd uimode night no
sleep 2
if ! alive; then fail "the app is not running at the end"; fi

# ---- Resources ----
log "== resources"
adb shell dumpsys meminfo "$PKG" | tr -d '\r' | grep -E "TOTAL PSS|TOTAL RSS|^ *TOTAL " | head -3 | sed 's/^ */  /' | tee -a "$SUMMARY"
adb shell dumpsys gfxinfo "$PKG" | tr -d '\r' | grep -E "Total frames rendered|Janky frames|th percentile" | head -6 | sed 's/^ */  /' | tee -a "$SUMMARY"

# ---- Crashes, ANRs and timings ----
sleep 1
kill "$LOGCAT_PID" 2> /dev/null
adb logcat -d -b crash > "$OUT/crash.txt" 2>&1 || true
if grep -q "$PKG" "$OUT/crash.txt"; then fail "the crash log mentions $PKG"; fi
if grep -q "ANR in $PKG" "$OUT/logcat.txt"; then fail "ANR in $PKG"; fi
grep -E " MindGrid *: " "$OUT/logcat.txt" | grep -v " share: " | sed -E 's/.* MindGrid *: //' > "$OUT/timings.txt"
log "== generation timings"
tee -a "$SUMMARY" < "$OUT/timings.txt"
resumed=$(grep -c "source=resumed" "$OUT/timings.txt")
log "resumed loads: $resumed"
log "failures: $FAILS"
[ "$FAILS" -eq 0 ]
