"""Tres dispositivos en una red virtual: archivos, seguridad, discos y mudanzas. Necesita root y haber corrido red.py."""
import json,os,shutil,time,hashlib,requests,urllib3,random,threading,io,zipfile,socket,struct,sys
from nodo import Nodo
urllib3.disable_warnings(); B=os.environ.get('NIMBO_TMP','/tmp/nimbo-prueba'); shutil.rmtree(B,ignore_errors=True)
bien=mal=0
def ok(n,c,x=''):
    global bien,mal
    if c: bien+=1; print('  bien ',n)
    else: mal+=1; print('  MAL  ',n,str(x)[:300])
class C:
    def __init__(s,ip,seg=True): s.b=(f'https://{ip}:4849' if seg else f'http://{ip}:4848')+'/api/'; s.s=requests.Session(); s.s.verify=False; s.s.trust_env=False; s.s.headers['X-Nimbo']='1'
    def g(s,r,**q): return s.s.get(s.b+r,params=q,timeout=60)
    def p(s,r,**j): return s.s.post(s.b+r,json=j,timeout=60)
    def sube(s,v,p,n,datos,trozo=300_000,modo='renombrar',m=1700000000000,id=None):
        id=id or hashlib.sha256((v+p+n+str(len(datos))).encode()).hexdigest()[:24]; off=0
        while True:
            r=s.s.post(s.b+'subir',params=dict(v=v,p=p,n=n,id=id,off=off,total=len(datos),m=m,modo=modo),data=datos[off:off+trozo]).json()
            if r.get('listo') or 'error' in r: return r
            off=r['tengo']
    def tarea(s,r):
        j=r.json(); t=j.get('tarea')
        if not t: return j
        for _ in range(300):
            x=[y for y in s.g('tareas').json()['hay'] if y['id']==t]
            if x and x[0]['estado'] not in('espera','corre'): return x[0]
            time.sleep(.1)
