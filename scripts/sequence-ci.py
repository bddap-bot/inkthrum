"""Run one short walk on an isolated GitHub Actions Android 11 emulator."""
import os
from pathlib import Path
import subprocess as sp

if os.environ.get("GITHUB_ACTIONS") != "true":
    raise SystemExit("Use the manual instructions for a local disposable emulator")

sdk = Path(os.environ["ANDROID_HOME"])
avds = Path(os.environ["RUNNER_TEMP"]) / "avd"
avds.mkdir(exist_ok=True)
os.environ["ANDROID_AVD_HOME"] = str(avds)
image = "system-images;android-30;default;x86_64"
sp.run(["sdkmanager", "emulator", image], check=True)
sp.run(["avdmanager", "create", "avd", "-n", "walk", "-k", image],
       input="no\n", text=True, check=True)


if not (avds / "walk.ini").is_file():
    # Some command-line tools use the Android user or preferences directory.
    sp.run(["avdmanager", "list", "avd"], check=True)
    os.environ["ANDROID_AVD_HOME"] = str(next(Path.home().rglob("walk.ini")).parent)


def adb(*args):
    return sp.check_output([sdk / "platform-tools/adb", "-s", "emulator-5554", *args],
                           text=True, timeout=90)


with sp.Popen([sdk / "emulator/emulator", "-avd", "walk", "-port", "5554",
               "-no-window", "-no-boot-anim", "-no-snapshot", "-no-audio",
               "-gpu", "swiftshader_indirect", "-feature", "-Vulkan"]) as emulator:
    try:
        adb("wait-for-device")
        adb("shell", 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 1; done')
        adb("shell", "wm size 720x1280; wm density 320; wm dismiss-keyguard")
        for scale in ("window_animation", "transition_animation", "animator_duration"):
            adb("shell", "settings", "put", "global", scale + "_scale", "0")
        for apk in ("inkthrum", "tests"):
            print(adb("install", "--no-incremental", f"build/{apk}.apk"))
        adb("shell", "am start -W -a android.settings.SETTINGS")
        adb("shell", "cmd package set-home-activity dev.inkthrum/.HomeActivity")
        adb("shell", "pm grant dev.inkthrum android.permission.RECORD_AUDIO")
        log = adb("shell", "am instrument -w -e seed 3107 -e actions 50 "
                  "dev.inkthrum.tests/.SequenceTests")
        print(log)
        if "verified=50" not in log or "INSTRUMENTATION_CODE: -1" not in log:
            raise SystemExit("Walk incomplete")
    finally:
        emulator.terminate()
        try:
            emulator.wait(timeout=15)
        except sp.TimeoutExpired:
            emulator.kill()
