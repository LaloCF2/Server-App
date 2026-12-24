// Piezas comunes: textos seguros, iconos, dibujos de los discos, hojas y avisos.
export const $=(s,e=document)=>e.querySelector(s), $$=(s,e=document)=>[...e.querySelectorAll(s)];
class Crudo{constructor(s){this.s=s}toString(){return this.s}}
export const crudo=s=>new Crudo(s);
const esc=v=>v==null||v===false?'':v instanceof Crudo?v.s:Array.isArray(v)?v.map(esc).join(''):String(v).replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
/** Plantilla que escapa todo lo que se le mete: un archivo con nombre raro nunca se vuelve código. */
export const h=(t,...v)=>new Crudo(t.reduce((a,s,i)=>a+s+(i<v.length?esc(v[i]):''),''));
export const pon=(e,x)=>{e.innerHTML=String(x);return e};
export const nodo=x=>{const t=document.createElement('template');t.innerHTML=String(x).trim();return t.content.firstElementChild};

const I={
inicio:'M4 11.500 12 5l8 6.500V19a1 1 0 0 1-1 1h-4.500v-5h-5v5H5a1 1 0 0 1-1-1z',carpeta:'M3.500 7a1.500 1.500 0 0 1 1.500-1.500h4l2 2.500h8A1.500 1.500 0 0 1 20.500 9.500V17a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 17z',
foto:'M4.500 5h15a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-15a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 16l5-5 4.500 4.500L16 13l4 3.500M15.500 9h.01',musica:'M9 18V6l10-2v12M9 18a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM19 16a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z',
herr:'M4 7h9M17 7h3M4 17h3M11 17h9M15 7m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0M9 17m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',ajustes:'M10.58 5.86L10.64 3.41L13.36 3.41L13.42 5.86L15.34 6.66L17.11 4.96L19.04 6.89L17.34 8.66L18.14 10.58L20.59 10.64L20.59 13.36L18.14 13.42L17.34 15.34L19.04 17.11L17.11 19.04L15.34 17.34L13.42 18.14L13.36 20.59L10.64 20.59L10.58 18.14L8.66 17.34L6.89 19.04L4.96 17.11L6.66 15.34L5.86 13.42L3.41 13.36L3.41 10.64L5.86 10.58L6.66 8.66L4.96 6.89L6.89 4.96L8.66 6.66zM12 9.300a2.700 2.700 0 1 0 0 5.400 2.700 2.700 0 0 0 0-5.400z',
buscar:'M11 4.500a6.500 6.500 0 1 0 0 13 6.500 6.500 0 0 0 0-13zM16 16l4 4',atras:'M15 5l-7 7 7 7',sig:'M9 5l7 7-7 7',mas:'M12 5v14M5 12h14',cerrar:'M6 6l12 12M18 6L6 18',puntos:'M12 5.500h.01M12 12h.01M12 18.500h.01',ok:'M5 12.500l4.500 4.500L19 7.500',
subir:'M12 16V5M7.500 9.500L12 5l4.500 4.500M5 19.500h14',bajar:'M12 5v11M7.500 11.500L12 16l4.500-4.500M5 19.500h14',nueva:'M3.500 7A1.500 1.500 0 0 1 5 5.500h4l2 2.500h8A1.500 1.500 0 0 1 20.500 9.500V17a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 17zM12 11v5M9.500 13.500h5',
basura:'M5 7h14M10 7V5h4v2M7 7l.8 12h8.400L17 7M10.500 11v4.500M13.500 11v4.500',lapiz:'M5 19l1-4L16 5l3 3L9 18zM14 7l3 3',mover:'M3.500 7A1.500 1.500 0 0 1 5 5.500h4l2 2.500h8A1.500 1.500 0 0 1 20.500 9.500V17a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 17zM8.500 13.500h6M12.500 11l2.500 2.500-2.500 2.500',copiar:'M9 9h10v10H9zM15 9V5H5v10h4',
estrella:'M12 4.500l2.300 4.800 5.200.7-3.800 3.600.9 5.200L12 16.300 7.400 18.800l.9-5.200L4.500 10l5.200-.7z',zip:'M6 4h12v16H6zM12 4v2M12 8v2M12 12v2M10.500 14.500h3v3h-3z',info:'M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 11v5M12 8h.01',enlace:'M10 14l4-4M9 11l-2.500 2.500a3 3 0 0 0 4 4L13 15M15 13l2.500-2.500a3 3 0 0 0-4-4L11 9',
nota:'M6 4.500h9l3.500 3.500V19a.5.5 0 0 1-.5.5H6a.5.5 0 0 1-.5-.5V5a.5.5 0 0 1 .5-.5zM8.500 11h7M8.500 14.500h5',rayo:'M13 3.500L5.500 13.500H11l-.8 7L18.500 10H13z',gemelos:'M8.500 4.500h11v11h-11zM4.500 8.500v11h11',disco:'M5 5h14v14H5zM5 14.500h14M8 17h.01',ordenar:'M5 6h14M5 12h9M5 18h5',reloj:'M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 8v4.500l3 1.500',
llave:'M8 11.500a3.500 3.500 0 1 0 0 7 3.500 3.500 0 0 0 0-7zM10.500 12.500L19 4M16 7l2.500 2.500',mudar:'M4 8h14M14.500 4.500L18 8l-3.500 3.500M20 16H6M9.500 12.500L6 16l3.500 3.500',pulso:'M3.500 12H8l2.500-6 3.500 12 2.500-6h4',mundo:'M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM4 12h16M12 4c3 3 3 13 0 16M12 4c-3 3-3 13 0 16',lista:'M9 6.500h11M9 12h11M9 17.500h11M4.500 6.500h.01M4.500 12h.01M4.500 17.500h.01',cuadros:'M5 5h5v5H5zM14 5h5v5h-5zM5 14h5v5H5zM14 14h5v5h-5z',
play:'M8 5.500v13l10.500-6.500z',pausa:'M8.500 6v12M15.500 6v12',antes:'M18 6v12l-9-6zM6 6v12',despues:'M6 6v12l9-6zM18 6v12',salir:'M14 5H6v14h8M11 12h9M17 9l3 3-3 3',tel:'M8 3.500h8a1 1 0 0 1 1 1v15a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1v-15a1 1 0 0 1 1-1zM11 17.500h2',tablet:'M5.500 3.500h13a1 1 0 0 1 1 1v15a1 1 0 0 1-1 1h-13a1 1 0 0 1-1-1v-15a1 1 0 0 1 1-1zM11 17.500h2',compu:'M4.500 5h15v10h-15zM2.500 19h19',guardar:'M5 5h11l3 3v11H5zM8 5v4h6V5M8 19v-5h8v5',ajustar:'M12 4v16M12 4a8 8 0 0 1 0 16',candado:'M6 11h12v8.500H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3',album:'M7 4.500h10M5 7.500h14M4.500 10.500h15a.5.5 0 0 1 .5.5v8a.5.5 0 0 1-.5.5h-15a.5.5 0 0 1-.5-.5v-8a.5.5 0 0 1 .5-.5zM8 17l2.500-3 2 2 1.500-1.500 2 2.500',escudo:'M12 3.500l7 2.500v5.500c0 4.500-3 7.500-7 9-4-1.500-7-4.500-7-9V6zM12 10.500a1.500 1.500 0 1 0 0 .01M12 12v3',pincel:'M19.500 4.500c-4 1-8.500 5-10 8.500l2 2c3.500-1.500 7-6.500 8-10.500zM8.500 14c-2.500 0-3 2-3 3.500 0 1-.5 1.500-1.500 2 3 .5 6.500 0 6.500-3.500z',escoba:'M14.500 9.500L20 4M10 8l6 6c-1 3-4 5.500-7 6l-5-5c.5-3 3-6 6-7zM7 14.500l2.500 2.500',qr:'M4.500 4.500h5.500v5.500H4.500zM14 4.500h5.500v5.500H14zM4.500 14h5.500v5.500H4.500zM14 14h2v2h-2zM17.500 17.500h2v2h-2zM17.500 14h2M14 19.500h1.500',check:'M4.500 6.500l1.500 1.500 2.500-3M4.500 13l1.500 1.500 2.500-3M4.500 19.500L6 21l2.500-3M12 7h8M12 13.500h8M12 20h8',enviar:'M20 4L10.500 13.500M20 4l-6 16-3.500-6.500L4 10z',gota:'M12 4c3.500 4 6 6.800 6 10a6 6 0 0 1-12 0c0-3.200 2.500-6 6-10zM9 14.500a3 3 0 0 0 3 3',girar:'M19 12a7 7 0 1 1-2.500-5.400M17 3v4h-4',voltear:'M12 4v16M9 7L4 17h5zM15 7l5 10h-5z',recortar:'M7 3v14h14M3 7h14v14',sol:'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 3v1.500M12 19.500V21M3 12h1.500M19.500 12H21M5.600 5.600l1 1M17.400 17.400l1 1M18.400 5.600l-1 1M6.600 17.400l-1 1',tamano:'M4 14v6h6M20 10V4h-6M4 20l7-7M20 4l-7 7',peli:'M4.500 5h15v14h-15zM8.500 5v14M15.500 5v14M4.500 9.500h4M4.500 14.500h4M15.500 9.500h4M15.500 14.500h4',luna:'M19 14.500A7.500 7.500 0 0 1 9.500 5a7.500 7.500 0 1 0 9.500 9.500z',ojo:'M3 12c2.500-4 5.500-6 9-6s6.500 2 9 6c-2.500 4-5.500 6-9 6s-6.500-2-9-6zM12 9.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5',historia:'M5 12a7 7 0 1 1 2 5M5 6.500V12h5M12 8.500V12l2.500 2',azar:'M4 7h3.500c5 0 4 10 9 10H20M4 17h3.500c1.700 0 2.700-1.200 3.500-2.700M13.500 9.200c.8-1.300 1.700-2.200 3-2.200H20M17.500 4.500L20 7l-2.500 2.500M17.500 14.500L20 17l-2.500 2.500',repetir:'M5 12a7 7 0 0 1 12-5l2 2M19 5v4h-4M19 12a7 7 0 0 1-12 5l-2-2M5 19v-4h4'};
export const ico=n=>crudo(`<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="${I[n]||I.info}"/></svg>`);
export const icoEquipo=t=>ico(t==='tablet'?'tablet':t==='compu'?'compu':'tel');

