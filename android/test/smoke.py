"""Sanal telefonda dener: CORS başlığı olmayan sahte bir http Xtream sunucusuna giriş yapar."""
import json,re,subprocess,threading,time,sys
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from urllib.parse import urlparse,parse_qs
import xml.etree.ElementTree as ET
VIDEO=open('/tmp/t.mkv','rb').read()
class H(BaseHTTPRequestHandler):
    def log_message(self,*a):pass
    def do_GET(self):
        u=urlparse(self.path);q=parse_qs(u.query);a=q.get('action',[''])[0];cat=q.get('category_id')
        print('SUNUCU',u.path,a,cat or '',self.headers.get('Range') or '',flush=True)
        if u.path.endswith('.mkv'):
            m=re.match(r'bytes=(\d+)-',self.headers.get('Range') or '');n=int(m[1]) if m else 0
            self.send_response(206 if m else 200);self.send_header('Content-Type','video/x-matroska');self.send_header('Accept-Ranges','bytes')
            if m:self.send_header('Content-Range',f'bytes {n}-{len(VIDEO)-1}/{len(VIDEO)}')
            self.send_header('Content-Length',str(len(VIDEO)-n));self.end_headers()
            try:self.wfile.write(VIDEO[n:])
            except OSError:pass
            return
        c=[{'category_id':'1','category_name':'Deneme'}]
        d={'':{'user_info':{'auth':1,'status':'Active'}},'get_live_categories':c,'get_vod_categories':c,'get_series_categories':c,
           'get_live_streams':[{'name':'Sahte Kanal','stream_id':1,'category_id':'1'}],
           'get_vod_streams':[{'name':'Sahte Film','stream_id':2,'category_id':'1','container_extension':'mkv'}] if cat else [], # yalnızca kategoriyle verir
           'get_series':[{'name':'Sahte Dizi','series_id':3,'category_id':'1'}],
           'get_vod_info':{'info':{'plot':'Deneme filminin konusu burada yazar. Bir kedi, kayıp bir yayını bulmak için şehri dolaşır.','genre':'Macera','releasedate':'2026-05-01','duration':'01:45:32','rating':'7.4','director':'Deneme Yönetmen','cast':'Birinci Oyuncu, İkinci Oyuncu'},'movie_data':{'stream_id':2}},
           'get_series_info':{'info':{'plot':'Deneme dizisinin konusu.','genre':'Dram','rating':'8'},'episodes':{'1':[{'id':'4','episode_num':1,'title':'','container_extension':'mkv','season':1}]}}}.get(a,[])
        b=json.dumps(d).encode();self.send_response(200);self.send_header('Content-Length',str(len(b)));self.end_headers();self.wfile.write(b)
threading.Thread(target=ThreadingHTTPServer(('0.0.0.0',8000),H).serve_forever,daemon=True).start()
def adb(*a):return subprocess.run(['adb','shell',*a],capture_output=True,text=True).stdout
def why():
    print('--- cokme');print(adb('logcat','-b','crash','-d')[-3500:]);print('--- uygulama')
    L=[l for l in adb('logcat','-b','main,system,events','-d').splitlines() if ('orhanonder' in l or 'am_kill' in l or 'am_low' in l or 'webview' in l.lower() and 'died' in l) and 'nativeloader' not in l and 'dalvik' not in l]
    print('\n'.join(l[:300] for l in L[-60:]))
def nodes():
    adb('rm','-f','/sdcard/u.xml');adb('uiautomator','dump','/sdcard/u.xml');x=adb('cat','/sdcard/u.xml')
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
    print('BULUNAMADI',what,[n.get('text') for n in ns if n.get('text')]);why();sys.exit(1)