CL='una clave larga 1'
A=Nodo('s24','Galaxy S24',B+'/a',B+'/dA').enciende()
print('Crear y entrar')
ok('recién instalado',A.loc('local/situacion')['modo']=='nada')
ok('clave corta rechazada','8' in A.loc('local/crear',{'nombre':'x','clave':'abc'}).get('error',''))
ok('crear',A.loc('local/crear',{'nombre':'Nube de Lalo','clave':CL}).get('ok'))
c=C(A.ip); time.sleep(.5)
ok('sin entrar no se ve nada',c.g('lista',v='nube',p='/').status_code==401)
ok('hola público',c.g('hola').json()['equipo']=='Galaxy S24')
ok('api sin cifrar cerrada',C(A.ip,False).p('entrar',clave=CL).status_code==403)
ok('http muestra la puerta',requests.get(f'http://{A.ip}:4848/',proxies={'http':None}).status_code in(200,404))
ok('clave mala',c.p('entrar',clave='nop').status_code==401)
ok('entrar',c.p('entrar',clave=CL).status_code==200); ok('dentro',c.g('yo').json()['dentro'])
x=requests.post(f'https://{A.ip}:4849/api/carpeta',json={},verify=False,cookies=c.s.cookies.get_dict()); ok('sin cabecera propia se rechaza',x.status_code==403)
z=requests.get(f'http://{A.ip}:4850/',proxies={'http':None}) if False else None
try: requests.get(f'http://{A.ip}:4850/',timeout=2,proxies={'http':None}); ok('puerto propio cerrado por fuera',False)
except requests.ConnectionError: ok('puerto propio cerrado por fuera',True)
print('Archivos')
big=random.Random(1).randbytes(3_000_000)
ok('carpeta',c.p('carpeta',v='nube',p='/',n='Fotos').json()['p']=='/Fotos')
ok('subir por partes',c.sube('nube','/Fotos','IMG_20240131_101112.jpg',big).get('listo'))
r=c.g('archivo',v='nube',p='/Fotos/IMG_20240131_101112.jpg'); ok('bajar igual',r.content==big)
ok('rango',(lambda q:(q.status_code,q.content))(c.s.get(c.b+'archivo',params=dict(v='nube',p='/Fotos/IMG_20240131_101112.jpg'),headers={'Range':'bytes=1000-1999'}))==(206,big[1000:2000]))
ok('rango final',c.s.get(c.b+'archivo',params=dict(v='nube',p='/Fotos/IMG_20240131_101112.jpg'),headers={'Range':'bytes=-500'}).content==big[-500:])
e=r.headers['ETag']; ok('304',c.s.get(c.b+'archivo',params=dict(v='nube',p='/Fotos/IMG_20240131_101112.jpg'),headers={'If-None-Match':e}).status_code==304)
r1=c.s.post(c.b+'subir',params=dict(v='nube',p='/',n='corte.bin',id='cortecorte',off=0,total=len(big),m=0),data=big[:1_000_000]).json()
ok('retomar subida',r1=={'tengo':1000000,'listo':False} and c.g('subir',v='nube',id='cortecorte').json()['tengo']==1000000 and c.sube('nube','/','corte.bin',big,id='cortecorte')['listo'] is not None)
c.sube('nube','/','corte.bin',big[:1000]); l=[x['n'] for x in c.g('lista',v='nube',p='/').json()['hay']]; ok('no pisa: numera',{'corte.bin','corte (2).bin'}<=set(l),l)
for m in ['/../..','/Fotos/../../x','/.nimbo','/.NIMBO/papelera','..\\..']: ok('ruta '+m,c.g('lista',v='nube',p=m).status_code==403)
os.symlink('/etc',B+'/a/Mi nube/enlace'); ok('enlace simbólico no escapa',c.g('lista',v='nube',p='/enlace').status_code==403); os.remove(B+'/a/Mi nube/enlace')
ok('nombre raro',c.p('carpeta',v='nube',p='/',n='Año "1" ñandú: 50%').json()['p']=='/Año _1_ ñandú_ 50%')
ok('nombre inválido',c.p('carpeta',v='nube',p='/',n='..').status_code==400)
ok('renombrar mayúsculas',c.p('renombrar',v='nube',p='/Fotos',n='fotos').json()['p']=='/fotos')
c.p('favorito',v='nube',p='/fotos',d=True)
ok('renombrar',c.p('renombrar',v='nube',p='/fotos',n='Fotos').json()['p']=='/Fotos'); ok('favorito lo sigue',c.g('inicio').json()['favoritos'][0]['p']=='/Fotos')
b=c.p('borrar',v='nube',ps=['/corte (2).bin']).json()['ids'][0]; ok('papelera',c.g('papelera').json()['hay'][0]['n']=='corte (2).bin')
ok('restaurar',c.p('restaurar',v='nube',id=b).json()['p']=='/corte (2).bin')
ok('mover',c.p('mover',v='nube',ps=['/corte (2).bin'],v2='nube',p2='/Fotos').status_code==200)
ok('dentro de sí misma',c.p('mover',v='nube',ps=['/Fotos'],v2='nube',p2='/Fotos').status_code==400)
r=c.g('zip',v='nube',ps=json.dumps(['/Fotos'])); zz=zipfile.ZipFile(io.BytesIO(r.content)); ok('bajar zip',zz.read('Fotos/IMG_20240131_101112.jpg')==big)
ok('comprimir',c.tarea(c.p('comprimir',v='nube',ps=['/Fotos'],n='todo'))['estado']=='lista')
ok('extraer',c.tarea(c.p('extraer',v='nube',p='/todo.zip'))['estado']=='lista' and open(B+'/a/Mi nube/todo/Fotos/IMG_20240131_101112.jpg','rb').read()==big)
bz=io.BytesIO(); q=zipfile.ZipFile(bz,'w'); q.writestr('../../fuga.txt','x'); q.writestr('ok.txt','si'); q.close(); c.sube('nube','/','malo.zip',bz.getvalue())
c.tarea(c.p('extraer',v='nube',p='/malo.zip')); ok('zip tramposo',not os.path.exists(B+'/a/fuga.txt') and not os.path.exists(B+'/fuga.txt') and os.path.exists(B+'/a/Mi nube/malo/ok.txt'))
ok('texto',c.p('texto',v='nube',p='/script.lua',texto='function onCreate()\n  -- áé\nend').status_code==200)
t=c.g('texto',v='nube',p='/script.lua').json(); ok('leer texto','áé' in t['texto']); time.sleep(.02)
c.p('texto',v='nube',p='/script.lua',texto='b',m=t['m']); ok('choque de edición',c.p('texto',v='nube',p='/script.lua',texto='c',m=t['m']-5000).status_code==409)
c.sube('nube','/','x.html',b'<script>alert(1)</script>'); h=c.g('archivo',v='nube',p='/x.html').headers; ok('html no se ejecuta','text/plain' in h['Content-Type'] and 'sandbox' in h['Content-Security-Policy'])
time.sleep(1.5)
ok('buscar sin acentos',[x['n'] for x in c.g('buscar',q='nandu').json()['hay']]==['Año _1_ ñandú_ 50%'])
g=c.g('galeria',c='foto').json(); ok('fecha por nombre',time.strftime('%Y-%m-%d',time.gmtime(g['hay'][0]['m']/1000))=='2024-01-31',g)
t=c.tarea(c.p('repetidos')); d=c.g('resultado',id=t['id']).json()['hay']; ok('repetidos',len(d)==1 and len(d[0]['hay'])>=3,d)
o=c.p('ordenar',v='nube',p='/',por='tipo',prueba=True).json(); ok('ordenar: vista previa',any(x['carpeta']=='Código' for x in o['plan']) and os.path.exists(B+'/a/Mi nube/script.lua'))
o=c.p('ordenar',v='nube',p='/',por='tipo').json(); ok('ordenar',os.path.exists(B+'/a/Mi nube/Código/script.lua')); c.p('desordenar',v='nube',hechos=o['hechos']); ok('deshacer',os.path.exists(B+'/a/Mi nube/script.lua') and not os.path.exists(B+'/a/Mi nube/Código'))
print('Web desde cualquier navegador')
S=requests.Session(); S.verify=False; S.trust_env=False
t0=time.time(); r=S.get(f'https://{A.ip}:4848/',timeout=10); ok('https en el puerto 4848 contesta al momento',r.status_code==200 and time.time()-t0<3,r.status_code)
r=S.get(f'http://{A.ip}:4849/',timeout=10,allow_redirects=False); ok('http en el puerto cifrado manda al lugar correcto',r.status_code==301 and r.headers['Location']==f'https://{A.ip}:4849/',r.headers)
ok('la puerta sigue en http','puerta.js' in S.get(f'http://{A.ip}:4848/').text)
k=socket.create_connection((A.ip,4849)); k.close()
try: requests.get(f'https://{A.ip}:4849/',proxies={'https':None},verify=True,timeout=5)
except requests.exceptions.SSLError: pass
v=c.g('revision').json(); ok('revisión de la web',v['prueba'] and all(x['ok'] for x in v['prueba']) and v['visitas'],v)
print('Herramientas nuevas')
c.p('texto',v='nube',p='/v.lua',texto='uno'); c.p('texto',v='nube',p='/v.lua',texto='dos'); q=c.g('versiones',v='nube',p='/v.lua').json()['hay']; ok('versión anterior',len(q)==1 and c.g('version',v='nube',p='/v.lua',f=q[0]['f']).json()['texto']=='uno',q)
t=c.tarea(c.p('huella',v='nube',p='/Fotos/IMG_20240131_101112.jpg')); ok('huella',c.g('resultado',id=t['id']).json()['hay']['sha']==hashlib.sha256(big).hexdigest(),t)
c.p('carpeta',v='nube',p='/',n='Vacia'); c.p('carpeta',v='nube',p='/Vacia',n='adentro'); c.sube('nube','/','Thumbs.db',b'x'); l=c.g('limpieza').json(); ok('limpieza ve lo que sobra',any(x['p']=='/Vacia' for x in l['carpetas']) and any(x['p']=='/Thumbs.db' for x in l['basura']),l)
c.p('limpiar',que=['carpetas','basura']); ok('limpieza',not os.path.exists(B+'/a/Mi nube/Vacia') and not os.path.exists(B+'/a/Mi nube/Thumbs.db') and os.path.exists(B+'/a/Mi nube/Fotos'))
i=c.p('album',que='crear',n='Viaje',hay=[{'v':'nube','p':'/Fotos/IMG_20240131_101112.jpg'}]).json()['id']; c.p('color',v='nube',p='/Fotos',c='musica'); c.p('renombrar',v='nube',p='/Fotos',n='Mis fotos')
ok('álbum sigue al archivo',c.g('album',id=i).json()['hay'][0]['p']=='/Mis fotos/IMG_20240131_101112.jpg'); ok('color sigue a la carpeta',[x for x in c.g('lista',v='nube',p='/').json()['hay'] if x['n']=='Mis fotos'][0].get('k')=='musica'); c.p('renombrar',v='nube',p='/Mis fotos',n='Fotos')
c.p('pendiente',t='Revisar port'); w=c.g('pendientes').json()['hay'][0]; c.p('pendiente',id=w['id'],ok=True); ok('pendientes',c.g('pendientes').json()['hay'][0]['ok'])
o=C(A.ip); o.p('entrar',clave=CL,nombre='Tele'); o.g('pulso'); c.g('pulso'); w=[x for x in c.g('vivos').json()['hay'] if x['nombre']=='Tele']; ok('ve sus otros dispositivos',len(w)==1,c.g('vivos').text)
c.p('enviar',a=w[0]['id'],v='nube',p='/v.lua'); w=o.g('pulso').json()['para']; ok('mandar a otra pantalla',w and w[0]['p']=='/v.lua' and not o.g('pulso').json()['para'],w); o.p('salir')
print('Bóveda'); ok('crear',c.p('boveda',que='crear',clave='4321').status_code==200); sec=random.Random(9).randbytes(200_001); c.sube('nube','/Privado','secreto.jpg',sec); c.sube('nube','/Privado','vacio.txt',b'')
t=c.tarea(c.p('boveda',que='meter',v='nube',ps=['/Privado'])); h=c.g('boveda').json()['hay']; ok('guardar',t['estado']=='lista' and len(h)==2 and not os.path.exists(B+'/a/Mi nube/Privado'),(t,h))
cr=b''.join(open(B+'/a/Mi nube/.boveda/'+f,'rb').read() for f in os.listdir(B+'/a/Mi nube/.boveda')); ok('no se ve nada desde fuera',b'secreto' not in cr and sec[:64] not in cr and sec[70000:70064] not in cr)
z=[x for x in h if x['n']=='secreto.jpg'][0]['id']; u=c.b+'boveda/archivo'; ok('abrir',c.s.get(u,params={'id':z}).content==sec); ok('adelantar',c.s.get(u,params={'id':z},headers={'Range':'bytes=65000-140000'}).content==sec[65000:140001]); ok('el final',c.s.get(u,params={'id':z},headers={'Range':'bytes=-10'}).content==sec[-10:])
o=C(A.ip); o.p('entrar',clave=CL); ok('otra sesión no la ve',o.g('boveda').json()['hay'] is None and o.g('boveda/archivo',id=z).status_code==403); ok('clave mala',o.p('boveda',que='abrir',clave='0000').status_code==401); ok('clave buena',o.p('boveda',que='abrir',clave='4321').status_code==200 and len(o.g('boveda').json()['hay'])==2); o.p('boveda',que='cerrar'); ok('cerrar',o.g('boveda').json()['abierta'] is False); o.p('salir')
f=B+'/a/Mi nube/.boveda/'+z; d=bytearray(open(f,'rb').read()); d[70100]^=1; open(f,'wb').write(d)
try: dan=c.s.get(u,params={'id':z}).content
except requests.exceptions.RequestException: dan=b''
ok('si lo alteran se nota',dan!=sec and len(dan)<len(sec)); d[70100]^=1; open(f,'wb').write(d)
ok('cambiar clave',c.p('boveda',que='clave',vieja='4321',clave='9876').status_code==200); t=c.tarea(c.p('boveda',que='sacar',ids=[z],v2='nube',p2='/')); ok('sacar',open(B+'/a/Mi nube/secreto.jpg','rb').read()==sec)
c.p('borrar',v='nube',ps=['/secreto.jpg','/v.lua'],definitivo=True)
print('Discos'); os.makedirs(B+'/dA/USB negra'); os.makedirs(B+'/dA/USB negra/Mods'); open(B+'/dA/USB negra/Mods/a.lua','w').write('x'*70000)
for _ in range(120):
    n=c.g('discos').json()['nuevos']
    if n: break
    time.sleep(.1)
