#!/usr/bin/env python3
"""End-to-end check of the release APK on an emulator that has a real work profile.

Needs a booted, rootable emulator on adb. Usage: check.py <apk> <output dir>
"""

import os
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET

PACKAGE = "io.github.vyachean.workprofiletoggle"
PREFS = f"/data/data/{PACKAGE}/shared_prefs/work_profile_toggle.xml"
QUIET_MODE_FLAG = 0x80

apk, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
results = []


def adb(*args, check=True, timeout=120):
    done = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    if check and done.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {done.stdout}{done.stderr}")
    return done.stdout


def shell(command, **kwargs):
    return adb("shell", command, **kwargs)


def wait_for(what, predicate, timeout=60, step=2):
    deadline = time.time() + timeout
    while True:
        value = predicate()
        # A UI node without children is falsy, so test for "found" explicitly.
        if value is not None and value is not False:
            return value
        if time.time() > deadline:
            raise AssertionError(f"Timed out after {timeout}s waiting for {what}")
        time.sleep(step)


def screenshot(name):
    with open(os.path.join(out, f"{name}.png"), "wb") as file:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=file, timeout=60)


def nodes():
    shell("uiautomator dump /sdcard/ui.xml", check=False)
    xml = shell("cat /sdcard/ui.xml", check=False)
    if not xml.startswith("<?xml"):
        return []
    return list(ET.fromstring(xml.encode()).iter("node"))


def find(text):
    for node in nodes():
        if node.get("text") == text:
            return node
    return None


def tap(text, timeout=30):
    node = wait_for(f"'{text}' on screen", lambda: find(text), timeout)
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")


def tap_described(description, timeout=30):
    node = wait_for(
        f"'{description}' on screen",
        lambda: next((n for n in nodes() if n.get("content-desc") == description), None),
        timeout,
    )
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")


def open_app():
    shell(f"am start -W -n {PACKAGE}/.MainActivity")


def work_user():
    for line in shell("pm list users").splitlines():
        match = re.search(r"UserInfo\{(\d+):work:([0-9a-f]+)\}", line)
        if match:
            return int(match.group(1)), int(match.group(2), 16)
    raise AssertionError("The work profile is gone")


def paused():
    return bool(work_user()[1] & QUIET_MODE_FLAG)


def wait_paused(expected, timeout=60):
    wait_for(f"work profile paused={expected}", lambda: paused() == expected, timeout)


def unlock():
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard", check=False)


def wait_boot():
    adb("wait-for-device", timeout=300)
    wait_for(
        "boot",
        lambda: shell("getprop sys.boot_completed", check=False).strip() == "1",
        timeout=300,
    )
    time.sleep(10)
    unlock()


def device_time(minutes_ahead):
    return shell(f"date -d @$(($(date +%s) + {minutes_ahead * 60})) +%H:%M").strip()


def set_schedule(resume_at, pause_at, enabled=True):
    """Writes the schedule straight to storage, then opens the app so that it plans the alarm.

    Without times it only removes the saved schedule, as on a new install.
    """
    shell(f"am force-stop {PACKAGE}")
    # Android drops a force-stopped app's alarms a moment later, on a busy emulator several
    # seconds later. Opening the app before that would lose the alarm it has just registered.
    wait_for("the old alarm to be dropped", lambda: not alarm_registered())
    time.sleep(10)
    xml = shell(f"cat {PREFS}")
    root = ET.fromstring(xml.encode())
    for element in list(root):
        if element.get("name", "").startswith("schedule_"):
            root.remove(element)
    if resume_at is not None:
        ET.SubElement(root, "boolean", name="schedule_enabled", value=str(enabled).lower())
        for name, value in (("schedule_resume_at", resume_at), ("schedule_pause_at", pause_at)):
            ET.SubElement(root, "string", name=name).text = value
        days = ET.SubElement(root, "set", name="schedule_active_days")
        for day in ("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"):
            ET.SubElement(days, "string").text = day
    local = os.path.join(out, "prefs.xml")
    ET.ElementTree(root).write(local, encoding="utf-8", xml_declaration=True)
    adb("push", local, "/data/local/tmp/prefs.xml")
    # Writing into the existing file keeps its owner and SELinux label.
    shell(f"cat /data/local/tmp/prefs.xml > {PREFS}")
    open_app()


def alarm_registered():
    # A pending alarm, not the package name in the statistics or history sections.
    return re.search(rf"Alarm\{{[^}}]* {re.escape(PACKAGE)}\}}", shell("dumpsys alarm")) is not None


