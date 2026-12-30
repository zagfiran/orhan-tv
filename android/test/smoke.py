"""Sanal telefonda dener: CORS başlığı olmayan sahte bir http Xtream sunucusuna giriş yapar."""
import json,re,subprocess,threading,time,sys
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from urllib.parse import urlparse,parse_qs
import xml.etree.ElementTree as ET
class H(BaseHTTPRequestHandler):
    def log_message(self,*a):pass
    def do_GET(self):
        q=parse_qs(urlparse(self.path).query);a=q.get('action',[''])[0]
        print('SUNUCU',urlparse(self.path).path,a,flush=True)
        d={'':{'user_info':{'auth':1,'status':'Active'}},'get_live_categories':[{'category_id':'1','category_name':'Deneme'}],
           'get_live_streams':[{'name':'Sahte Kanal','stream_id':1,'category_id':'1'}]}.get(a,[])
        b=json.dumps(d).encode();self.send_response(200);self.send_header('Content-Length',str(len(b)));self.end_headers();self.wfile.write(b)
threading.Thread(target=ThreadingHTTPServer(('0.0.0.0',8000),H).serve_forever,daemon=True).start()
def adb(*a):return subprocess.run(['adb','shell',*a],capture_output=True,text=True).stdout
def nodes():
    adb('uiautomator','dump','/sdcard/u.xml');x=adb('cat','/sdcard/u.xml')
    try:return [n.attrib for n in ET.fromstring(x).iter('node')]
    except ET.ParseError:return []
def tap(n):
    a,b,c,d=map(int,re.findall(r'\d+',n['bounds']));adb('input','tap',str((a+c)//2),str((b+d)//2));time.sleep(1.5)
def wait(f,what,t=90):
    end=time.time()+t
    while time.time()<end:
        for n in (ns:=nodes()):
            if f(n):print('OK',what,flush=True);return n
        time.sleep(2)
    print('BULUNAMADI',what,[n.get('text') for n in ns if n.get('text')]);print(adb('uiautomator','dump','/sdcard/u.xml'),adb('logcat','-d','-s','chromium:*','AndroidRuntime:*')[-5000:]);sys.exit(1)
txt=lambda s:lambda n:s in (n.get('text') or '')
subprocess.run(['adb','install','-r','android/out/IptvO.apk'],check=True)
# Sonsuz animasyonlar uiautomator'ı bekletir; hareketi azalt ayarı onları durdurur
for k in ('window_animation_scale','transition_animation_scale','animator_duration_scale'):adb('settings','put','global',k,'0')
adb('am','start','-n','com.orhanonder.iptvo/.MainActivity')
wait(txt('Bağlan'),'giriş ekranı')
for i,v in enumerate(['http://10.0.2.2:8000','demo','demo']):
    e=[n for n in nodes() if n['class']=='android.widget.EditText'];tap(e[i]);adb('input','text',v);time.sleep(1)
adb('input','keyevent','66')
wait(txt('Sahte Kanal'),'http sunucudan kanal listesi (CORS yok)')
print('TAMAM')
