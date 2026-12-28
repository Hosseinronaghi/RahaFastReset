"""Exercise only local appearance controls on the disposable, unenrolled AVD."""
import re
import subprocess
import time
from pathlib import Path
from xml.etree import ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *args], timeout=35)

def node(label):
    for _ in range(4):
        time.sleep(1)
        adb('shell','uiautomator','dump','/sdcard/layout.xml')
        xml = adb('exec-out','cat','/sdcard/layout.xml')
        for elem in ET.fromstring(xml).iter('node'):
            if elem.get('package') != 'ir.raha.fastreset':
                continue
            if elem.get('resource-id') == 'ir.raha.fastreset:id/'+label or elem.get('text') == label:
                return elem,xml
    raise RuntimeError('Control not found '+label)

def tap(label):
    assert label in {'options_button','Language','فارسی','ظاهر','تیره'}
    elem,_ = node(label)
    x,y,u,v = map(int,re.findall(r'\d+',elem.get('bounds')))
    assert x < u and y < v
    adb('shell','input','tap',str((x+u)//2),str((y+v)//2))

for title in ('options_button','Language','فارسی','options_button','ظاهر','تیره'):
    tap(title)
_,tree=node('فعال‌سازی ریست')
assert b':id/one_tap' not in tree
Path('view-fa.xml').write_bytes(tree)
Path('screen-fa.png').write_bytes(adb('exec-out','screencap','-p'))
print('Manual Persian selection and dark theme selection completed without enrollment')
