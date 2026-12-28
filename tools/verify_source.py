"""Check project invariants. The Gradle suite tests behavior separately."""
from pathlib import Path
import re, xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[1]
main = root / "app/src/main"
res = main / "res"
for path in main.rglob("*.xml"):
    ET.parse(path)
def strings(folder):
    doc = ET.parse(res / folder / "strings.xml")
    result = {e.get("name"): sorted(re.findall(r"%\d+\$[ds]",e.text or "")) for e in doc.getroot()}
    assert len(result)==len(doc.getroot())
    return result
keys=strings("values")
assert keys == strings("values-fa"), "Missing translation or incompatible placeholder"
code="\n".join(f.read_text() for f in main.rglob("*.kt"))
assert set(re.findall(r"R\.string\.(\w+)",code)) <= keys.keys()
manifest=(main/"AndroidManifest.xml").read_text()
assert 'android.permission.INTERNET' not in manifest
assert 'android:allowBackup="false"' in manifest and 'android.permission.BIND_DEVICE_ADMIN' in manifest
assert 'android:usesCleartextTraffic="false"' in manifest
assert "wipeData" not in (main/"java/ir/raha/fastreset/RahaAdminReceiver.kt").read_text()
assert not re.search(r'putBoolean\("one_tap_enabled"',code)
assert len(re.findall(r'\.wipe(?:Device|Data)\(',code))==2
assert re.fullmatch('[a-f0-9]{64}',(root/'signing-cert.sha256').read_text().strip())
assert not any(p.suffix.lower() in {'.p12','.jks','.keystore','.key','.pfx'} for p in main.rglob('*'))
print(f"OK: {len(keys)} localized strings and XML, permissions and signing pin")
# Separate receiver scopes and a strictly user-invoked hardware button alternative.
assert [e.tag for e in ET.parse(res/'xml/lock_admin.xml').find('uses-policies')] == ['force-lock']
assert [e.tag for e in ET.parse(res/'xml/device_admin.xml').find('uses-policies')] == ['wipe-data']
android = '{http://schemas.android.com/apk/res/android}'
service = ET.parse(res/'xml/power_service.xml').getroot()
assert service.get(android+'canRetrieveWindowContent') == 'false'
assert service.get(android+'canPerformGestures','false') == 'false'
assert service.get(android+'accessibilityEventTypes') is None
assert 'BIND_ACCESSIBILITY_SERVICE' in manifest and 'GET_ACCOUNTS' not in manifest
assert 'dispatchGesture' not in code and 'rootInActiveWindow' not in code
assert 'GLOBAL_ACTION_POWER_DIALOG' in code and code.count('performGlobalAction(')==1
assert 'removeAccount(' not in code
assert 'wipe' not in (main/'java/ir/raha/fastreset/DeviceTools.kt').read_text().replace('wipe-data','')
print('OK: lock and wipe separated, menu service has no content or gesture capabilities')