export const CLASES={foto:'Fotos',video:'Videos',musica:'Música',doc:'Documentos',codigo:'Código',zip:'Comprimidos',app:'Aplicaciones',otro:'Otros'};
const ext=n=>{const i=n.lastIndexOf('.');return i>0?n.slice(i+1).toUpperCase().slice(0,4):''};
/** Hoja de papel con esquina de color y su extensión; o carpeta. */
export const figura=(c,n='',k='')=>c==='carpeta'
 ?h`<svg viewBox="0 0 40 44" aria-hidden="true"><path d="M3 11a4 4 0 0 1 4-4h8l4 5h14a4 4 0 0 1 4 4v2H3z" fill="var(--${CLASES[k]?k:'anil'})"/>${CLASES[k]?crudo('<path d="M3 11a4 4 0 0 1 4-4h8l4 5h14a4 4 0 0 1 4 4v2H3z" fill="rgba(0,0,0,.28)"/>'):''}<path d="M3 17h34v16a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4z" fill="var(--${CLASES[k]?k:'carpeta'})"/></svg>`
 :h`<svg viewBox="0 0 40 44" aria-hidden="true"><path d="M6 4h19l10 10v24a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z" fill="var(--${CLASES[c]?c:'otro'})"/><path d="M25 4l10 10H25z" fill="rgba(255,255,255,.5)"/><text x="19" y="32.500" text-anchor="middle" font-family="Gabarito,sans-serif" font-weight="800" font-size="${ext(n).length>3?9.5:11.5}" fill="#fff">${ext(n)}</text></svg>`;

