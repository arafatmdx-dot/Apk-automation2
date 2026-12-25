"""Drives the real app on an emulator. A small local site shows which login each tab sends."""
import http.server, os, re, subprocess, sys, threading, time, urllib.parse
import xml.etree.ElementTree as ET
OLD, NEW, OUT = sys.argv[1:4]
PKG = 'com.arafat.multimuse'
os.makedirs(OUT, exist_ok=True)
hits, typed, results = [], [], []

class Site(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        q = urllib.parse.parse_qs(u.query)
        self.send_response(200)
        if u.path == '/typed': typed.append(q.get('v', [''])[0])
        elif u.path == '/set':
            hits.append((q['u'][0], self.headers.get('Cookie') or ''))
            self.send_header('Set-Cookie', f"user={q['u'][0]}; Max-Age=9999999; Path=/")
        self.send_header('Content-Type', 'text/html; charset=utf-8')
        self.end_headers()
        self.wfile.write(f"""<title>Site {q.get('u',[''])[0]}</title><meta name=viewport content="width=device-width">
<h1>Login: {q.get('u',[''])[0]}</h1><textarea rows=8 style="width:95%;font-size:20px"
oninput="fetch('/typed?v='+encodeURIComponent(this.value))"></textarea>""".encode())
threading.Thread(target=http.server.ThreadingHTTPServer(('0.0.0.0', 8000), Site).serve_forever, daemon=True).start()

def adb(*a, **k): return subprocess.run(['adb', *a], capture_output=True, timeout=180, **k).stdout
def sh(c): return adb('shell', c).decode(errors='replace')
def shot(n): time.sleep(1.5); open(f'{OUT}/{n}.png', 'wb').write(adb('exec-out', 'screencap', '-p'))
def nodes():
    for _ in range(6):
        sh('rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml')
        x = adb('exec-out', 'cat', '/sdcard/u.xml').decode(errors='replace')
        if '<hierarchy' in x: return list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        time.sleep(1)
    return []
def find(want, tries=8):
    for _ in range(tries):
        for n in nodes():
            if (n.get('package') == PKG or 'permissioncontroller' in n.get('package')) and (want in n.get('text') or want in n.get('content-desc')): return n
        time.sleep(1)
def tap(want, long=False):
    n = find(want)
    if n is None: shot('missing'); raise Exception('not on screen: ' + want)
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); x, y = (a[0]+a[2])//2, (a[1]+a[3])//2
    sh(f'input swipe {x} {y} {x} {y} 900' if long else f'input tap {x} {y}'); time.sleep(1.5)
def go(url):
    n = [n for n in nodes() if n.get('class') == 'android.widget.EditText' and int(re.findall(r'\d+', n.get('bounds'))[1]) < 400][0]
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(1.5)
    sh(f"input text '{url}'"); sh('input keyevent 66'); time.sleep(5)
def check(name, ok, note=''): results.append(ok); print(('PASS ' if ok else 'FAIL ') + name, note, flush=True)
def launch(): sh(f'am start -n {PKG}/.MainActivity'); time.sleep(4)
S = 'http://10.0.2.2:8000/set?u='

try:
    print(sh('dumpsys webviewupdate | grep -i "current webview"'))
    adb('install', OLD); launch()
    tap('নতুন ট্যাব'); time.sleep(4); go(S + 'alice')
    check('old version opened the site', bool(hits) and hits[-1] == ('alice', ''), hits)
    sh('input keyevent 3'); time.sleep(3)
    print(adb('install', '-r', NEW).decode()); sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS'); launch(); shot('1_list_after_update')
    hits.clear(); tap('Site alice'); time.sleep(5)
    check('login survives the update', bool(hits) and 'user=alice' in hits[-1][1], hits)
    hits.clear(); tap('নতুন ট্যাব'); time.sleep(4); go(S + 'bob')
    check('second tab does not see the first login', bool(hits) and hits[-1] == ('bob', ''), hits)
    shot('2_browser')
    hits.clear(); tap('ট্যাব Site alice'); time.sleep(3)
    check('switching back is instant, no reload', find('Login: alice') is not None and not hits, hits)
    tap('Split screen'); tap('Site bob'); time.sleep(2); shot('3_split')
    check('split shows both', find('Login: alice') is not None and find('Login: bob') is not None)
    tap('Split screen')
    tap('Prompt বসান'); shot('4_prompts'); tap('Facebook caption'); time.sleep(3)
    check('prompt lands in the page', any('Facebook caption' in t for t in typed), typed[-1:]); shot('5_prompt_in_page')
    sh('input keyevent 111'); time.sleep(1)
    tap('ট্যাবের তালিকা'); time.sleep(2); shot('6_list')
    check('list shows both tabs', find('Site alice') is not None and find('Site bob') is not None)
    hits.clear(); tap('Site bob'); check('list keeps tabs running', not hits, hits); tap('ট্যাবের তালিকা')
    tap('Site alice মেনু'); tap('নাম ও group'); shot('7_edit'); tap('Group ছাড়া'); tap('কাজ'); tap('সেভ')
    tap('Site bob মেনু'); tap('Reminder দিন'); tap('১০ মিনিট'); time.sleep(1)
    check('reminder is set', find('⏰') is not None and PKG in sh('dumpsys alarm'))
    shot('8_group_reminder')
    sh(f'am force-stop {PKG}'); launch(); hits.clear(); tap('Site bob'); time.sleep(5)
    check('login survives closing the app', bool(hits) and 'user=bob' in hits[-1][1], hits)
    tap('ট্যাবের তালিকা'); tap('সেটিংস'); tap('Theme'); tap('Dark'); time.sleep(2); shot('9_dark')
    tap('Site alice মেনু'); tap('মুছে ফেলুন'); tap('মুছুন'); time.sleep(2)
    check('delete removes only that tab', find('Site alice', 2) is None and find('Site bob') is not None)
    hits.clear(); tap('Site bob'); time.sleep(3); check('other tab still opens', find('Login: bob') is not None)
    tap('ট্যাবের তালিকা'); tap('＋ Muse'); shot('10_new_muse'); tap('বাতিল')
    adb('root'); time.sleep(4); adb('wait-for-device')
    sh('settings put global auto_time 0'); sh(f'date @{int(time.time()) + 1500}')
    for _ in range(20):
        time.sleep(4); fired = PKG in sh('dumpsys notification --noredact | grep NotificationRecord')
        if fired: break
    check('reminder notification arrives', fired); sh('cmd statusbar expand-notifications'); shot('11_reminder')
except Exception as e:
    check('script finished', False, repr(e)); shot('error')
crash = adb('logcat', '-b', 'crash', '-d').decode(errors='replace')
check('no crash', PKG not in crash, crash[-3000:] if PKG in crash else '')
print(f'{sum(results)}/{len(results)} passed')
