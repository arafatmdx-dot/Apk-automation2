"""Drives the real app on an emulator. A small local site shows which login each tab sends."""
import http.server, os, re, subprocess, sys, threading, time, urllib.parse
import xml.etree.ElementTree as ET
OLD, NEW, OUT = sys.argv[1:4]
PKG = 'com.arafat.multimuse'
os.makedirs(OUT, exist_ok=True)
hits, typed, seen, results = [], [], [], []
message = ['1']  # the newest reply that the pretend Muse shows

class Site(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        q = urllib.parse.parse_qs(u.query)
        self.send_response(200)
        if u.path == '/msg':
            self.send_header('Content-Type', 'text/plain'); self.end_headers(); self.wfile.write(message[0].encode()); return
        if u.path == '/typed': typed.append(q.get('v', [''])[0])
        elif u.path == '/seen': seen.append(q['v'][0])
        elif u.path == '/set':
            hits.append((q['u'][0], self.headers.get('Cookie') or ''))
            self.send_header('Set-Cookie', f"user={q['u'][0]}; Max-Age=9999999; Path=/")
        self.send_header('Content-Type', 'text/html; charset=utf-8')
        self.end_headers()
        self.wfile.write(f"""<title>Site {q.get('u',[''])[0]}</title><meta name=viewport content="width=device-width">
<body style="background:#203040;color:#fff"><script>onload=()=>fetch("/seen?v="+innerWidth+","+navigator.platform)</script>
<h1>Login: {q.get('u',[''])[0]}</h1><textarea rows=3 style="width:95%;font-size:20px"
oninput="fetch('/typed?v='+encodeURIComponent(this.value))"></textarea>
<p>Weekly limit resets Jan 5<br>34% used</p>
<p><a target=_blank href="/ext?u=blank" style="color:#fff;font-size:26px">LINKNEW</a></p>
<p><a href="http://localhost:8001/ext?u=other" style="color:#fff;font-size:26px">LINKSAME</a></p>
<p><button style="font-size:26px" onclick="var u=window.URL.createObjectURL(new Blob(['hello file']));var a=document.createElement('a');a.href=u;a.download='made-in-page.txt';a.click();window.URL.revokeObjectURL(u)">MAKEFILE</button></p>
<div id=r></div><script>setInterval(async()=>{{var i=await(await fetch('/msg')).text();if(!document.querySelector('[data-message-id="'+i+'"]'))r.insertAdjacentHTML('beforeend','<p data-message-role=assistant data-message-id='+i+'>reply</p>')}},1000)</script>""".encode())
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
            if (n.get('package') == PKG or any(p in n.get('package') for p in ('permissioncontroller', 'documentsui'))) and (want in n.get('text') or want in n.get('content-desc')): return n
        time.sleep(1)
def tap(want, long=False):
    n = find(want)
    if n is None: shot('missing'); raise Exception('not on screen: ' + want)
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); x, y = (a[0]+a[2])//2, (a[1]+a[3])//2
    sh(f'input swipe {x} {y} {x} {y} 900' if long else f'input tap {x} {y}'); time.sleep(1.5)
def box(n): return list(map(int, re.findall(r'\d+', n.get('bounds'))))
def fields(): return [n for n in nodes() if n.get('class') == 'android.widget.EditText']
def fill(n, t):
    a = box(n); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(1); sh(f"input text '{t}'"); time.sleep(.5)
def left_of(a, b): return box(find(a))[:2][::-1] < box(find(b))[:2][::-1]
def go(url):
    n = [n for n in nodes() if n.get('class') == 'android.widget.EditText' and int(re.findall(r'\d+', n.get('bounds'))[1]) < 400][0]
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(1.5)
    sh(f"input text '{url}'"); sh('input keyevent 66'); time.sleep(5)
def add(url):
    tap('সেটিংস'); tap('অন্য site'); tap('example.com'); sh(f"input text '{url}'"); tap('খুলুন'); time.sleep(5)
def check(name, ok, note=''): results.append(ok); print(('PASS ' if ok else 'FAIL ') + name, note, flush=True)
def launch(): sh(f'am start -n {PKG}/.MainActivity'); time.sleep(4)
S = 'http://10.0.2.2:8000/set?u='

