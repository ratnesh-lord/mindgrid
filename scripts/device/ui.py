#!/usr/bin/env python3
"""Small UI Automator helper for the emulator smoke test (scripts/device/smoke.sh).

Selectors:
  id:<tag>        Compose test tag (exposed as resource-id) or a view id
  text:<text>     exact text or content description (also matches merged text that starts with "<text>,")
  prefix:<text>   text or content description starting with <text>
  class:<name>    widget class, e.g. class:android.widget.EditText

Commands:
  tap <selector> [--timeout S] [--scroll N]   find (scrolling up to N swipes each way) and tap
  wait <selector> [--timeout S] [--dismiss <selector>]
                                              wait until visible; taps --dismiss whenever it shows up
  exists <selector>                           exit 0 if visible right now
  swipe <selector> <left|right|up|down>       swipe inside the element's bounds
  keypad <selector> <n> <cell:digit>...        tap each cell of an n x n board, then key digit-<digit>
Exit status 0 on success, 1 when the element was not found in time.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

DUMP_PATH = "/sdcard/mg_ui.xml"


def adb(*args, check=False):
    return subprocess.run(["adb", *args], capture_output=True, text=True, check=check)


def screen_size(nodes=None):
    """Current screen size, rotation included: taken from the hierarchy's bounds when available."""
    boxes = [b for b in (bounds(n) for n in (nodes or [])) if b]
    if boxes:
        return max(b[2] for b in boxes), max(b[3] for b in boxes)
    out = adb("shell", "wm", "size").stdout
    sizes = re.findall(r"(\d+)x(\d+)", out)
    w, h = sizes[-1] if sizes else ("1080", "2400")  # the last line is the override size, if any
    return int(w), int(h)


APP_NAME = "Grid Gym"


def raw_dump():
    for _ in range(3):
        r = adb("shell", "uiautomator", "dump", DUMP_PATH)
        if r.returncode == 0 and "ERROR" not in (r.stdout + r.stderr):
            xml = adb("exec-out", "cat", DUMP_PATH).stdout
            try:
                root = ET.fromstring(xml)
            except ET.ParseError:
                time.sleep(0.5)
                continue
            return [n.attrib for n in root.iter("node")]
        time.sleep(0.7)
    return []


def dump():
    """Returns the visible nodes in document order, or [] when the hierarchy could not be read.

    An "isn't responding" dialog from another app (CI emulators sometimes hang their launcher just
    after boot) is closed first, because it covers the screen. One for this app is left alone so the
    smoke test's ANR check reports it.
    """
    for _ in range(4):
        nodes = raw_dump()
        anr = next((n for n in nodes if "responding" in n.get("text", "") and ("isn't" in n["text"] or "isn\u2019t" in n["text"])), None)
        if anr is None or APP_NAME in anr.get("text", ""):
            return nodes
        close = next((n for n in nodes if n.get("text", "") in ("Close app", "Wait") and bounds(n)), None)
        print(f"[ui] dismissing system dialog: {anr.get('text')}", file=sys.stderr)
        if close is None:
            adb("shell", "input", "keyevent", "KEYCODE_BACK")
        else:
            tap_node(close)
        time.sleep(1.5)
    return raw_dump()


def bounds(node):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    if x2 <= x1 or y2 <= y1:
        return None
    return x1, y1, x2, y2


def matches(node, selector):
    kind, _, value = selector.partition(":")
    rid = node.get("resource-id", "")
    labels = [node.get("text", ""), node.get("content-desc", "")]
    if kind == "id":
        return rid == value or rid.endswith(":id/" + value)
    if kind == "text":
        return any(t == value or t.startswith(value + ",") or t.startswith(value + "\n") for t in labels)
    if kind == "prefix":
        return any(t.startswith(value) for t in labels if t)
    if kind == "class":
        return node.get("class", "") == value
    raise SystemExit(f"unknown selector kind: {selector}")


def find(selector, nodes):
    for n in nodes:
        if matches(n, selector) and bounds(n):
            return n
    return None