ok('aparece solo',n and n[0]['nombre']=='USB negra',n); ok('no se escribe nada antes de agregarlo',not os.path.exists(B+'/dA/USB negra/.nimbo'))
u=c.p('disco',que='agregar',huella=n[0]['huella'],nombre='Disco de mods').json()['id']
ok('copiar entre discos',c.tarea(c.p('copiar',v='nube',ps=['/Fotos'],v2=u,p2='/'))['estado']=='lista' and open(B+'/dA/USB negra/Fotos/IMG_20240131_101112.jpg','rb').read()==big)
c.p('favorito',v=u,p='/Mods/a.lua'); c.p('nota',texto='hola nota'); time.sleep(1.5)
d=open(B+'/dA/USB negra/.nimbo/nube.dat').read(); ok('disco lleva la nube cifrada','hola nota' not in d and 'PRIVATE' not in d and '"nombre":"Nube de Lalo"' in d)
ok('copia automática',c.p('copia',v1='nube',p1='/Fotos',v2=u,p2='/Respaldo',cada='dia').status_code==200); time.sleep(1); ok('copia hecha',os.path.exists(B+'/dA/USB negra/Respaldo/IMG_20240131_101112.jpg'))
ok('destino con cosas se rechaza',c.p('copia',v1='nube',p1='/Fotos',v2=u,p2='/Mods',cada='dia').status_code==409)
os.rename(B+'/dA/USB negra',B+'/afuera'); 
for _ in range(120):
    if any(x['id']==u and not x['conectado'] for x in c.g('discos').json()['discos']): break
    time.sleep(.1)