let nd=0;
const FORMAS={
nube:{c:'M35 146a27 27 0 0 1-6-53.300A33 33 0 0 1 93 85a31 31 0 0 1 8 61z',a:58},
usb:{c:'M33 62h54a7 7 0 0 1 7 7v70a7 7 0 0 1-7 7H33a7 7 0 0 1-7-7V69a7 7 0 0 1 7-7z',a:62,d:'<path class="cuerpo" d="M40 28h40v34H40z"/><path class="solido" d="M48 38h8v10h-8zM64 38h8v10h-8z"/>'},
sd:{c:'M30 36h40l22 22v81a7 7 0 0 1-7 7H30a7 7 0 0 1-7-7V43a7 7 0 0 1 7-7z',a:36,d:'<path class="det" d="M35 46v14M46 46v14M57 46v14M68 48v12"/>'},
disco:{c:'M25 28h70a9 9 0 0 1 9 9v100a9 9 0 0 1-9 9H25a9 9 0 0 1-9-9V37a9 9 0 0 1 9-9z',a:28,d:'<path class="det" d="M34 42h20"/><circle cx="87" cy="42" r="3.500" fill="var(--bien)"/>'},
equipo:{c:'M36 26h48a9 9 0 0 1 9 9v102a9 9 0 0 1-9 9H36a9 9 0 0 1-9-9V35a9 9 0 0 1 9-9z',a:26,d:'<path class="det" d="M53 35h14"/>'},
compu:{c:'M22 60h76a5 5 0 0 1 5 5v56H17V65a5 5 0 0 1 5-5z',a:60,d:'<path class="cuerpo" d="M8 122h104l-6 24H14z" /><path class="det" d="M48 134h24"/>',t:121},
};
/** El disco dibujado con lo que guarda adentro: cada franja es un tipo de archivo, a su tamaño real. */
export function dibujo(d,quieto){
  const f=FORMAS[d.tipo]||FORMAS.disco,id='k'+(++nd),piso=f.t||146,alto=piso-f.a;let y=piso,cs='';
  if(d.total){
    const usado=d.total-d.libre,cl=Object.entries(d.clases||{}).sort((a,b)=>b[1]-a[1]);let sum=cl.reduce((s,x)=>s+x[1],0);
    const capas=cl.map(([c,t])=>[`var(--${c})`,t]);if(d.tipo!=='nube'&&usado>sum)capas.unshift(['var(--linea)',usado-sum]);
    // "Mi nube" comparte disco con el teléfono: su nivel se mide contra lo que tiene más lo que le queda libre.
    const tope=d.tipo==='nube'?sum+d.libre:d.total;
    for(const[c,t]of capas){const p=t/tope*alto;if(p<.4&&(d.tipo!=='nube'||t<1e4))continue;const q=Math.max(p,3);y-=q;cs+=`<rect x="0" y="${y.toFixed(1)}" width="120" height="${(q+.6).toFixed(1)}" fill="${c}"/>`}
  }
  return crudo(`<svg class="d" viewBox="0 0 120 150" aria-hidden="true">${f.d&&d.tipo==='usb'?f.d:''}<path class="cuerpo" d="${f.c}"/><clipPath id="${id}"><path d="${f.c}"/></clipPath><g clip-path="url(#${id})"><g class="capas"${quieto?' style="animation:none"':''}>${cs}</g></g><path class="cuerpo" style="fill:none" d="${f.c}"/>${f.d&&d.tipo!=='usb'?f.d:''}</svg>`);
}