txt=lambda s:lambda n:s in (n.get('text') or '')
subprocess.run(['adb','install','-r','android/out/IptvO.apk'],check=True)
# Sonsuz animasyonlar uiautomator'ı bekletir; hareketi azalt ayarı onları durdurur
for k in ('window_animation_scale','transition_animation_scale','animator_duration_scale'):adb('settings','put','global',k,'0')
adb('settings','put','secure','immersive_mode_confirmations','confirmed')
adb('am','start','-n','com.orhanonder.iptvo/.MainActivity')
wait(txt('Bağlan'),'giriş ekranı')
for i,v in enumerate(['http://10.0.2.2:8000','demo','demo']):
    for _ in range(4): # sanal klavye bazen harf düşürür
        e=[n for n in nodes() if n['class']=='android.widget.EditText'][i];tap(e);adb('input','keycombination','113','29');adb('input','keyevent','67');adb('input','text',v);time.sleep(1)
        t=[n for n in nodes() if n['class']=='android.widget.EditText'][i]['text']
        if t==v or (i==2 and len(t)==len(v)):break
adb('input','keyevent','66')
wait(txt('Sahte Kanal'),'kanal listesi')
adb('am','force-stop','com.orhanonder.iptvo');time.sleep(10);adb('am','start','-n','com.orhanonder.iptvo/.MainActivity')
wait(txt('Sahte Kanal'),'yeniden açılışta kayıtlı giriş')
def watch(what,shot):
    # Oynarken ekran hiç durulmadığı için uiautomator okuyamaz; oynatıcının kendi kaydına bakılır
    adb('logcat','-c');time.sleep(14);adb('input','tap','600','300');time.sleep(1)
    open(f'android/out/paket/{shot}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
    for _ in range(3):
        adb('input','keyevent','4');time.sleep(3)
        pos=[int(x) for x in re.findall(r'konum=(\d+)',adb('logcat','-d','-s','IptvO:I'))]
        if pos:break
    if not pos or max(pos)<5000:print('OYNAMADI',what,pos);why();sys.exit(1)
    print('OK',what,'konum ms:',pos[0],flush=True)
def log(k):return re.findall(k+r'=([\d.]+)',adb('logcat','-d','-s','IptvO:I'))
def shot(n):open(f'android/out/paket/{n}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def gestures():
    """Oynarken: sağ/sol kaydırma ve boyut düğmesi (yatay 2400x1080)"""
    time.sleep(8);adb('logcat','-c')
    def sw(x,a,b,n=None):
        p=subprocess.Popen(['adb','shell','input','swipe',str(x),str(a),str(x),str(b),'2500'])
        if n:time.sleep(1.6);shot(n)
        p.wait();time.sleep(1)
    sw(1900,300,700);sw(1900,700,300,'ses');v=[float(x) for x in log('ses')]
    sw(500,300,700);sw(500,700,300,'isik');b=[float(x) for x in log('isik')]
    time.sleep(5);adb('input','tap','1200','250');time.sleep(1);shot('sigdir');adb('input','tap','2270','70');time.sleep(1);shot('buyut');m=log('ekran')
    print('ses',v,'isik',b,'ekran',m,flush=True)
    if not(len(v)==2 and v[1]>v[0] and len(b)==2 and b[1]>b[0] and m==['1']):print('HAREKET HATASI');why();sys.exit(1)
    print('OK kaydırma ve boyut düğmesi')
tap(wait(txt('Filmler'),'Filmler düğmesi'));tap(wait(txt('Sahte Film'),'film listesi (kategoriyle)'));wait(txt('Deneme filminin konusu'),'film özeti');shot('ozet');tap(wait(txt('İzle'),'İzle düğmesi'));gestures();watch('MKV film oynuyor','film')
if any(txt('İzle')(n) for n in nodes()):adb('input','keyevent','4');time.sleep(2)
shot('filmler')
tap(wait(txt('Diziler'),'Diziler düğmesi'));tap(wait(txt('Sahte Dizi'),'dizi listesi'));wait(txt('Deneme dizisinin konusu'),'dizi özeti');shot('bolumler');tap(wait(txt('1. sezon 1. bölüm'),'bölümler'));watch('dizi bölümü oynuyor','dizi')
print('TAMAM')
