import subprocess, pathlib
out=pathlib.Path("ci/results");out.mkdir(parents=True,exist_ok=True)
def adb(*args): return subprocess.check_output(["adb",*args],stderr=subprocess.STDOUT,timeout=240)
try:
    adb("install","-r","app/build/outputs/apk/debug/app-debug.apk")
    adb("install","-r","app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk")
    result=adb("shell","am","instrument","-w","-r","com.droidpilot.test/com.droidpilot.OverlaySmoke").decode(errors="replace")
    print(result,flush=True)
    (out/"instrumentation.txt").write_text(result)
    assert "FLOW_PASS" in result and "VOICE_PASS" in result and "SMOKE_PASS" in result and "INSTRUMENTATION_CODE: -1" in result, "Overlay smoke failed"
finally:
    try: (out/"logcat.txt").write_bytes(adb("logcat","-d","-t","2000"))
    except Exception: pass
    try: (out/"screen.png").write_bytes(adb("exec-out","screencap","-p"))
    except Exception: pass