ok('desconectar no lo olvida',any(x['id']==u and not x['conectado'] for x in c.g('discos').json()['discos'])); ok('favorito espera al disco',any(f['v']==u and not f['hay'] for f in c.g('inicio').json()['favoritos']))
print('nimbo.local')
s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); s.setsockopt(socket.IPPROTO_IP,socket.IP_MULTICAST_IF,socket.inet_aton('10.77.0.1')); s.settimeout(3)
s.sendto(b'\x12\x34\0\0\0\1\0\0\0\0\0\0\5nimbo\5local\0\0\1\0\1',('224.0.0.251',5353))
try: r=s.recv(500); ok('responde con su IP',r[-4:]==bytes([10,77,0,2]),r)
except Exception as e: ok('responde con su IP',False,e)
print('Mudanza 1: llevar el disco a otro dispositivo, con el primero encendido')
os.makedirs(B+'/dT'); T=Nodo('tab','Tab S8',B+'/t',B+'/dT').enciende(); os.rename(B+'/afuera',B+'/dT/USB negra')
s=T.loc('local/situacion'); ok('la tablet reconoce la nube en el disco',s['traen'] and s['traen'][0]['nombre']=='Nube de Lalo',s); hu=s['traen'][0]['huella']
ok('contraseña mala',T.loc('local/retomar',{'huella':hu,'clave':'mala mala'}).get('error')=='La contraseña no coincide')
ok('retomar',T.loc('local/retomar',{'huella':hu,'clave':CL}).get('ok'))
c2=C(T.ip); c2.s.cookies.set('nimbo',c.s.cookies.get('nimbo')); ok('la sesión de antes sigue sirviendo',c2.g('yo').json()['dentro'])
i=c2.g('inicio').json(); ok('la bóveda también viaja',c2.p('boveda',que='abrir',clave='9876').status_code==200)
ok('mismo nombre, favoritos y disco',i['nombre']=='Nube de Lalo' and any(f['v']==u and f['hay'] for f in i['favoritos']) and any(x['nombre']=='Disco de mods' and x['conectado'] for x in i['discos'])); ok('misma nota',c2.g('notas').json()['hay'][0]['texto']=='hola nota')
import ssl
hc=lambda ip: hashlib.sha256(ssl.PEM_cert_to_DER_cert(ssl.get_server_certificate((ip,4849)))).hexdigest(); ok('mismo certificado',hc(T.ip)==c2.g('hola').json()['huella'])
for _ in range(900):
    if A.loc('local/situacion')['modo']=='relevo': break
    time.sleep(.1)
