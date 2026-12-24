// Fotos y videos a pantalla completa, música y editor de texto.
import{$,$$,h,nodo,ico,url,mini,cara,figura,tam,dia,get,post,dice,intenta,pregunta,Nativo}from'./base.js';
let vis=null;
export const hayVisor=()=>!!vis, cierraVisor=()=>vis&&vis();
export function ver(l,i,ops={}){
  vis&&vis();const e=nodo(h`<div id="visor" role="dialog" aria-label="Visor"><header><button class="redondo" data-c aria-label="Cerrar">${ico('atras')}</button><span class="crece corta"></span><button class="redondo" data-b aria-label="Descargar">${ico('bajar')}</button><button class="redondo" data-m aria-label="Más opciones">${ico('puntos')}</button></header><div class="lona"></div><footer class="num"></footer></div>`);
  const lona=$('.lona',e);let z=1,px=0,py=0,med=null;
  const pone=()=>{if(med&&med.tagName==='IMG')med.style.transform=`translate(${px}px,${py}px) scale(${z})`};
  const va=n=>{if(n<0||n>=l.length)return;i=n;const x=l[i];z=1;px=py=0;lona.innerHTML='';$('header span',e).textContent=x.n;$('footer',e).textContent=[x.m&&dia(x.m),x.t&&tam(x.t),l.length>1&&`${i+1} de ${l.length}`].filter(Boolean).join(',  ');
    if(x.c==='video'){med=nodo(h`<video controls autoplay playsinline src="${url('archivo',{v:x.v,p:x.p})}"></video>`);med.onerror=()=>{lona.innerHTML='';lona.append(nodo(h`<div class="vacio" style="color:#c9ccf0"><h3 style="color:#fff">Este navegador no puede con ese formato</h3><p>Descárgalo y ábrelo con otro reproductor.</p></div>`))}}
    else if(/\.pdf$/i.test(x.n)){med=nodo(h`<iframe src="${url('archivo',{v:x.v,p:x.p})}" title="${x.n}"></iframe>`)}
    else{med=new Image();med.alt=x.n;med.src=mini(x,960);const g=new Image(),m=med,natural=/\.(jpe?g|png|webp|gif|bmp|avif|svg)$/i.test(x.n);if(natural){g.onload=()=>{if(med===m)m.src=g.src};g.src=url('archivo',{v:x.v,p:x.p});m.onerror=()=>{m.onerror=null;m.src=g.src}}if(l[i+1]&&l[i+1].c==='foto')new Image().src=mini(l[i+1],960)}
    lona.append(med);if(l.length>1&&matchMedia('(hover:hover)').matches){if(i)lona.append(lado('atras','left:10px',-1));if(i<l.length-1)lona.append(lado('sig','right:10px',1))}};
  const lado=(c,s,d)=>{const b=nodo(h`<button class="redondo lados" style="${s}" aria-label="${d<0?'Anterior':'Siguiente'}">${ico(c)}</button>`);b.onclick=()=>va(i+d);return b};
  const ps=new Map();let ini=null,ult=0;
  lona.onpointerdown=ev=>{if(!med||med.tagName!=='IMG'||ev.target.closest('button'))return;ps.set(ev.pointerId,[ev.clientX,ev.clientY]);lona.setPointerCapture(ev.pointerId);med.style.transition='none';const p=[...ps.values()];ini={x:ev.clientX,y:ev.clientY,px,py,z,d:p[1]?Math.hypot(p[0][0]-p[1][0],p[0][1]-p[1][1]):0}};
  lona.onpointermove=ev=>{if(!ps.has(ev.pointerId)||!ini)return;ps.set(ev.pointerId,[ev.clientX,ev.clientY]);const p=[...ps.values()];if(p[1]&&ini.d)z=Math.max(1,Math.min(6,ini.z*Math.hypot(p[0][0]-p[1][0],p[0][1]-p[1][1])/ini.d));else{px=ini.px+ev.clientX-ini.x;py=z>1||!l[1]?ini.py+ev.clientY-ini.y:0}pone()};
  lona.onpointerup=lona.onpointercancel=ev=>{if(!ps.delete(ev.pointerId)||ps.size)return;med.style.transition='';const dx=ev.clientX-ini.x,dy=ev.clientY-ini.y;if(z<=1){if(Math.abs(dx)>70&&Math.abs(dx)>Math.abs(dy)&&l[i+(dx<0?1:-1)])return va(i+(dx<0?1:-1));if(dy>130&&Math.abs(dy)>Math.abs(dx))return sale();px=py=0;pone()}
    if(Math.abs(dx)<8&&Math.abs(dy)<8){if(Date.now()-ult<300){z=z>1?1:2.6;px=py=0;pone();ult=0}else ult=Date.now()}};
  lona.onwheel=ev=>{if(med&&med.tagName==='IMG'){z=Math.max(1,Math.min(6,z*(ev.deltaY<0?1.2:.83)));if(z===1)px=py=0;pone()}};
  const tecla=ev=>{if($('.telon'))return;if(ev.key==='ArrowRight')va(i+1);else if(ev.key==='ArrowLeft')va(i-1);else if(ev.key==='Escape')sale();else return;ev.stopPropagation()};
  Nativo&&Nativo.tema&&Nativo.tema(true);const sale=vis=()=>{Nativo&&Nativo.tema&&Nativo.tema(document.documentElement.dataset.tema==='noche');removeEventListener('keydown',tecla,true);e.remove();vis=null};addEventListener('keydown',tecla,true);
  $('[data-c]',e).onclick=()=>history.state&&history.state.visor?history.back():sale();$('[data-b]',e).onclick=()=>bajar(l[i]);$('[data-m]',e).onclick=()=>ops.menu&&ops.menu(l[i],()=>{l.splice(i,1);l.length?va(Math.min(i,l.length-1)):sale()});
  if(!(history.state&&history.state.visor))history.pushState({visor:1},'');sonando()&&l[i].c==='video'&&son.pause();document.body.append(e);va(i);
}
export function bajar(x){const a=document.createElement('a');a.href=url('archivo',{v:x.v,p:x.p,bajar:1});a.download=x.n;document.body.append(a);a.click();a.remove()}