def swipe_screen(direction, nodes=None):
    w, h = screen_size(nodes)
    x = w // 2
    if direction == "down":  # reveal content further down the page
        adb("shell", "input", "swipe", str(x), str(int(h * 0.72)), str(x), str(int(h * 0.38)), "350")
    else:
        adb("shell", "input", "swipe", str(x), str(int(h * 0.38)), str(x), str(int(h * 0.72)), "350")
    time.sleep(0.8)


def tap_node(node):
    x1, y1, x2, y2 = bounds(node)
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def cmd_tap(selector, timeout, scroll):
    deadline = time.time() + timeout
    nodes = []
    # Look twice without scrolling (the screen may still be sliding in), then page down up to
    # `scroll` times, then back up; repeat until the deadline.
    plan = [None, None] + ["down"] * scroll + ["up"] * (2 * scroll)
    while True:
        for step, move in enumerate(plan):
            if move:
                swipe_screen(move, nodes)
            elif step == 1:
                time.sleep(0.8)
            nodes = dump()
            node = find(selector, nodes)
            if node:
                w, h = screen_size(nodes)
                _, y1, _, y2 = bounds(node)
                if scroll and (y1 + y2) // 2 > h * 0.86:
                    # Too close to the gesture area at the bottom edge: scroll a little first.
                    adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.6)), str(w // 2), str(int(h * 0.45)), "300")
                    time.sleep(0.8)
                    node = find(selector, dump()) or node
                tap_node(node)
                time.sleep(0.8)
                return 0
            if time.time() > deadline:
                return 1
        time.sleep(0.5)


def cmd_wait(selector, timeout, dismiss):
    deadline = time.time() + timeout
    while time.time() < deadline:
        nodes = dump()
        if find(selector, nodes):
            return 0
        if dismiss:
            node = find(dismiss, nodes)
            if node:
                tap_node(node)
                time.sleep(1.0)
                continue
        time.sleep(0.5)
    return 1


def cmd_swipe(selector, direction):
    node = find(selector, dump())
    if not node:
        return 1
    x1, y1, x2, y2 = bounds(node)
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    dx, dy = (x2 - x1) // 3, (y2 - y1) // 3
    end = {"left": (cx - dx, cy), "right": (cx + dx, cy), "up": (cx, cy - dy), "down": (cx, cy + dy)}[direction]
    adb("shell", "input", "swipe", str(cx), str(cy), str(end[0]), str(end[1]), "150")
    time.sleep(0.6)
    return 0


def cmd_keypad(selector, n, moves):
    """Fills an n x n keypad puzzle: for each CELL:DIGIT, taps the cell inside the board, then digit-DIGIT."""
    nodes = dump()
    board = find(selector, nodes)
    if not board:
        return 1
    x1, y1, x2, y2 = bounds(board)
    cw, ch = (x2 - x1) / n, (y2 - y1) / n
    for move in moves:
        cell, digit = (int(v) for v in move.split(":"))
        key = find(f"id:digit-{digit}", nodes)
        if not key:
            return 1
        adb("shell", "input", "tap", str(int(x1 + (cell % n + 0.5) * cw)), str(int(y1 + (cell // n + 0.5) * ch)))
        time.sleep(0.4)
        tap_node(key)
        time.sleep(0.5)
    return 0


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    command, selector = argv[0], argv[1]
    opts = argv[2:]

    def opt(name, default):
        return opts[opts.index(name) + 1] if name in opts else default

    if command == "tap":
        return cmd_tap(selector, float(opt("--timeout", "20")), int(opt("--scroll", "0")))
    if command == "wait":
        return cmd_wait(selector, float(opt("--timeout", "20")), opt("--dismiss", None))
    if command == "exists":
        return 0 if find(selector, dump()) else 1
    if command == "swipe":
        return cmd_swipe(selector, opts[0])
    if command == "keypad":
        return cmd_keypad(selector, int(opts[0]), opts[1:])
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