ok('el primero se hace a un lado solo',A.loc('local/situacion')['modo']=='relevo')
for _ in range(600):
    if A.loc('local/situacion').get('relevo',{}) and A.loc('local/situacion')['relevo']['estado']=='aldia': break
    time.sleep(.1)
ok('no se perdió Mi nube: el primero la aportó',os.path.exists(B+'/t/Mi nube/Fotos/IMG_20240131_101112.jpg') and os.path.exists(B+'/a/Mi nube/Fotos/IMG_20240131_101112.jpg') and open(B+'/t/Mi nube/Fotos/IMG_20240131_101112.jpg','rb').read()==big,A.loc('local/situacion'))
print('Mudanza 2: devolver el mando con un botón')
c2.sube('nube','/','nuevo en tablet.txt',b'hola'); c2.p('borrar',v='nube',ps=['/malo.zip']); time.sleep(1)
r=A.loc('local/mando',{'forzar':False}); ok('tomar el mando',r.get('ok'),r); time.sleep(1.5)
ok('papeles cambiados',A.loc('local/situacion')['modo']=='principal' and T.loc('local/situacion')['modo']=='relevo')
ok('con lo último',os.path.exists(B+'/a/Mi nube/nuevo en tablet.txt') and not os.path.exists(B+'/a/Mi nube/malo.zip'))
print('Mudanza 3: el principal muere y el relevo sigue')
c.p('nota',texto='antes del apagón'); 
for _ in range(400):
    if T.loc('local/situacion')['relevo']['estado']=='aldia' and 'antes del apag' in open(B+'/t/datos/nube.json').read(): break
    time.sleep(.1)