export const tam=b=>{b=+b||0;const u=['B','KB','MB','GB','TB'];let i=0;while(b>=1000&&i<4){b/=1024;i++}return(i&&b<10?b.toFixed(1):Math.round(b))+' '+u[i]};
export const hace=f=>{const s=(Date.now()-f)/1000;if(!f)return'nunca';if(s<60)return'ahora';if(s<3600)return`hace ${Math.floor(s/60)} min`;if(s<86400)return`hace ${Math.floor(s/3600)} h`;if(s<172800)return'ayer';if(s<604800)return`hace ${Math.floor(s/86400)} días`;return dia(f)};
export const dia=f=>new Date(f).toLocaleDateString('es-MX',{day:'numeric',month:'short',year:'numeric'});
export const plural=(n,a,b)=>`${n.toLocaleString('es-MX')} ${n===1?a:b||a+'s'}`;

// ---- Pedir cosas a la nube ----
export class Falla extends Error{constructor(m,c,k){super(m);this.codigo=c;this.clase=k}}
let alPerder=()=>{};export const siPierde=f=>alPerder=f;
async function pedir(m,r,q,cuerpo){
  const u='/api/'+r+(q?'?'+new URLSearchParams(q):'');let x;
  try{x=await fetch(u,{method:m,headers:m==='GET'?{}:{'X-Nimbo':'1','Content-Type':'application/json'},body:cuerpo?JSON.stringify(cuerpo):undefined,credentials:'same-origin'})}
  catch(e){throw new Falla('No hay conexión con tu nube',0,'red')}
  const j=await x.json().catch(()=>({}));
  if(!x.ok){const f=new Falla(j.error||'Algo falló',x.status,j.clase);if(['entrar','mudada','modo','espera'].includes(f.clase)&&r!=='entrar')alPerder(f);throw f}
  return j;
}
export const get=(r,q)=>pedir('GET',r,q), post=(r,c={})=>pedir('POST',r,null,c);
export const url=(r,q)=>'/api/'+r+'?'+new URLSearchParams(q);
export const fuente=x=>x.u||url('archivo',{v:x.v,p:x.p});
export const mini=(x,s=1)=>x.mu||url('mini',{v:x.v,p:x.p,s,...(x.m?{m:x.m}:{})});
export const conMini=c=>c==='foto'||c==='video'||c==='musica'||c==='app';
export const cara=(x,grande)=>h`<span class="cara">${figura(x.d?'carpeta':x.c,x.n,x.k)}${!x.d&&(conMini(x.c)||/\.pdf$/i.test(x.n))?h`<img loading="lazy" decoding="async" alt="" src="${mini(x,grande?500:1)}">`:''}<span class="palomita">${ico('ok')}</span></span>`;
// las miniaturas aparecen suaves; las que no existen se quitan y queda el dibujo
document.addEventListener('load',e=>{if(e.target.tagName==='IMG')e.target.classList.add('ya')},true);
document.addEventListener('error',e=>{if(e.target.tagName==='IMG'&&e.target.closest('.cara,.rejilla'))e.target.remove()},true);

