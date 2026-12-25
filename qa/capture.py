"""Capture real Android screen pixels from the exact existing SpendMind APK."""
import subprocess, sys, time, pathlib, re, xml.etree.ElementTree as ET, json

out = pathlib.Path("screenshots")
out.mkdir(exist_ok=True)
pkg = "com.example.spendmind"
activity = pkg + "/.MainActivity"
report = {"test_data": "Fictional emulator-only SMS; no real accounts, SMS or bank access", "captures": [], "messages": []}

def cmd(*args, check=True):
    p = subprocess.run(list(args), stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=False)
    if check and p.returncode:
        raise RuntimeError(f"{args}: {p.stderr.decode(errors='replace')}")
    return p.stdout

def adb(*args, check=True):
    return cmd("adb", *args, check=check)

def shell(*args, check=True):
    return adb("shell", *args, check=check).decode(errors="replace").strip()

def wait(n=1):
    time.sleep(n)

def dump():
    for _ in range(4):
        try:
            shell("uiautomator", "dump", "/sdcard/window.xml")
            xml = adb("exec-out", "cat", "/sdcard/window.xml")
            return ET.fromstring(xml)
        except Exception:
            wait(1)
    raise RuntimeError("Could not read emulator UI")

def tap_text(target, contains=False, desc=False, optional=False):
    root = dump()
    for node in root.iter("node"):
        v = node.get("content-desc" if desc else "text", "")
        if (target.casefold() in v.casefold() if contains else target.casefold() == v.casefold()) and node.get("bounds"):
            bounds = [int(i) for i in re.findall(r"\d+", node.get("bounds"))]
            if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
                shell("input", "tap", str((bounds[0]+bounds[2])//2), str((bounds[1]+bounds[3])//2))
                wait(1)
                return True
    if optional:
        return False
    raise RuntimeError(f"UI label {target!r} not found; visible: "+str([n.get("text") for n in root.iter("node") if n.get("text")]))

def swipe(down=True):
    shell("input", "swipe", "540", "1800" if down else "550", "540", "550" if down else "1800", "420")
    wait(.8)

def seek(target, optional=False, max_scroll=8):
    for i in range(max_scroll+1):
        if tap_text(target, optional=True):
            return True
        if i < max_scroll:
            swipe()
    if not optional:
        raise RuntimeError("Could not find "+target)
    return False

def screenshot(name, expected=None):
    root=dump()
    texts=[n.get("text","") for n in root.iter("node") if n.get("text")]
    if expected and not any(expected in t for t in texts):
        raise RuntimeError(f"{name}: missing expected visible text {expected}: {texts}")
    png = adb("exec-out", "screencap", "-p")
    if not png.startswith(b"\x89PNG\r\n\x1a\n"):
        raise RuntimeError("Invalid screenshot")
    (out / (name+".png")).write_bytes(png)
    report["captures"].append({"filename":name+".png","visible_text":texts})
    print("Captured", name, texts[:6], flush=True)

def close_reviews(capture_first=False):
    for i in range(10):
        texts=[n.get("text","") for n in dump().iter("node")]
        if "Review transaction" in texts or "Transaction details" in texts:
            if capture_first and not (out/"07-review-dialog.png").exists():
                screenshot("07-review-dialog","Review transaction")
            if not tap_text("Later",optional=True):
                back()
        elif "Review SMS" in texts:
            if capture_first and not (out/"17-missing-amount-review.png").exists():
                screenshot("17-missing-amount-review","Review SMS")
            if not tap_text("Cancel",optional=True):
                back()
        elif "History imported" in texts or "Import incomplete" in texts:
            tap_text("Done",optional=True)
        else:
            break
        wait(.5)

def nav(name):
    close_reviews()
    if not tap_text(name, desc=True, optional=True):
        if not tap_text(name+", selected", desc=True, optional=True):
            tap_text(name)
    wait(.8)

def back():
    shell("input", "keyevent", "4")
    wait(.6)

fixtures = [
("5550101","SBI A/c XX1101 credited with Rs.35000 from SALARY via NEFT. Avl Bal Rs.45000"),
("5550101","SBI A/c XX1101 debited Rs.780 to Swiggy via UPI Ref 912345670001. Avl Bal Rs.44220"),
("5550102","IndusInd A/c XX2202 withdrawn Rs.2000 at ATM. Avl Bal Rs.15750"),
("5550103","Axis Bank credit card ending 3303 used for Rs.1299 at Amazon on 25 Dec. Available limit Rs.42000"),
("5550104","Canara Bank A/c XX4404 credited with Rs.4500 from Client via IMPS Ref 912345670004. Avl Bal Rs.19500"),
("5550105","HDFC Bank A/c XX5505 debited Rs.850 at DMart using debit card. Avl Bal Rs.28650"),
("5550106","Bank of Baroda A/c XX6606 debited Rs.480 to Zomato via UPI Ref 912345670006. Avl Bal Rs.9300"),
("5550106","Bank of Baroda A/c XX6606 debited Rs.350 to Cafe Coffee via UPI Ref 912345670007. Avl Bal Rs.8950"),
("5550101","SBI A/c XX1101 debited Rs.3000 for credit card bill payment Ref 912345670008. Avl Bal Rs.41220"),
("5550103","Axis Bank credit card ending 3303 payment of Rs.3000 received Ref 912345670008. Available limit Rs.45000"),
("5550103","Axis Bank credit card ending 3303 statement generated. Payment due INR 2400 on 12 Jan"),
("5550105","HDFC Bank A/c XX5505 debited Rs.1200 via UPI Ref 912345670009. Avl Bal Rs.27450"),
("5550104","Canara Bank A/c XX4404 transaction of Rs.499 via UPI Ref 912345670010. Avl Bal Rs.19001"),
("5550102","IndusInd A/c XX2202 debited Rs.100 via UPI Ref 912345670011. Avl Bal -Rs.500.00"),
("5550101","SBI A/c XX1101 was debited. Contact your bank for details."),
]
def send_sms(sender, body):
    response=adb("emu","sms","send",sender,body).decode(errors="replace")
    if "KO:" in response:
        raise RuntimeError(response)
    report["messages"].append({"fictional_sender":sender,"body":body,"emulator_reply":response.strip()})
    wait(1.5)

try:
    print(adb("install","-g",sys.argv[1]).decode(),flush=True)
    for perm in ["READ_SMS","RECEIVE_SMS","POST_NOTIFICATIONS"]:
        shell("pm","grant",pkg,"android.permission."+perm,check=False)
    shell("wm","size","1080x2400")
    shell("wm","density","420")
    shell("settings","put","system","screen_off_timeout","1800000")
    shell("input","keyevent","82")
    shell("am","start","-W","-n",activity)
    wait(2)
    screenshot("01-empty-overview","Your money.")
    shell("input","keyevent","3")
    for sender,body in fixtures:
        send_sms(sender,body)
    wait(4)
    shell("am","start","-W","-n",activity)
    wait(2)
    close_reviews(capture_first=True)
    # Import from the actual emulator inbox even if live receiver had already ingested alerts.
    if tap_text("Import history",optional=True):
        if tap_text("Import",optional=True):
            for _ in range(15):
                wait(1)
                if tap_text("Done",optional=True):
                    break
    close_reviews(capture_first=True)
    nav("Overview")
    screenshot("02-overview","Recorded income")
    swipe()
    screenshot("03-overview-account-summary")
    nav("Ledger")
    screenshot("04-ledger","Ledger")
    swipe()
    screenshot("05-ledger-transactions")
    nav("Ledger")
    if tap_text("All transactions",optional=True):
        screenshot("06-review-queue")
        # Scroll to first visible review row.
        if seek("Needs review",optional=True,max_scroll=3):
            if any("Review transaction" == n.get("text","") for n in dump().iter("node")):
                screenshot("07-review-dialog","Review transaction")
                close_reviews()
        nav("Ledger")
    nav("Overview")
    if seek("Message trace",optional=True,max_scroll=3):
        screenshot("08-sms-trace","Financial message trace")
        back()
    nav("Accounts")
    screenshot("09-accounts-top","Accounts")
    for i in range(1,5):
        swipe()
        screenshot(f"10-accounts-scroll-{i}")
    nav("Accounts")
    if tap_text("Add account or credit card",optional=True):
        screenshot("11-add-account","New account")
        back()
    nav("Insights")
    screenshot("12-insights","Insights")
    for i in range(1,5):
        swipe()
        screenshot(f"13-insights-scroll-{i}")
        if any("SPENDMIND / MONEY ROAST" in t for t in report["captures"][-1]["visible_text"]):
            report["roast_visible"]=True
    nav("Insights")
    if seek("Manage budgets & goals",optional=True,max_scroll=8):
        screenshot("14-budgets-and-goals","Plan")
        back()
    nav("Ledger")
    if tap_text("Add transaction",optional=True):
        screenshot("15-manual-transaction","Add transaction")
        back()
    # Trigger a new category-unknown transaction while the app is foreground.
    nav("Overview")
    send_sms("5550105","HDFC Bank A/c XX5505 debited Rs.365 to Demo Shop via UPI Ref 912345670012. Avl Bal Rs.27085")
    wait(4)
    if any("Review transaction" in n.get("text","") for n in dump().iter("node")):
        screenshot("16-live-category-prompt","Review transaction")
    else:
        report["live_prompt"]="Not visible after foreground synthetic SMS; check notification/import"
    report["complete"]=True
finally:
    (out/"test-notes.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
    (out/"logcat.txt").write_bytes(adb("logcat","-d","-t","500",check=False))