A.apaga(True); r=T.loc('local/mando',{'forzar':False}); ok('pide confirmar',r.get('clase')=='forzar',r); ok('forzar',T.loc('local/mando',{'forzar':True}).get('ok')); ok('tiene la última nota',c2.g('notas').json()['hay'][0]['texto']=='antes del apagón')
A.enciende(); 
for _ in range(300):
    if A.loc('local/situacion')['modo']=='relevo': break
    time.sleep(.1)
ok('al revivir, el viejo no pelea el mando',A.loc('local/situacion')['modo']=='relevo')
print('Cliente'); P=Nodo('pc','Laptop',B+'/p',B+'/dP').enciende(); h=P.loc('local/buscar')['hay']; ok('encuentra la nube sola',len(h)==1 and h[0]['equipo']=='Tab S8',h)
k=c2.p('codigo').json()['codigo']; ok('entrar con código',P.loc('local/conectar',{'url':h[0]['url'],'codigo':k}).get('ok')); ok('código de un solo uso',C(T.ip).p('entrar',codigo=k).status_code==401)
A.loc('local/mando',{'forzar':False}); time.sleep(1.5); ok('el cliente la sigue a donde vaya',P.loc('local/ir').get('equipo')=='Galaxy S24')
print('Mi nube dentro de un disco, y pasar el mando desde el principal')
os.makedirs(B+'/dA/SD roja'); 
for _ in range(120):
    n=[x for x in c.g('discos').json()['nuevos'] if x['nombre']=='SD roja']
    if n: break
    time.sleep(.1)