// ---- Avisos ----
export function dice(t,boton,f){
  const b=$('#bandeja');$$('.dice',b).forEach(x=>x.remove());
  const e=nodo(h`<div class="dice"><span class="crece">${t}</span>${boton?h`<button>${boton}</button>`:''}</div>`);
  if(boton)$('button',e).onclick=()=>{e.remove();f()};b.append(e);setTimeout(()=>e.remove(),boton?7000:3800);
}
export const falla=e=>{if(e&&e.message)dice(e.message)};
export const intenta=f=>async(...a)=>{try{return await f(...a)}catch(e){if(!['entrar','mudada','modo'].includes(e.clase))falla(e);if(!(e instanceof Falla))console.error(e)}};

// ---- Hojas ----
// Dónde estaba el ratón: en computadora los menús salen ahí mismo y no al centro.
let raton=null;const apunta=e=>{raton=e.pointerType==='mouse'||e.type==='contextmenu'&&matchMedia('(hover:hover)').matches?{x:e.clientX,y:e.clientY,f:Date.now()}:null};
addEventListener('pointerdown',apunta,true);addEventListener('contextmenu',apunta,true);
function globo(titulo,ops){
  const g=nodo(h`<div class="globo" role="menu" aria-label="${titulo}"><h2 class="corta">${titulo}</h2>${lineas(ops)}</div>`),antes=document.activeElement;let ido=false;
  const x={e:g,cerrar(){if(ido)return;ido=true;abiertas.splice(abiertas.indexOf(x),1);removeEventListener('pointerdown',fuera,true);g.remove();antes&&antes.focus&&antes.focus({preventScroll:true})}},fuera=e=>{if(!g.contains(e.target)){x.cerrar();if(e.target.closest&&e.target.closest('.lista,.cuadros,.repisa'))e.stopPropagation()}};
  abiertas.push(x);document.body.append(g);const w=g.offsetWidth,a=g.offsetHeight,iz=raton.x+w>innerWidth-10,ar=raton.y+a>innerHeight-10;g.style.left=Math.max(10,iz?raton.x-w:raton.x)+'px';g.style.top=Math.max(10,ar?Math.min(raton.y,innerHeight-10)-a:raton.y)+'px';g.style.setProperty('--ox',iz?'100%':'0');g.style.setProperty('--oy',ar?'100%':'0');
  g.onkeydown=e=>{const b=$$('button',g),i=b.indexOf(document.activeElement);if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();e.stopPropagation();b[(i+(e.key==='ArrowDown'?1:-1)+b.length)%b.length].focus()}};setTimeout(()=>addEventListener('pointerdown',fuera,true));$('button',g).focus({preventScroll:true});return x}
