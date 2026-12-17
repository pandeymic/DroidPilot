import subprocess, time, re, pathlib, xml.etree.ElementTree as ET
out=pathlib.Path("ci/results"); out.mkdir(parents=True,exist_ok=True)
def adb(*args):
    return subprocess.check_output(["adb",*args],stderr=subprocess.STDOUT,timeout=40).decode(errors="replace")
def shell(*args): return adb("shell",*args)
def dump():
    shell("uiautomator","dump","/sdcard/pilot-test.xml")
    xml=adb("shell","cat","/sdcard/pilot-test.xml")
    (out/"last-ui.xml").write_text(xml)
    return ET.fromstring(xml[xml.index("<?xml"):])
def find(pred, timeout=35):
    until=time.monotonic()+timeout
    while time.monotonic()<until:
        try:
            for n in dump().iter("node"):
                if pred(n): return n
        except (subprocess.SubprocessError,ET.ParseError,ValueError): pass
        time.sleep(1)
    raise AssertionError("Expected UI node not found; last UI: "+(out/"last-ui.xml").read_text()[:8000] if (out/"last-ui.xml").exists() else "No UI dump")
def tap(n):
    a=list(map(int,re.findall(r"\d+",n.attrib["bounds"])))
    shell("input","tap",str((a[0]+a[2])//2),str((a[1]+a[3])//2))
def label(t): return lambda n:n.get("text","").strip().casefold()==t.strip().casefold()
try:
    adb("install","-r","app/build/outputs/apk/debug/app-debug.apk")
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm","dismiss-keyguard")
    shell("am","force-stop","com.google.android.apps.nexuslauncher")
    shell("am","start","-W","-n","com.droidpilot/.MainActivity")
    find(label("Open Accessibility settings"))
    print("PASS: app starts",flush=True)
    # Test-only emulator setup; the distributed APK requires manual consent.
    shell("settings","put","secure","enabled_accessibility_services","com.droidpilot/com.droidpilot.PilotService")
    shell("settings","put","secure","accessibility_enabled","1")
    # Use a deterministic foreground app instead of the unstable Pixel Launcher.
    shell("am","start","-W","-a","android.settings.DEVICE_INFO_SETTINGS")
    # Locate only the named overlay window, never a launcher or app window.
    def overlay_frame(title):
        until=time.monotonic()+40
        while time.monotonic()<until:
            windows=shell("dumpsys","window","windows")
            (out/"windows.txt").write_text(windows)
            blocks=re.split(r"(?=\n\s*Window #\d+ Window\{)",windows)
            for block in blocks:
                header=block.splitlines()
                header=next((line for line in header if re.match(r"\s*Window #\d+ Window\{",line)), "")
                if title not in header or "ACCESSIBILITY_OVERLAY" not in block: continue
                m=re.search(r"\b(?:mFrame|frame)=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",block)
                if m:
                    x1,y1,x2,y2=map(int,m.groups())
                    if x2>x1 and y2>y1: return x1,y1,x2,y2
            time.sleep(1)
        raise AssertionError("Named overlay frame unavailable: "+title)
    x1,y1,x2,y2=overlay_frame("DroidPilotBubble")
    shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
    overlay_frame("DroidPilotPanel")
    print("PASS: floating Pilot panel actually opened",flush=True)
    tap(find(lambda n:n.get("class")=="android.widget.EditText" and n.get("content-desc")=="DroidPilot command input"))
    shell("input","text","Open%sSettings")
    # Keep focus in the panel; Back can route to the underlying app.
    find(lambda n:n.get("package")=="com.droidpilot" and n.get("content-desc")=="DroidPilot command input" and n.get("text")=="Open Settings")
    tap(find(lambda n:n.get("package")=="com.droidpilot" and label("Fast local plan")(n)))
    find(lambda n:"Proposed: open settings" in n.get("text",""))
    print("PASS: screen-independent local planning",flush=True)
    tap(find(lambda n:n.get("package")=="com.droidpilot" and label("Approve one action")(n) and n.get("enabled")=="true"))
    until=time.monotonic()+30
    while time.monotonic()<until:
        state=shell("dumpsys","activity","activities")
        if any("com.android.settings/" in line and ("Settings " in line or "Settings}" in line or "Settings t" in line) for line in state.splitlines() if "mResumedActivity" in line or "topResumedActivity" in line):
            break
        time.sleep(1)
    else: raise AssertionError("Main Settings did not become foreground activity")
    print("PASS: approved action opened main Settings",flush=True)
finally:
    try: (out/"logcat.txt").write_text(adb("logcat","-d","-t","2000"))
    except Exception: pass
    try: (out/"screen.png").write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=20))
    except Exception: pass
