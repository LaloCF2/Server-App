// Subidas por partes, una tras otra, y el avance de los trabajos del servidor.
import{$,h,nodo,ico,tam,get,post,dice,falla,plural}from'./base.js';
const cola=[];let activa=null,tarj=null,hechos=0,total=0,llevo=0,malos=0,alTerminar=()=>{};
export const siTermina=f=>alTerminar=f;
export const subiendo=()=>!!activa;
async function clave(s){let a=2166136261,b=5381;for(let i=0;i<s.length;i++){const c=s.charCodeAt(i);a=Math.imul(a^c,16777619);b=Math.imul(b,33)^c}return'w'+(a>>>0).toString(36)+(b>>>0).toString(36)+s.length.toString(36)+'nimbo'}
function envia(u,trozo,avance,x){return new Promise((si,no)=>{const r=new XMLHttpRequest();x.r=r;r.open('POST',u);r.setRequestHeader('X-Nimbo','1');r.upload.onprogress=e=>avance(e.loaded);
  r.onload=()=>{let j={};try{j=JSON.parse(r.responseText)}catch(e){}r.status<400?si(j):no(Object.assign(new Error(j.error||'No se pudo subir'),{codigo:r.status}))};r.onerror=r.ontimeout=()=>no(Object.assign(new Error('Se cortó la conexión'),{red:1}));r.onabort=()=>no(Object.assign(new Error(''),{cancelada:1}));r.send(trozo)})}
async function uno(x){
  const f=x.f,id=await clave([x.v,x.p,f.name,f.size,f.lastModified].join('|'));let off=(await get('subir',{v:x.v,id})).tengo,fallas=0;if(off>f.size)off=0;
  while(true){
    const fin=Math.min(f.size,off+4194304);
    try{const j=await envia('/api/subir?'+new URLSearchParams({v:x.v,p:x.p,n:f.name,id,off,total:f.size,m:f.lastModified,modo:x.modo||''}),f.slice(off,fin),n=>pinta(off+n),x);fallas=0;if(j.listo)return j;off=j.tengo}
    catch(e){if(!e.red||++fallas>40)throw e;$('.m',tarj).textContent='Sin conexión. Continúa sola en cuanto vuelva';await new Promise(r=>setTimeout(r,Math.min(8000,700*fallas)));if(x.fuera)throw Object.assign(new Error(''),{cancelada:1});try{off=(await get('subir',{v:x.v,id})).tengo}catch(_){}}
  }
}
let t0=0,b0=0;
function pinta(n){const van=llevo+n,s=(Date.now()-t0)/1000;$('.hecho',tarj).style.width=(total?van/total*100:0)+'%';$('.m',tarj).textContent=`${tam(van)} de ${tam(total)}${s>1?`, ${tam((van-b0)/s)}/s`:''}`}
export function subir(v,p,fs,modo){
  fs=[...fs];if(!fs.length)return;
  for(const f of fs){const sub=f.ruta!=null?f.ruta:(f.webkitRelativePath?f.webkitRelativePath.split('/').slice(0,-1).join('/'):'');cola.push({v,p:(p==='/'?'':p)+(sub?'/'+sub:'')||'/',f:f.archivo||f,modo});total+=(f.archivo||f).size}
  if(!activa)corre();
}
async function corre(){
  tarj=nodo(h`<div class="fila"><div class="crece"><b class="n corta" style="display:block"></b><span class="m tenue chico num"></span></div><button class="redondo" aria-label="Cancelar la subida">${ico('cerrar')}</button><i class="hecho"></i></div>`);
  $('#bandeja').append(tarj);t0=Date.now();b0=0;hechos=0;malos=0;llevo=0;let ult=null,no=false;
  $('button',tarj).onclick=()=>{no=true;cola.length=0;if(activa){activa.fuera=1;activa.r&&activa.r.abort()}};
  while(cola.length){activa=cola.shift();$('.n',tarj).textContent=cola.length?`${activa.f.name} y ${cola.length} más`:activa.f.name;pinta(0);
    try{await uno(activa);hechos++;ult=activa}catch(e){if(e.cancelada)break;malos++;falla(e);if([401,403,503,507].includes(e.codigo)){cola.length=0;break}}
    llevo+=activa.f.size;alTerminar(activa)}
  activa=null;total=0;tarj.remove();if(ult)alTerminar(ult);
  if(no)dice(hechos?`Subida detenida: quedaron ${plural(hechos,'archivo')}`:'Subida cancelada');else if(hechos)dice(malos?`${plural(hechos,'archivo')} listos, ${malos} con falla`:hechos===1?'Archivo subido':`${plural(hechos,'archivo')} subidos`);
}
/** Lee carpetas completas cuando se arrastran a la ventana. */
export async function deArrastre(dt){
  const es=[...dt.items].map(i=>i.webkitGetAsEntry&&i.webkitGetAsEntry()).filter(Boolean);if(!es.length)return[...dt.files];const out=[];
  const ve=async(e,r)=>{if(e.isFile)out.push({archivo:await new Promise((s,n)=>e.file(s,n)),ruta:r});else{const l=e.createReader();let p;do{p=await new Promise((s,n)=>l.readEntries(s,n));for(const x of p)await ve(x,r?r+'/'+e.name:e.name)}while(p.length)}};
  for(const e of es)await ve(e,'');return out;
}
const vistas=new Map(),avisar=new Map();
let despierta=()=>{};export const siEspera=f=>despierta=f;
export const espera=(id,f)=>{if(id){avisar.set(id,f);despierta()}};
export function tareas(l){
  for(const t of l){let e=vistas.get(t.id);
    if(t.estado==='espera'||t.estado==='corre'){
      if(!e){e=nodo(h`<div class="fila"><div class="crece"><b class="corta" style="display:block">${t.titulo}</b><span class="m tenue chico num corta" style="display:block"></span></div><button class="redondo" aria-label="Cancelar">${ico('cerrar')}</button><i class="hecho"></i></div>`);$('button',e).onclick=()=>post('cancelar',{id:t.id}).catch(falla);vistas.set(t.id,e);$('#bandeja').append(e)}
      $('.m',e).textContent=t.estado==='espera'?'En espera':t.total?`${Math.min(100,Math.floor(t.hecho/t.total*100))}%  ${t.detalle}`:t.hecho?`${tam(t.hecho)}  ${t.detalle}`:t.detalle||'Preparando';$('.hecho',e).style.width=t.total?Math.min(100,t.hecho/t.total*100)+'%':'0';
    }else if(e||avisar.has(t.id)){if(e&&e!==1)e.remove();if(e!==1){vistas.set(t.id,1);const f=avisar.get(t.id);avisar.delete(t.id);if(t.estado==='error')dice(t.detalle);else if(t.estado==='lista'&&!(f&&f(t)))dice(`Listo: ${t.titulo.charAt(0).toLowerCase()+t.titulo.slice(1)}`);alTerminar({})}}
  }
  return l.some(t=>t.estado==='espera'||t.estado==='corre')||avisar.size>0;
}