const lineas=ops=>h`<ul class="menu">${ops.map((o,i)=>h`<li><button data-i="${i}" class="${o.mal?'peligro':''}">${o.pinta||ico(o.i)}<span class="crece">${o.t}</span>${o.si!=null?h`<input type="checkbox" class="sw" tabindex="-1" ${o.si?crudo('checked'):''}>`:''}</button></li>`)}</ul>`;
/** En el teléfono, la hoja se cierra arrastrándola hacia abajo. */
function arrastrable(t,x){const c=$('.hoja',t),a=$('header',c);let y0=null,d=0;a.onpointerdown=e=>{if(e.target.closest('button')||matchMedia('(min-width:900px)').matches)return;y0=e.clientY;d=0;a.setPointerCapture(e.pointerId);c.style.transition='none';c.style.animation='none'};a.onpointermove=e=>{if(y0==null)return;d=Math.max(0,e.clientY-y0);c.style.transform=`translateY(${d}px)`};a.onpointerup=a.onpointercancel=()=>{if(y0==null)return;y0=null;if(d>110)return x.cerrar();c.style.transition='transform .3s var(--curva)';c.style.transform=''}}
const abiertas=[];
export function hoja({titulo,cuerpo,pie,cara:c,alCerrar}){
  const t=nodo(h`<div class="telon"><section class="hoja" role="dialog" aria-modal="true" aria-label="${titulo}"><header>${c||''}<h2>${titulo}</h2><button class="redondo" data-x aria-label="Cerrar">${ico('cerrar')}</button></header><div class="dentro">${cuerpo}</div>${pie?h`<footer>${pie}</footer>`:''}</section></div>`);
  const antes=document.activeElement;let ida=false;
  const x={e:t,cerrar(){if(ida)return;ida=true;abiertas.splice(abiertas.indexOf(x),1);t.classList.add('va');setTimeout(()=>t.remove(),200);antes&&antes.focus&&antes.focus({preventScroll:true});alCerrar&&alCerrar()}};
  t.onclick=e=>{if(e.target===t||e.target.closest('[data-x]'))x.cerrar()};
  abiertas.push(x);document.body.append(t);arrastrable(t,x);const foco=$('[autofocus]',t);if(foco){foco.focus();foco.select&&foco.select()}else $('[data-x]',t).focus({preventScroll:true});
  return x;
}
export const hayHoja=()=>abiertas.length>0, cierraHoja=()=>abiertas.length&&abiertas[abiertas.length-1].cerrar();
export const cierraTodas=()=>[...abiertas].forEach(x=>x.cerrar());
export function menu(titulo,ops,cara){
  ops=ops.filter(Boolean);
  const x=raton&&Date.now()-raton.f<900&&innerWidth>=900?globo(titulo,ops):hoja({titulo,cara,cuerpo:lineas(ops)});
  $$('[data-i]',x.e).forEach(b=>b.onclick=()=>{x.cerrar();intenta(ops[b.dataset.i].f)()});return x;
}
export function pregunta({titulo,texto='',campo,valor='',boton='Aceptar',mal,tipo='text',pista=''}){
  return new Promise(r=>{let ok=null;
    const x=hoja({titulo,cuerpo:h`${texto?h`<p class="tenue" style="margin-bottom:16px">${texto}</p>`:''}${campo?h`<label class="campo"><span>${campo}</span><input type="${tipo}" autofocus autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="${pista}" value="${valor}"></label>`:''}`,
      pie:h`<button class="boton" data-x>Cancelar</button><button class="boton ${mal?'peligro':'fuerte'}" data-ok>${boton}</button>`,alCerrar:()=>r(ok)});
    const i=$('input',x.e),listo=()=>{if(i&&!i.value.trim())return i.focus();ok=i?i.value:true;x.cerrar()};
    $('[data-ok]',x.e).onclick=listo;if(i){i.onkeydown=e=>{if(e.key==='Enter'){e.preventDefault();listo()}};if(campo==='Nombre'){const p=valor.lastIndexOf('.');if(p>0)i.setSelectionRange(0,p)}}
  });
}
export const vacio=(i,t,p,b)=>h`<div class="vacio">${ico(i)}<h3>${t}</h3><p>${p}</p>${b||''}</div>`;
export async function copiarTexto(t){try{await navigator.clipboard.writeText(t)}catch(e){const a=document.createElement('textarea');a.value=t;document.body.append(a);a.select();document.execCommand('copy');a.remove()}dice('Copiado')}
export const Nativo=window.Nativo||null;