def dump_state():
    """Prints what explains a failure; run artifacts are not always at hand."""
    for command in (
        f"cat {PREFS}",
        f"appops get {PACKAGE} SCHEDULE_EXACT_ALARM",
        f"dumpsys alarm | grep -B2 -A4 {PACKAGE} | head -40",
        f"ls -la /data/data/{PACKAGE}/shared_prefs",
        f"dumpsys package {PACKAGE} | grep -E 'stopped=' ",
        "date",
        f"dumpsys alarm | grep -iE -A8 'removal history' | head -60",
        "logcat -d | grep -E 'workprofiletoggle|AndroidRuntime|AlarmManager|FATAL|system_server' "
        "| grep -vE 'nativeloader|WindowManager|InputManager|Graphics|WindowOnBack' | tail -80",
    ):
        print(f"$ {command}\n{shell(command, check=False)}", flush=True)


def scenario(name, body):
    print(f"--- {name}", flush=True)
    try:
        note = body()
        results.append((name, "passed", note or ""))
    except Exception as error:  # report every scenario, not only the first failure
        traceback.print_exc()
        dump_state()
        results.append((name, "FAILED", str(error).splitlines()[0]))
    screenshot(re.sub(r"\W+", "-", name.lower()))


def setup():
    created = shell("pm create-user --profileOf 0 --managed work")
    user = int(re.search(r"id (\d+)", created).group(1))
    shell(f"am start-user -w {user}")
    adb("install", apk, timeout=300)
    # The alarm service reads the per-uid mode, so a per-package grant is not enough.
    # Android 11 has no such permission, so the command is allowed to fail there.
    shell(f"appops set --uid {PACKAGE} SCHEDULE_EXACT_ALARM allow", check=False)
    unlock()


def permission():
    open_app()
    wait_for("the setup screen", lambda: find("Setup required"))
    screenshot("setup-screen")
    # Android 10 and older open the computer section by themselves.
    if find("Check again") is None:
        tap("Or from a computer")
        # The button opens at the edge of the screen, where a tap can miss it.
        shell("input swipe 500 1700 500 500 300")
        time.sleep(2)
    shell(f"pm grant {PACKAGE} android.permission.MODIFY_QUIET_MODE")
    print("Check again at", wait_for("'Check again' on screen", lambda: find("Check again")).get("bounds"))
    tap("Check again")
    wait_for("the Pause button", lambda: find("Pause"))


def manual():
    open_app()
    tap("Pause")
    wait_paused(True)
    wait_for("the Resume button", lambda: find("Resume"))
    screenshot("paused-screen")
    tap("Resume")
    wait_paused(False)


def scheduled_pause():
    set_schedule(resume_at=device_time(-60), pause_at=device_time(2))
    wait_for("a registered alarm", alarm_registered)
    shell("input keyevent KEYCODE_HOME")
    assert not paused(), "paused before the boundary"
    wait_paused(True, timeout=200)


def scheduled_resume():
    set_schedule(resume_at=device_time(2), pause_at=device_time(60))
    wait_paused(True)
    shell("input keyevent KEYCODE_HOME")
    wait_paused(False, timeout=200)


def work_hours_apply_at_once():
    # Turning the schedule on asks for this permission on Android 13 and newer.
    shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS", check=False)
    for hours, expected in (((60, 120), True), ((-60, 60), False)):
        set_schedule(device_time(hours[0]), device_time(hours[1]), enabled=False)
        assert paused() != expected, "changed before the schedule was turned on"
        tap_described("Run schedule")
        wait_paused(expected)
    screenshot("work-hours")


def default_hours():
    """A new install: the switch works before any time is picked."""
    shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS", check=False)
    set_schedule(None, None)
    tap_described("Run schedule")
    wait_for("the default hours to be planned", alarm_registered)
    screenshot("default-hours")
    tap("Start")
    wait_for("the time picker", lambda: find("OK"))
    screenshot("time-picker")
    tap("OK")
    tap("Warn before the end")
    wait_for("the warning choices", lambda: find("Cancel"))
    screenshot("warning-choices")
    tap("Cancel")


def shortcut_picker():
    shell(f"am start -W -a android.intent.action.CREATE_SHORTCUT -n {PACKAGE}/.LegacyShortcutPickerActivity")
    wait_for("the picker", lambda: find("Choose shortcut action"))
    screenshot("shortcut-picker")
    shell("input keyevent KEYCODE_BACK")


def restart():
    # `svc power reboot` shuts Android down the way a person's restart does, so settings that
    # are saved lazily (app ops among them) survive. `adb reboot` skips that step.
    before = shell("cat /proc/sys/kernel/random/boot_id").strip()
    shell("svc power reboot", check=False)
    time.sleep(20)
    wait_boot()
    adb("root")
    adb("wait-for-device")
    assert shell("cat /proc/sys/kernel/random/boot_id").strip() != before, "the device did not restart"


