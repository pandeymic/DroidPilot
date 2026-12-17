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
    shell("am","start","-W","-n","com.droidpilot/.MainActivity")
    find(label("Open Accessibility settings"))
    print("PASS: app starts",flush=True)
    # Test-only emulator setup; the distributed APK requires manual consent.
    shell("settings","put","secure","enabled_accessibility_services","com.droidpilot/com.droidpilot.PilotService")
    shell("settings","put","secure","accessibility_enabled","1")
    shell("input","keyevent","KEYCODE_HOME")
    # UIAutomator dumps only the active window; the non-focusable bubble is a separate overlay.
    until=time.monotonic()+30
    while time.monotonic()<until:
        state=shell("dumpsys","accessibility")
        if "com.droidpilot/.PilotService" in state or "com.droidpilot/com.droidpilot.PilotService" in state:
            windows=shell("dumpsys","window","windows")
            if "com.droidpilot" in windows and "ACCESSIBILITY_OVERLAY" in windows: break
        time.sleep(1)
    else: raise AssertionError("Pilot overlay not registered")
    (out/"windows.txt").write_text(windows)
    # Bubble anchored top-right, with a 80px offset below the usable top edge.
    # Read its actual window frame rather than tapping the launcher blindly.
    blocks=re.split(r"(?=\n\s*Window #\d+ Window\{)",windows)
    candidates=[b for b in blocks if "com.droidpilot" in b and "ACCESSIBILITY_OVERLAY" in b]
    frames=[]
    for b in candidates:
        m=re.search(r"\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",b,re.I) or re.search(r"\bmFrame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",b)
        if m: frames.append(tuple(map(int,m.groups())))
    if not frames: raise AssertionError("Could not resolve overlay frame")
    x1,y1,x2,y2=frames[0]
    shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
    print("PASS: Pilot overlay registered and tapped",flush=True)
    tap(find(lambda n:n.get("class")=="android.widget.EditText" and n.get("package")=="com.droidpilot"))
    shell("input","text","Open%sSettings")
    shell("input","keyevent","KEYCODE_BACK")
    tap(find(label("Fast local plan")))
    find(lambda n:"Proposed: open settings" in n.get("text",""))
    print("PASS: screen-independent local planning",flush=True)
    tap(find(lambda n:label("Approve one action")(n) and n.get("enabled")=="true"))
    until=time.monotonic()+30
    while time.monotonic()<until:
        state=shell("dumpsys","activity","activities")
        if any("com.android.settings/" in line for line in state.splitlines() if "mResumedActivity" in line or "topResumedActivity" in line):
            break
        time.sleep(1)
    else: raise AssertionError("Settings did not become foreground activity")
    print("PASS: approved action opened Settings",flush=True)
finally:
    try: (out/"logcat.txt").write_text(adb("logcat","-d","-t","2000"))
    except Exception: pass
    try: (out/"screen.png").write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=20))
    except Exception: pass