// ---- Música ----
const son=new Audio();son.preload='auto';let cola=[],pos=0,bar=null,alaz=false,avisar=()=>{};
export const sonando=()=>!!bar&&!son.paused, actual=()=>bar&&cola[pos], siSuena=f=>avisar=f;
const reloj=s=>isFinite(s)?`${Math.floor(s/60)}:${String(Math.floor(s%60)).padStart(2,'0')}`:'';
export const limpio=n=>n.replace(/\.[^.]+$/,'').replace(/_/g,' ');
export function tocar(l,i){cola=l;pos=i;
  if(!bar){bar=nodo(h`<section id="sonido" aria-label="Reproductor"><input class="avance" type="range" min="0" max="1000" value="0" aria-label="Posición"><span data-cara></span><div class="crece"><b class="n corta" style="display:block"></b><span class="m tenue chico num"></span></div><button class="redondo" data-a aria-label="Anterior">${ico('antes')}</button><button class="redondo" data-p aria-label="Reproducir o pausar"></button><button class="redondo" data-s aria-label="Siguiente">${ico('despues')}</button><button class="redondo" data-x aria-label="Cerrar el reproductor">${ico('cerrar')}</button></section>`);
    document.body.append(bar);document.documentElement.style.setProperty('--barra','62px');$('[data-a]',bar).onclick=()=>son.currentTime>4?son.currentTime=0:salta(-1);$('[data-s]',bar).onclick=()=>salta(1);$('[data-p]',bar).onclick=()=>son.paused?son.play():son.pause();$('[data-x]',bar).onclick=calla;$('.avance',bar).oninput=e=>{if(son.duration)son.currentTime=e.target.value/1000*son.duration}}
  suena()}
function suena(){const x=cola[pos];son.src=url('archivo',{v:x.v,p:x.p});son.play().catch(()=>{});$('.n',bar).textContent=limpio(x.n);$('[data-cara]',bar).innerHTML=cara(x);
  if('mediaSession'in navigator){navigator.mediaSession.metadata=new MediaMetadata({title:limpio(x.n),artist:'Nimbo',artwork:[{src:mini(x,500)}]});for(const[k,f]of[['play',()=>son.play()],['pause',()=>son.pause()],['nexttrack',()=>salta(1)],['previoustrack',()=>salta(-1)]])try{navigator.mediaSession.setActionHandler(k,f)}catch(e){}}avisar()}