def reboot():
    set_schedule(resume_at=device_time(-60), pause_at=device_time(6))
    wait_for("a registered alarm", alarm_registered)
    wait_paused(False)
    shell("input keyevent KEYCODE_HOME")
    restart()
    # The app is not opened here: the boot receiver has to register the alarm.
    wait_for("an alarm after reboot", alarm_registered, timeout=120)
    assert not paused(), "paused before the boundary"
    wait_paused(True, timeout=480)


def missed_boundary():
    # The previous scenario left the profile paused. A person resumes it by hand: writing a
    # schedule into storage does not change the state until its next boundary.
    open_app()
    tap("Resume")
    wait_paused(False)
    pause_at = device_time(2)
    set_schedule(resume_at=device_time(-60), pause_at=pause_at)
    wait_for("a registered alarm", alarm_registered)
    wait_paused(False)
    shell("input keyevent KEYCODE_HOME")
    assert not paused(), "paused before the restart"
    restart()
    wait_paused(True, timeout=180)
    # Whether the pause was due while the device was down depends on how fast it restarted.
    booted = int(shell("grep btime /proc/stat").split()[1])
    due = int(shell(f"date -d {pause_at} +%s"))
    return "caught up after start" if due < booted else "alarm fired after start"


def bounds_of(node):
    return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))


def launcher_shortcut(label):
    """Long-presses the app icon and taps a shortcut, the way Android starts it for a person."""
    shell("input keyevent KEYCODE_HOME")
    time.sleep(3)
    width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])

    def app_icon():
        shown = {n.get("text"): n for n in nodes()}
        if "Work Profile Toggle" in shown:
            return shown["Work Profile Toggle"]
        if "Next" in shown or "Got it" in shown:
            # The first time there is a work profile, Android 11's launcher explains its tabs in
            # a popup that hides the list; its button is not always on screen.
            shell("input keyevent KEYCODE_BACK")
        else:
            shell(f"input swipe {width // 2} {height * 4 // 5} {width // 2} {height // 5} 300")
        return None

    icon = wait_for("the app icon in the launcher", app_icon)
    left, top, right, bottom = bounds_of(icon)
    x, y = (left + right) // 2, (top + bottom) // 2
    shell(f"input swipe {x} {y} {x} {y} 1500")
    short = label.split()[0]
    # A node without children is falsy, so `find(label) or find(short)` would drop a match.
    item = wait_for(
        f"the '{label}' shortcut",
        lambda: next((n for n in nodes() if n.get("text") in (label, short)), None),
    )
    screenshot(f"shortcuts-{short.lower()}")
    left, top, right, bottom = bounds_of(item)
    shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")


def shortcuts():
    # No schedule: it must not switch the profile while this runs.
    set_schedule(device_time(60), device_time(120), enabled=False)
    if paused():
        tap("Resume")
        wait_paused(False)
    launcher_shortcut("Pause work profile")
    wait_paused(True)
    launcher_shortcut("Resume work profile")
    wait_paused(False)


def repeated_pause():
    # A failed repeat must not make the following ones fail too.
    if paused():
        open_app()
        tap("Resume")
        wait_paused(False)
    scheduled_pause()


adb("root")
adb("wait-for-device")
adb("logcat", "-G", "16M")
scenario("Setup", setup)
scenario("Permission", permission)
scenario("Manual pause and resume", manual)
scenario("Scheduled pause", scheduled_pause)
scenario("Scheduled resume", scheduled_resume)
scenario("Work hours apply at once", work_hours_apply_at_once)
scenario("Default hours and pickers", default_hours)
scenario("Shortcut picker", shortcut_picker)
scenario("Launcher shortcuts", shortcuts)
scenario("Schedule after reboot", reboot)
scenario("Pause due around a restart", missed_boundary)
for attempt in range(int(os.environ.get("PAUSE_REPEATS", "0"))):
    scenario(f"Scheduled pause, repeat {attempt + 1}", repeated_pause)

for shot in ("default-hours", "time-picker", "warning-choices", "shortcut-picker"):
    path = os.path.join(out, f"{shot}.png")
    if os.path.exists(path):
        small = os.path.join(out, f"{shot}.jpg")
        subprocess.run(["convert", path, "-resize", "360x", "-quality", "60", small])
        with open(small, "rb") as file:
            print(f"SHOT {shot} {__import__('base64').b64encode(file.read()).decode()}", flush=True)

with open(os.path.join(out, "logcat.txt"), "w") as file:
    file.write(adb("logcat", "-d", check=False))

table = "| Scenario | Result | Detail |\n|---|---|---|\n" + "".join(
    f"| {name} | {result} | {detail} |\n" for name, result, detail in results
)
print(table)
with open(os.environ.get("GITHUB_STEP_SUMMARY", os.path.join(out, "summary.md")), "a") as file:
    file.write(table)
sys.exit(any(result != "passed" for _, result, _ in results))