try:
    print(sh('dumpsys webviewupdate | grep -i "current webview"'))
    adb('reverse', 'tcp:8001', 'tcp:8000')
    adb('install', OLD); launch()
    tap('＋ ট্যাব'); time.sleep(4); go(S + 'alice')
    check('old version opened the site', bool(hits) and hits[-1] == ('alice', ''), hits)
    sh('input keyevent 3'); time.sleep(3)
    print(adb('install', '-r', NEW).decode()); sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS'); launch(); shot('1_list_after_update')
    hits.clear(); seen.clear(); tap('Site alice'); time.sleep(5)
    check('login survives the update', bool(hits) and 'user=alice' in hits[-1][1], hits)
    check('page fits the phone, still seen as a PC', bool(seen) and int(seen[-1].split(',')[0]) < 600 and 'Win32' in seen[-1], seen)
    check('no web address on screen', find('/set?u=', 1) is None); shot('2_account')
    seen.clear(); tap('মেনু'); tap('আরও'); shot('2_menu'); tap('PC-র মাপে'); time.sleep(5)
    check('PC width still available', bool(seen) and seen[-1].startswith('1280'), seen)
    tap('মেনু'); tap('আরও'); tap('ফোনের মাপে'); time.sleep(4); tap('সব account')
    hits.clear(); add(S + 'bob')
    check('second tab does not see the first login', bool(hits) and hits[-1] == ('bob', ''), hits)
    tap('Account বদলান'); shot('2_switcher')
    hits.clear(); tap('Site alice'); time.sleep(3)
    check('switching back is instant, no reload', find('Login: alice') is not None and not hits, hits)
    tap('মেনু'); tap('Split screen'); tap('Site bob'); time.sleep(2); shot('3_split')
    check('split shows both', find('Login: alice') is not None and find('Login: bob') is not None)
    tap('মেনু'); tap('Split screen বন্ধ')
    tap('Prompt বসান'); shot('4_prompts'); tap('Facebook caption'); time.sleep(3)
    check('prompt lands in the page', any('Facebook caption' in t for t in typed), typed[-1:]); shot('5_prompt_in_page')
    sh('input keyevent 111'); time.sleep(1)
    # links beside Muse
    tap('LINKNEW'); time.sleep(4); shot('5_link_tab')
    check('link opens in its own tab', find('Login: blank') is not None and find('ফিরুন') is not None)
    hits.clear(); tap('ফিরুন'); check('one tap goes back to Muse, not reloaded', find('Login: alice') is not None and not hits, hits)
    tap('LINKSAME'); time.sleep(4); shot('5_two_links')
    check('link in the same page gets a tab too', find('Login: other') is not None and find('localhost বন্ধ') is not None)
    sh('input keyevent 4'); time.sleep(2); check('back button closes the link', find('Login: alice') is not None and find('localhost বন্ধ', 1) is None)
    tap('10.0.2.2 বন্ধ'); check('tabs disappear with the last link', find('ফিরুন', 1) is None)
    tap('MAKEFILE'); time.sleep(2); shot('5_file'); time.sleep(3)
    check('file made by the page is saved', 'hello file' in sh('sleep 1; cat /sdcard/Download/made-in-page.txt'), sh('ls /sdcard/Download'))
    # a reply while another account is open
    tap('Account বদলান'); time.sleep(1); tap('Site bob'); time.sleep(13); message[0] = '2'; time.sleep(8)
    tap('সব account'); check('new reply is marked', find('Site alice নতুন উত্তর') is not None); shot('5_new_reply')
    check('weekly limit is shown', find('৬৬% বাকি') is not None)
    tap('Site alice'); time.sleep(1); tap('সব account'); check('mark goes when opened', find('Site alice নতুন উত্তর', 1) is None)
    was = left_of('Site alice', 'Site bob'); a, b = box(find('Site alice')), box(find('Site bob'))
    sh(f'input draganddrop {(a[0]+a[2])//2} {(a[1]+a[3])//2} {(b[0]+b[2])//2} {(b[1]+b[3])//2} 2500'); time.sleep(2)
    check('drag changes the order', was and not left_of('Site alice', 'Site bob'))
    tap('দেখার ধরন'); shot('5_as_list'); tap('দেখার ধরন')
    # one text to both
    typed.clear(); tap('সেটিংস'); tap('অনেক account'); fill(fields()[0], 'forall'); tap('বাছুন'); tap('Site alice'); tap('Site bob'); tap('শুরু করুন')
    time.sleep(6); first = sum('forall' in t for t in typed); shot('5_to_many'); tap('পরেরটা'); time.sleep(6)
    check('text lands in both accounts', first > 0 and sum('forall' in t for t in typed) > first, typed); tap('শেষ')
    tap('সব account'); time.sleep(2); shot('6_list')
    check('list shows both tabs', find('Site alice') is not None and find('Site bob') is not None)
    hits.clear(); tap('Site bob'); check('list keeps tabs running', not hits, hits); tap('সব account')
    tap('Site alice মেনু'); tap('নাম, group'); shot('7_edit'); tap('Group ছাড়া'); tap('কাজ'); tap('সেভ')
    tap('Site bob মেনু'); tap('Reminder দিন'); tap('১০ মিনিট'); time.sleep(1)
    check('reminder is set', find('⏰') is not None and PKG in sh('dumpsys alarm'))
    shot('8_group_reminder')
    sh(f'am force-stop {PKG}'); launch(); hits.clear(); tap('Site bob'); time.sleep(5)
    check('login survives closing the app', bool(hits) and 'user=bob' in hits[-1][1], hits)
    # a lost phone: back up, wipe the app, restore
    tap('সব account'); tap('সেটিংস'); tap('Backup বানান'); f = fields(); fill(f[0], 'secret123'); fill(fields()[1], 'secret123'); shot('8_backup')
    sh('input keyevent 111'); time.sleep(1)
    tap('জায়গা বাছুন'); time.sleep(3); shot('8_backup_place'); tap('SAVE' if find('SAVE', 1) is not None else 'Save'); time.sleep(6)
    check('backup is made', find('backup আছে') is not None); shot('8_backup_done')
    data = adb('exec-out', 'cat', '/sdcard/Download/multimuse-backup.mmb')
    check('backup file is locked', data[:4] == b'MMB1' and b'alice' not in data and b'muse' not in data, len(data))
    sh(f'pm clear {PKG}'); sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS'); launch()
    check('wiped app is empty', find('Site alice', 1) is None)
    def pick():
        tap('সেটিংস'); tap('Backup থেকে'); time.sleep(3); shot('8_restore_pick'); n = [n for n in nodes() if n.get('text').startswith('multimuse-back')][-1]; a = box(n); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(2)
    pick(); fill(fields()[0], 'wrongpass'); tap('খুলুন'); time.sleep(5); check('wrong password restores nothing', find('Site alice', 1) is None)
    pick(); fill(fields()[0], 'secret123'); shot('8_restore_password'); tap('খুলুন'); time.sleep(6); shot('8_restored')
    check('accounts are back', find('Site alice') is not None and find('Site bob') is not None)
    hits.clear(); tap('Site bob'); time.sleep(6)
    check('login came along to the "new phone"', bool(hits) and 'user=bob' in hits[-1][1], hits)
    tap('সব account'); tap('সেটিংস'); tap('Theme'); tap('Dark'); time.sleep(2); shot('9_dark')
    tap('Site alice মেনু'); tap('মুছে ফেলুন'); tap('মুছুন'); time.sleep(2)
    check('delete removes only that tab', find('Site alice', 2) is None and find('Site bob') is not None)
    hits.clear(); tap('Site bob'); time.sleep(3); check('other tab still opens', find('Login: bob') is not None)
    tap('সব account'); tap('নতুন Muse account'); shot('10_new_muse'); tap('সেভ'); time.sleep(12); shot('10_muse_site'); tap('সব account')
    add('http://10.0.2.2:9/'); check('no internet shows our own screen', find('আবার চেষ্টা') is not None); shot('10_offline'); tap('সব account')
    tap('Site bob মেনু'); tap('Home screen-এ'); time.sleep(2); shot('10_pin')
    check('home screen icon is offered', 'pinitem' in sh('dumpsys activity activities').lower() or any('home screen' in (n.get('text') or '').lower() for n in nodes()))
    sh('input keyevent 4')
    adb('root'); time.sleep(4); adb('wait-for-device')
    sh('settings put global auto_time 0'); sh(f'date @{int(time.time()) + 1500}')
    for _ in range(20):
        time.sleep(4); fired = PKG in sh('dumpsys notification --noredact | grep NotificationRecord')
        if fired: break
    check('reminder notification arrives', fired); sh('cmd statusbar expand-notifications'); shot('11_reminder'); sh('cmd statusbar collapse')
    # only for a picture: what the menu looks like with many accounts
    import html, json
    sh(f'am force-stop {PKG}'); P = f'/data/data/{PKG}/shared_prefs/'
    x = adb('exec-out', 'cat', P + 'accounts.xml').decode(); m = re.search(r'(<string name="list">)(.*?)(</string>)', x, re.S); one = json.loads(html.unescape(m[2]))[0]
    many = [dict(one, id=f'00000000-0000-0000-0000-0000000000{i:02d}', name=f'Muse {i:02d}', group='', remind=0, color=0, icon='') for i in range(1, 31)]
    x = x.replace(m[0], m[1] + html.escape(json.dumps(many)) + m[3])
    st = '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>' + ''.join(f'<int name="left_{a["id"]}" value="{(i * 37) % 101}" />' for i, a in enumerate(many[:11])) + f'<boolean name="new_{many[3]["id"]}" value="true" /></map>'
    for name, body in (('accounts', x), ('status', st)): adb('shell', f'cat > {P}{name}.xml', input=body.encode())
    sh(f"sed -i 's/name=\"theme\" value=\"2\"/name=\"theme\" value=\"1\"/' {P}settings.xml"); launch(); shot('12_many')
except Exception as e:
    check('script finished', False, repr(e)); shot('error')
crash = adb('logcat', '-b', 'crash', '-d').decode(errors='replace')
check('no crash', PKG not in crash, crash[-3000:] if PKG in crash else '')
print(f'{sum(results)}/{len(results)} passed')