sd=c.p('disco',que='agregar',huella=n[0]['huella'],nombre='SD roja').json()['id']; c.p('disco',que='llevaNube',v=sd,si=True)
for _ in range(700):
    if os.path.exists(B+'/dA/SD roja/.nimbo/minube.lista'): break
    time.sleep(.1)
ok('el disco lleva los archivos',os.path.exists(B+'/dA/SD roja/.nimbo/minube/Fotos/IMG_20240131_101112.jpg'))
for _ in range(400):
    q=[r for r in c.g('inicio').json()['relevos'] if r['nombre']=='Tab S8']
    if q and time.time()*1000-q[0]['visto']<30000: break
    time.sleep(.1)
c.p('relevos',que='pasar',id=q[0]['id'])
for _ in range(500):
    if T.loc('local/situacion')['modo']=='principal': break
    time.sleep(.1)
time.sleep(1.5); ok('el relevo tomó el mando',T.loc('local/situacion')['modo']=='principal' and A.loc('local/situacion')['modo']=='relevo')
A.loc('local/mando',{'forzar':False}); time.sleep(1.5)
os.makedirs(B+'/dP',exist_ok=True); c.p('disco',que='soltar',v=sd); time.sleep(1); ok('disco soltado',not any(x['id']==sd and x['conectado'] for x in c.g('discos').json()['discos']))
P.loc('local/desconectar',{}); os.rename(B+'/dA/SD roja',B+'/dP/SD roja'); A.apaga(True); T.apaga(True)
h=P.loc('local/situacion')['traen']; ok('sin los otros dispositivos',h and P.loc('local/retomar',{'huella':h[0]['huella'],'clave':CL}).get('ok'),h)
for _ in range(100):
    if os.path.exists(B+'/p/Mi nube/Fotos/IMG_20240131_101112.jpg'): break
    time.sleep(.1)
time.sleep(1); ok('los archivos de Mi nube vinieron en el disco',open(B+'/p/Mi nube/Fotos/IMG_20240131_101112.jpg','rb').read()==big)
A.enciende(); T.enciende()
for _ in range(600):
    if A.loc('local/situacion')['modo']=='relevo' and T.loc('local/situacion')['modo']=='relevo': break
    time.sleep(.1)
ok('los viejos la siguen',A.loc('local/situacion')['modo']=='relevo' and T.loc('local/situacion')['modo']=='relevo')
print('Seguridad'); c=C(P.ip); c.p('entrar',clave=CL); y=C(P.ip); r=[y.p('entrar',clave='z').status_code for _ in range(7)]; ok('freno a intentos',r[-1]==429,r)
ok('ni con la buena mientras espera',y.p('entrar',clave=CL).status_code==429)
ok('cambiar contraseña',c.p('clave',vieja=CL,nueva='otra clave 22').status_code==200); time.sleep(13); 
for _ in range(200):
    if T.loc('local/situacion')['relevo']['estado']=='clave': break
    time.sleep(.1)
ok('el relevo pide la nueva',T.loc('local/situacion')['relevo']['estado']=='clave')
print(f'\n{bien} bien, {mal} mal')
for q in (A,T,P): q.apaga()
sys.exit(1 if mal else 0)