const salta=d=>{const n=pos+d;if(n<0)return son.currentTime=0;if(n>=cola.length)return son.pause();pos=n;suena()};
export function calla(){son.pause();son.removeAttribute('src');bar&&bar.remove();bar=null;document.documentElement.style.setProperty('--barra','0px');avisar()}
son.onended=()=>salta(1);son.onplay=son.onpause=()=>{if(bar)$('[data-p]',bar).innerHTML=ico(son.paused?'play':'pausa')};son.onerror=()=>{if(bar&&son.getAttribute('src'))dice('Este formato no se puede reproducir aquí')};
son.ontimeupdate=()=>{if(!bar)return;const a=$('.avance',bar),v=son.currentTime/(son.duration||1);a.value=v*1000;a.style.setProperty('--va',v*100+'%');$('.m',bar).textContent=`${reloj(son.currentTime)} / ${reloj(son.duration)}`};

// ---- Editor ----
let ed=null;export const hayEditor=()=>!!ed;export const cierraEditor=()=>ed&&ed();
export const editar=intenta(async(x,lectura)=>{
  const d=await get('texto',{v:x.v,p:x.p});let m=d.m,sucio=false;const crlf=d.texto.includes('\r\n');
  const e=nodo(h`<div class="editor"><header><button class="redondo" data-c aria-label="Cerrar">${ico('atras')}</button><b class="crece corta">${x.n}</b><button class="redondo" data-f aria-label="Buscar en el texto">${ico('buscar')}</button>${lectura?'':h`<button class="boton fuerte" data-g disabled>Guardar</button>`}</header><div class="hojas"><pre aria-hidden="true"></pre><textarea spellcheck="false" autocapitalize="off" autocomplete="off" aria-label="Contenido" ${lectura?'readonly':''}></textarea></div></div>`);
  const t=$('textarea',e),n=$('pre',e),g=$('[data-g]',e);t.value=d.texto;let filas=0;
  const cuenta=()=>{const k=t.value.split('\n').length;if(k!==filas){filas=k;n.textContent=Array.from({length:k},(_,i)=>i+1).join('\n')}};cuenta();
  t.onscroll=()=>n.scrollTop=t.scrollTop;t.oninput=()=>{sucio=true;if(g)g.disabled=false;cuenta()};
  const guarda=intenta(async()=>{const tx=crlf?t.value.replace(/\n/g,'\r\n'):t.value;let r;try{r=await post('texto',{v:x.v,p:x.p,texto:tx,m,latin:d.latin})}catch(er){if(er.clase!=='cambio')throw er;if(!await pregunta({titulo:'El archivo cambió',texto:'Alguien lo modificó desde otro dispositivo mientras lo editabas. Si guardas, se queda tu versión.',boton:'Guardar la mía'}))return;r=await post('texto',{v:x.v,p:x.p,texto:tx,m:0,latin:d.latin})}m=r.m;sucio=false;g.disabled=true;dice('Guardado')});
  if(g)g.onclick=guarda;t.onkeydown=ev=>{if((ev.ctrlKey||ev.metaKey)&&ev.key==='s'){ev.preventDefault();if(g)guarda()}else if(ev.key==='Tab'&&!lectura){ev.preventDefault();t.setRangeText('\t',t.selectionStart,t.selectionEnd,'end');t.oninput()}};
  let q='';$('[data-f]',e).onclick=async()=>{const r=await pregunta({titulo:'Buscar en el texto',campo:'Texto',valor:q,boton:'Buscar siguiente'});if(!r)return;q=r;const b=t.value.toLowerCase();let i=b.indexOf(q.toLowerCase(),t.selectionEnd);if(i<0)i=b.indexOf(q.toLowerCase());if(i<0)return dice('No aparece');t.focus();t.setSelectionRange(i,i+q.length);t.scrollTop=(t.value.slice(0,i).split('\n').length-4)*21.6};
  ed=async()=>{if(sucio&&!await pregunta({titulo:'¿Salir sin guardar?',texto:'Se pierden los cambios que hiciste.',boton:'Salir sin guardar',mal:1}))return;e.remove();ed=null};$('[data-c]',e).onclick=()=>ed();document.body.append(e);if(!lectura&&matchMedia('(hover:hover)').matches)t.focus();
});
