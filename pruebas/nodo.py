"""Enciende un 'dispositivo' dentro de su propia red."""
import os,subprocess,sys,re,time,ctypes
libc=ctypes.CDLL(None,use_errno=True)
CP=os.environ.get('NIMBO_CP') or os.path.join(os.path.dirname(os.path.abspath(__file__)),'../escritorio/build/libs/Nimbo-compu.jar')
def env():
    e=dict(os.environ); e.pop('JAVA_TOOL_OPTIONS',None); e.pop('_JAVA_OPTIONS',None); return e
class Nodo:
    IP={'s24':'10.77.0.2','tab':'10.77.0.3','pc':'10.77.0.4'}
    def __init__(s,ns,nombre,casa,discos,mem='160m'):
        s.ns,s.nombre,s.casa,s.discos,s.mem=ns,nombre,casa,discos,mem; s.ip=s.IP[ns]; s.p=None; os.path.exists(casa+'/log.txt') and os.remove(casa+'/log.txt')
    def enciende(s):
        os.makedirs(s.casa,exist_ok=True); os.makedirs(s.discos,exist_ok=True); e=env(); e['NIMBO_EQUIPO']=s.nombre
        s.log=open(s.casa+'/log.txt','a+')
        def en():
            fd=os.open('/var/run/netns/'+s.ns,os.O_RDONLY); assert libc.setns(fd,0x40000000)==0
        s.p=subprocess.Popen(['java',f'-Xmx{s.mem}','-cp',CP,'com.lalocf.nimbo.escritorio.MainKt','--abrir=no',f'--casa={s.casa}',f'--discos={s.discos}'],env=e,stdout=s.log,stderr=s.log,preexec_fn=en)
        for _ in range(100):
            time.sleep(.1); t=open(s.casa+'/log.txt').read(); m=re.findall(r'#local=(\S+)',t)
            if m and t.count('Nimbo está encendido')>getattr(s,'veces',0): s.veces=t.count('Nimbo está encendido'); s.local=m[-1]; return s
        raise Exception('no encendió: '+t)
    def apaga(s,mal=False):
        (s.p.kill if mal else s.p.terminate)(); s.p.wait()
    def loc(s,ruta,datos=None):
        """petición desde el propio aparato (127.0.0.1)"""
        cod='''import sys,json,urllib.request as u
r=u.Request("http://127.0.0.1:4850/api/"+sys.argv[1],data=sys.argv[2].encode() if sys.argv[2] else None,headers={"X-Nimbo":"1","X-Nimbo-Local":sys.argv[3]})
try: print(u.build_opener(u.ProxyHandler({})).open(r,timeout=60).read().decode())
except u.HTTPError as e: print(e.read().decode())'''
        import json
        def en():
            fd=os.open('/var/run/netns/'+s.ns,os.O_RDONLY); assert libc.setns(fd,0x40000000)==0
        o=subprocess.run([sys.executable,'-c',cod,ruta,json.dumps(datos) if datos is not None else '',s.local],capture_output=True,text=True,preexec_fn=en)
        return json.loads(o.stdout) if o.stdout else {'fallo':o.stderr}
