"""Recorre la app en un Android virtual: servicio, archivos, miniaturas, disco conectado y pantallas."""
import subprocess as sp,sys,time,re,json,os,io,requests,hashlib,traceback
API=int(sys.argv[1]); P='com.lalocf.nimbo'; os.makedirs('capturas',exist_ok=True); bien=mal=0; S=requests.Session(); S.verify=False; S.headers['X-Nimbo']='1'
def adb(*a,t=90): return sp.run(['adb',*a],capture_output=True,timeout=t).stdout.decode(errors='replace')
def sh(c,t=90): return adb('shell',c,t=t)
def ok(n,c,x=''):
    global bien,mal
    if c: bien+=1; print('  bien ',n,flush=True)
    else: mal+=1; print('  MAL  ',n,str(x)[:400],flush=True)
def foto(n): open(f'capturas/{n}.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def seve(n):
    from PIL import Image
    c=len(Image.open(f'capturas/{n}.png').convert('RGB').resize((270,600)).getcolors(200000)); ok(f'se ve la pantalla {n}',c>60,f'{c} colores')
def espera(f,s=30):
    fin=time.time()+s
    while time.time()<fin:
        try:
            r=f()
            if r: return r
        except Exception: pass
        time.sleep(.5)
def ficha():
    r=re.findall(r'Nimbo\s*:\s*local=(\S+)',adb('logcat','-d','-s','Nimbo')); return r[-1] if r else None
def loc(r,d=None):
    h={'X-Nimbo':'1','X-Nimbo-Local':ficha()}; u='http://127.0.0.1:14850/api/'+r
    return (requests.post(u,json=d,headers=h,timeout=90) if d is not None else requests.get(u,headers=h,timeout=90)).json()
U='https://127.0.0.1:14849/api/'
def abre(): sh(f'am force-stop {P}'); adb('logcat','-c'); sh(f'am start -W -n {P}/.Pantalla'); espera(ficha)
def otra():
    """La nube en una computadora (la máquina de GitHub) y este Android como cliente, y luego como relevo que toma el mando."""
    print('Con la nube en otro equipo'); sh('input keyevent 224'); sh('wm dismiss-keyguard'); r=loc('local/salir',{'clave':'una clave larga 1'}); ok('quitar la nube de aquí',r.get('ok') and loc('local/situacion')['modo']=='nada',r)
    casa='/tmp/nimbo-pc'; os.makedirs(casa+'/discos',exist_ok=True); lg=open(casa+'/log','w+'); q=sp.Popen(['java','-jar','escritorio/build/libs/Nimbo-compu.jar','--abrir=no',f'--casa={casa}',f'--discos={casa}/discos'],stdout=lg,stderr=lg,env={**os.environ,'NIMBO_EQUIPO':'La compu'})
    f=espera(lambda:re.findall(r'#local=(\S+)',open(casa+'/log').read()))[-1]; H={'X-Nimbo':'1','X-Nimbo-Local':f}; L='http://127.0.0.1:4850/api/'
    requests.post(L+'local/crear',json={'nombre':'Nube en la compu','clave':'una clave larga 2'},headers=H,timeout=60); os.makedirs(casa+'/Mi nube/Fotos',exist_ok=True); open(casa+'/Mi nube/hola.txt','w').write('hola'); requests.post(L+'releer',json={},headers=H)
    r=loc('local/conectar',{'url':'10.0.2.2','clave':'no es esta'}); ok('cliente: contraseña mala','no es correcta' in r.get('error',''),r)
    r=loc('local/conectar',{'url':'10.0.2.2','clave':'una clave larga 2'}); ok('cliente: entrar',r.get('ok'),r); sh('input keyevent 3'); abre(); time.sleep(14); foto('06-cliente'); seve('06-cliente')
    r=requests.get(L+'accesos',headers=H).json(); ok('la app quedó registrada',any(x.get('app') for x in r['sesiones']),r); reg=adb('logcat','-d','-s','chromium','Nimbo'); ok('sin errores de certificado','ERR_CERT' not in reg,reg[-600:])
    w,h=map(int,re.findall(r'(\d+)x(\d+)',sh('wm size'))[-1]); sh(f'input tap {int(w*.9)} {int(h*.94)}'); time.sleep(3); foto('07-cliente-herramientas')
    adb('push','capturas/02-inicio.png','/sdcard/DCIM/Camera/20261224_101010.png'); sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/Camera/20261224_101010.png'); sh('content call --method scan_volume --uri content://media --arg external_primary'); time.sleep(3)
    sh(f'am force-stop {P}'); xml='<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="fotos" value="true" /><boolean name="fotosWifi" value="false" /></map>'
    sp.run(['adb','shell',f"run-as {P} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/equipo.xml'"],input=xml.encode()); abre(); time.sleep(4); sh(f'cmd jobscheduler run -f {P} 8')
    ok('respaldo de la cámara',espera(lambda:any('20261224_101010.png' in a for _,_,a in os.walk(casa+'/Mi nube/Fotos')),60),[sh('ls /sdcard/DCIM/Camera'),sh(f'run-as {P} cat shared_prefs/equipo.xml'),list(os.walk(casa+'/Mi nube'))])
    loc('local/desconectar',{}); r=loc('local/conectar',{'url':'10.0.2.2','clave':'una clave larga 2','relevo':True}); ok('ser relevo',r.get('ok'),r); ok('relevo al día',espera(lambda:loc('local/situacion')['relevo']['estado']=='aldia',90),loc('local/situacion')); abre(); time.sleep(7); foto('08-relevo'); espera(lambda:loc('local/situacion')['relevo']['estado']=='aldia',60)
    ok('trajo los archivos','hola' in sh('cat /sdcard/Nimbo/hola.txt')); r=loc('local/mando',{'forzar':False}); ok('Android toma el mando',r.get('ok') and loc('local/situacion')['modo']=='principal',r); ok('la compu queda de relevo',espera(lambda:requests.get(L+'local/situacion',headers=H).json()['modo']=='relevo',20)); abre(); time.sleep(8); foto('09-ya-principal'); q.terminate()
def main():
    adb('install','-r','-g','app/build/outputs/apk/debug/app-debug.apk',t=300)
    if API>=30: sh(f'appops set {P} MANAGE_EXTERNAL_STORAGE allow')
    sh('settings put global device_name "Galaxy de prueba"'); adb('logcat','-c'); sh(f'am start -W -n {P}/.Pantalla')
    for p in (4850,4849,4848): adb('forward',f'tcp:1{p}',f'tcp:{p}')
    ok('abre',espera(ficha)); time.sleep(8); foto('01-bienvenida'); seve('01-bienvenida')
    s=loc('local/situacion'); ok('sin nube',s.get('modo')=='nada',s)
    t=time.time(); r=loc('local/crear',{'nombre':'Nube de Lalo','clave':'una clave larga 1'}); print('     crear tardó %.1f s'%(time.time()-t)); ok('crear',r.get('ok'),r)
    r=espera(lambda:S.post(U+'entrar',json={'clave':'una clave larga 1'},timeout=20)); ok('entrar por conexión cifrada',r is not None and r.status_code==200,r and r.text)
    ok('https contesta también en el puerto 4848',espera(lambda:requests.get('https://127.0.0.1:14848/',verify=False,timeout=10).status_code==200,15))
    ok('http en el puerto cifrado redirige',espera(lambda:requests.get('http://127.0.0.1:14849/',allow_redirects=False,timeout=10).status_code==301,15)); ok('la puerta en http','puerta.js' in requests.get('http://127.0.0.1:14848/',timeout=10).text)
    ok('servicio en primer plano',P in sh('dumpsys activity services '+P) and 'isForeground=true' in sh('dumpsys activity services '+P))
    from PIL import Image,ImageDraw
    for i in range(9):
        im=Image.new('RGB',(1600,1200),(40+i*22,90,200-i*15)); d=ImageDraw.Draw(im); d.ellipse((300+i*60,200,900+i*60,800),fill=(255,220,150)); b=io.BytesIO(); im.save(b,'JPEG'); b=b.getvalue()
        r=S.post(U+'subir',params=dict(v='nube',p='/Fotos',n=f'202612{10+i}_120000.jpg',id=f'pruebafoto{i}',off=0,total=len(b),m=1790000000000,modo=''),data=b,timeout=30).json()
    ok('subir',r.get('listo'),r); ok('está en la carpeta visible','20261218_120000.jpg' in sh('ls /sdcard/Nimbo/Fotos'),sh('ls -la /sdcard/Nimbo'))
    m=S.get(U+'mini',params=dict(v='nube',p='/Fotos/20261210_120000.jpg'),timeout=30); ok('miniatura',m.status_code==200 and len(m.content)>800,m.status_code)
    g=open('app/build/outputs/apk/debug/app-debug.apk','rb').read(); t=time.time(); off=0
    while off<len(g): r=S.post(U+'subir',params=dict(v='nube',p='/Mods',n='Nimbo.apk',id='pruebaapk1',off=off,total=len(g),m=0,modo=''),data=g[off:off+4194304],timeout=120).json(); off=r.get('tengo',len(g))
    ok('archivo grande idéntico',hashlib.md5(S.get(U+'archivo',params=dict(v='nube',p='/Mods/Nimbo.apk'),timeout=120).content).digest()==hashlib.md5(g).digest()); m=S.get(U+'mini',params=dict(v='nube',p='/Mods/Nimbo.apk'),timeout=30); ok('icono de APK',m.status_code==200,m.text[:200])
    S.post(U+'texto',json=dict(v='nube',p='/Mods/cámara.lua',texto='function onCreate()\n\tsetProperty("cameraSpeed", 1.4)\nend\n')); ok('nombre con acento','cámara.lua' in sh('ls /sdcard/Nimbo/Mods'))
    print('Disco virtual'); print(sh('sm set-virtual-disk true')); d=espera(lambda:re.findall(r'disk:\S+',sh('sm list-disks')),40)
    if d:
        sh(f'sm partition {d[0]} public',t=120); v=espera(lambda:[x for x in sh('sm list-volumes public').split('\n') if 'mounted' in x and 'unmounted' not in x],60); print('    ',v); n=espera(lambda:loc('discos')['nuevos'],40)
        ok('el disco aparece solo',n,[sh('ls -la /storage /mnt/media_rw'),loc('discos')])
        if n:
            print('    ',n[0])
            if API>=30:
                r=loc('disco',{'que':'agregar','huella':n[0]['huella'],'nombre':'USB de prueba'}); ok('agregar disco',r.get('id'),r); q=r.get('id'); time.sleep(2)
                r=S.post(U+'subir',params=dict(v=q,p='/',n='hola.txt',id='pruebausb1',off=0,total=4,m=0,modo=''),data=b'hola',timeout=30).json(); ok('escribir en el disco',r.get('listo'),r)
                r=S.post(U+'copiar',json=dict(v='nube',ps=['/Fotos'],v2=q,p2='/')); ok('copiar al disco',espera(lambda:any(x['n']=='Fotos' for x in S.get(U+'lista',params=dict(v=q,p='/')).json()['hay']),20)); ok('nube cifrada en el disco','nube.dat' in sh(f"su 0 ls -a /mnt/media_rw/{n[0]['huella']}/.nimbo"),sh(f"su 0 ls -a /mnt/media_rw/{n[0]['huella']}/.nimbo"))
            else: ok('en Android viejo se marca solo lectura',n[0]['lectura'],n[0])
    else: print('     este emulador no trae disco virtual')
    print('Pantallas'); sh(f'am force-stop {P}'); adb('logcat','-c'); sh(f'am start -W -n {P}/.Pantalla'); ok('vuelve a abrir con la nube',espera(lambda:loc('local/situacion')['modo']=='principal')); time.sleep(9)
    foto('02-inicio'); seve('02-inicio'); w,h=map(int,re.findall(r'(\d+)x(\d+)',sh('wm size'))[-1])
    for i,n in enumerate(['inicio','archivos','fotos','musica','herramientas']):
        if i: sh(f'input tap {int(w*(i+.5)/5)} {int(h*.94)}'); time.sleep(3); foto(f'03-{n}')
    sh(f'input tap {int(w*.5)} {int(h*.94)}'); time.sleep(2); sh(f'input tap {int(w*.2)} {int(h*.3)}'); time.sleep(3); foto('04-visor'); sh('input keyevent 4'); time.sleep(1.5); foto('05-atras')
    ok('atrás no cierra la app',P in sh('dumpsys activity activities | grep -E "ResumedActivity|mFocusedApp"'),sh('dumpsys activity activities | grep -E "ResumedActivity|mFocusedApp"'))
    sh('input keyevent 26'); time.sleep(5); ok('contesta con la pantalla apagada',S.get(U+'yo',timeout=20).json().get('dentro'))
    sh('input keyevent 224'); sh('wm dismiss-keyguard'); sh('cmd uimode night yes'); abre(); time.sleep(8); foto('05b-oscuro')
    from PIL import Image
    def luz(n): q=Image.open(f'capturas/{n}.png').convert('L').crop((40,1500,1000,2100)); return sum(q.getdata())/len(q.getdata())
    if API>=29: ok('automático sigue al modo oscuro',luz('05b-oscuro')<110,luz('05b-oscuro')); sh('cmd uimode night no'); time.sleep(4); foto('05c-claro'); ok('y cambia en vivo a claro',luz('05c-claro')>140,luz('05c-claro'))
    m=loc('boveda',{'que':'crear','clave':'4321'}); r=loc('boveda',{'que':'meter','v':'nube','ps':['/Fotos/20261211_120000.jpg']}); ok('bóveda',espera(lambda:len(loc('boveda')['hay'])==1 and '20261211' not in sh('ls /sdcard/Nimbo/Fotos'),20),[m,r,loc('boveda')])
    otra()
    ok('sin caídas','FATAL EXCEPTION' not in adb('logcat','-d'),''); print(sh(f'dumpsys meminfo {P} | grep -E "TOTAL PSS|TOTAL:"'))
try: main()
except Exception: mal+=1; traceback.print_exc()
open(f'capturas/registro.txt','w').write(adb('logcat','-d','-s','Nimbo','AndroidRuntime','chromium'))
print(f'\n{bien} bien, {mal} mal'); open('capturas/resultado.txt','w').write(f'{bien} bien, {mal} mal'); sys.exit(1 if mal else 0)
