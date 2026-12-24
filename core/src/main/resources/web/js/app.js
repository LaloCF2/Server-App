import{$,$$,h,crudo,pon,nodo,ico,icoEquipo,CLASES,figura,dibujo,tam,hace,dia,plural,get,post,url,mini,cara,siPierde,dice,falla,intenta,hoja,hayHoja,cierraHoja,cierraTodas,menu,pregunta,vacio,copiarTexto,Nativo}from'./base.js';
import*as S from'./subidas.js';import*as V from'./visor.js';import{herramienta,HERR,conectarOtro}from'./herramientas.js';import{rapido,recibe,mandar,elegirAlbum,aBoveda,colorCarpeta,editarFoto,verSprites,subtitulos,albumes}from'./extras.js';import{local}from'./local.js';

export const est={yo:{},inicio:null,orden:leerLocal('orden','n'),cuadros:leerLocal('vista','')==='cuadros'};
function leerLocal(k,d){try{return localStorage.getItem(k)||d}catch(e){return d}}
export function guardaLocal(k,v){try{localStorage.setItem(k,v)}catch(e){}}
let main,turno=0,aqui=null,sel=new Map(),datos=[];
export const pinta=x=>pon(main,x);export const principal=()=>main;
export const cab=(t,atras,extra)=>h`<div class="cab">${atras?h`<button class="redondo" data-atras aria-label="Atrás" style="margin-left:-10px">${ico('atras')}</button>`:''}<h1 class="corta" style="padding:.1em 0">${t}</h1>${extra||''}</div>`;
export const ir=r=>{location.hash=r};
export const rutaA=(v,p)=>'#/a/'+encodeURIComponent(v)+(p||'/').split('/').map(encodeURIComponent).join('/');
const padre=p=>p.slice(0,p.lastIndexOf('/'))||'/';
const une=(p,n)=>(p==='/'?'':p)+'/'+n;

// ---- Armazón ----
const RIEL=[['','inicio','Inicio'],['archivos','carpeta','Archivos'],['fotos','foto','Fotos'],['musica','musica','Música'],['herramientas','herr','Herramientas']];
function armazon(){
  pon($('#todo'),h`<div id="marco"><nav id="riel" aria-label="Secciones"><i class="pastilla"></i><div class="marca"><img src="/icono.svg" width="34" height="34" alt="">Nimbo</div><button class="busca" data-rapido>${ico('buscar')}<span>Buscar</span><kbd>Ctrl K</kbd></button>${RIEL.map(([r,i,t])=>h`<a href="#/${r}" data-r="${r}"><span class="brillo">${[0,1,2,3,4,5,6,7].map(n=>h`<i style="--i:${n}"></i>`)}</span>${ico(i)}<span>${t}</span></a>`)}<button class="vive" data-vive></button></nav><main></main></div><div id="selec" role="toolbar" aria-label="Archivos elegidos"></div>`);
  main=$('main');$('[data-vive]').onclick=()=>ir('#/h/mudanza');$('[data-rapido]').onclick=rapido;jalar();
}
const vive=()=>{const d=est.inicio;if(!d)return'';const r=d.relevos.filter(x=>Date.now()-x.visto<180000),v=d.relevos.length;
  return h`${icoEquipo(d.tipoEquipo)}<span class="crece"><b style="display:block">Vive en ${d.equipo}</b><span class="tenue chico">${r.length?r[0].alDia?`${r[0].nombre} está de relevo, al día ${hace(r[0].alDia)}`:`${r[0].nombre} está copiando tu nube`:v?`${d.relevos[0].nombre} no se ve desde ${hace(d.relevos[0].visto)}`:'Sin dispositivo de relevo'}</span></span>`};

// ---- Inicio ----
async function vInicio(){
  const mio=++turno;const[d,hy]=await Promise.all([get('inicio'),get('hoy').catch(()=>({hay:[]}))]);est.inicio=d;const hoy=hy.hay;if(mio!==turno)return;
  const discos=d.discos.map(x=>h`<li><button class="pieza ${x.conectado?'':'ido'}" data-d="${x.id}">${dibujo(x,est.vista)}<span class="pie"><b class="corta">${x.nombre}</b><small class="num">${x.conectado?h`${tam(x.libre)} libres<br>de ${tam(x.total)}`:'Desconectado'}</small></span></button></li>`);
  const nuevos=d.nuevos.map((x,i)=>h`<li><button class="pieza nuevo" data-nuevo="${i}">${dibujo(x)}<span class="pie"><b>${x.nombre}</b><small class="num">${tam(x.total)}</small></span></button></li>`);
  pinta(h`${cab(d.nombre,0,h`<button class="redondo" data-busca aria-label="Buscar">${ico('buscar')}</button><button class="redondo" data-ajustes aria-label="Ajustes">${ico('ajustes')}</button>`)}
  ${d.aviso?h`<div class="aviso">${ico('info')}<span class="crece">${d.aviso}. Ciérrala y vuelve a abrir Nimbo.</span></div>`:''}
  ${d.atrasado?h`<div class="aviso">${ico('mudar')}<span class="crece">Uno de tus discos trae una versión más nueva de esta nube, usada en ${d.atrasado.equipo} ${hace(d.atrasado.fecha)}.</span>${est.yo.tipo==='local'?h`<button class="boton" data-atrasado>Retomarla</button>`:''}</div>`:''}
  <div class="repisa ${est.vista?'ya':''}"><ul>${discos.slice(0,1)}${nuevos}${discos.slice(1)}</ul></div>
  <div class="dos"><div><button class="vive" data-vive2>${vive()}${ico('sig')}</button>
  <div class="acciones">${[['subir','Subir archivos','--acento',()=>elegir('nube','/')],['foto','Subir fotos','--video',()=>elegir('nube','/Fotos','image/*,video/*')],['nota','Portapapeles','--musica',()=>ir('#/h/notas')],['tel','Conectar otro dispositivo','--doc',conectarOtro]].map(([i,t,c],k)=>h`<button data-ac="${k}"><span style="background:var(${c})">${ico(i)}</span><span>${t}</span></button>`)}</div>
  ${d.favoritos.length?h`<div class="seccion"><h2>Favoritos</h2></div><div class="tira">${d.favoritos.map((x,i)=>h`<button class="carta" data-f="${i}" ${x.hay?'':crudo('style="opacity:.5"')}>${cara(x,1)}<span class="n">${x.n}</span></button>`)}</div>`:''}
  ${d.recientes.length?h`<div class="seccion"><h2>Lo último que abriste</h2></div><div class="tira">${d.recientes.map((x,i)=>h`<button class="carta" data-re="${i}">${cara(x,1)}<span class="n">${x.n}</span></button>`)}</div>`:''}
  ${hoy.length?h`<div class="seccion"><h2>Un día como hoy</h2></div><div class="rejilla" data-hoy>${hoy.slice(0,6).map(teja)}</div>`:''}
  ${d.nuevas.length?h`<div class="seccion"><h2>Fotos y videos</h2><a href="#/fotos">Ver todo</a></div><div class="rejilla" data-nuevas>${d.nuevas.map(teja)}</div>`:''}
  ${!d.favoritos.length&&!d.recientes.length&&!d.nuevas.length?h`<div class="vacio">${ico('subir')}<h3>Tu nube está lista y vacía</h3><p>Sube tu primer archivo, o conecta una memoria USB, una tarjeta SD o un disco a ${d.equipo}: aparecerá solo en la repisa.</p></div>`:''}</div><aside class="solo-pc"></aside></div>`);
  est.vista=true;lado();
  pon($('#riel .vive'),vive());
  $('[data-busca]').onclick=()=>ir('#/buscar');$('[data-ajustes]').onclick=()=>ir('#/ajustes');$('[data-vive2]').onclick=()=>ir('#/h/mudanza');
  if($('[data-atrasado]'))$('[data-atrasado]').onclick=()=>ir('#/h/mudanza');
  $$('[data-ac]').forEach(b=>b.onclick=[()=>elegir('nube','/'),()=>elegir('nube','/Fotos','image/*,video/*'),()=>ir('#/h/notas'),conectarOtro][b.dataset.ac]);
  $$('[data-d]').forEach(b=>{const x=d.discos.find(y=>y.id===b.dataset.d);b.onclick=()=>x.conectado?ir(rutaA(x.id)):opDisco(x);b.oncontextmenu=e=>{e.preventDefault();opDisco(x)}});
  $$('[data-nuevo]').forEach(b=>b.onclick=()=>agregarDisco(d.nuevos[b.dataset.nuevo]));
  $$('[data-f]').forEach(b=>{const x=d.favoritos[b.dataset.f];b.onclick=()=>x.hay?abrir(x,[x]):dice('Conecta el disco donde está guardado');b.oncontextmenu=e=>{e.preventDefault();opciones(x)}});
  $$('[data-re]').forEach(b=>{const x=d.recientes[b.dataset.re];b.onclick=()=>abrir(x,[x]);b.oncontextmenu=e=>{e.preventDefault();opciones(x)}});
  tejas(d.nuevas,'[data-nuevas] ');tejas(hoy,'[data-hoy] ');
}
/** Columna de la derecha en computadora: pegar algo rápido y ver quién ha entrado. */
const lado=intenta(async()=>{const a=$('main aside');if(!a||innerWidth<900)return;const[n,r]=await Promise.all([get('notas'),get('accesos')]);if(!a.isConnected)return;
  pon(a,h`<h2>Portapapeles</h2><div class="bloque lleno"><textarea rows="3" aria-label="Texto nuevo" placeholder="Pega algo para tenerlo en todos tus dispositivos"></textarea><button class="boton fuerte ancho" style="margin-top:10px" data-gn>Guardar</button>${n.hay.slice(0,3).map((x,i)=>h`<button class="renglon" data-cn="${i}" aria-label="Copiar"><span class="crece corta">${x.texto}</span>${ico('copiar')}</button>`)}</div><h2>Movimientos</h2><div class="bloque">${r.actividad.slice(0,6).map(x=>h`<div class="renglon"><span class="crece" style="font-size:14px">${x.t}</span><span class="tenue chico num">${hace(x.f)}</span></div>`)}</div>`);
  const t=$('textarea',a);$('[data-gn]',a).onclick=intenta(async()=>{if(!t.value.trim())return t.focus();await post('nota',{texto:t.value});dice('Guardado en el portapapeles');lado()});$$('[data-cn]',a).forEach(b=>b.onclick=()=>copiarTexto(n.hay[b.dataset.cn].texto))});
export const agregarDisco=intenta(async x=>{
  if(x.nube&&!x.nube.mia){if(!await pregunta({titulo:`${x.nombre} trae otra nube`,texto:`Es de "${x.nube.nombre}", usada en ${x.nube.equipo}. Si lo agregas aquí, sus archivos se quedan, pero ese disco dejará de servir para retomar la otra nube.`,boton:'Agregar de todos modos',mal:1}))return}
  const n=await pregunta({titulo:'Agregar disco a tu nube',texto:x.lectura?'Este dispositivo solo puede leerlo, no escribir en él. Podrás ver y descargar lo que tiene.':'Tus archivos no se tocan. Nimbo guarda en el disco una carpeta oculta con tu nube cifrada, para que puedas retomarla en otro dispositivo.',campo:'Nombre del disco',valor:x.nombre,boton:'Agregar'});
  if(!n)return;await post('disco',{que:'agregar',huella:x.huella,nombre:n});dice(`${n} ya es parte de tu nube`);recarga()});
export function opDisco(x){
  const quieto=x.id==='nube'||x.tipo==='equipo';
  menu(x.nombre,[x.conectado&&{i:'carpeta',t:'Abrir',f:()=>ir(rutaA(x.id))},x.conectado&&{i:'pulso',t:'Qué ocupa espacio',f:()=>ir('#/h/espacio/'+x.id)},
    !quieto&&{i:'lapiz',t:'Cambiar nombre',f:async()=>{const n=await pregunta({titulo:'Nombre del disco',campo:'Nombre del disco',valor:x.nombre,boton:'Guardar'});if(n){await post('disco',{que:'nombre',v:x.id,n});recarga()}}},
    !quieto&&x.conectado&&!x.lectura&&{i:'mudar',t:'Llevar una copia de Mi nube en este disco',si:x.llevaNube,f:async()=>{await post('disco',{que:'llevaNube',v:x.id,si:!x.llevaNube});dice(x.llevaNube?'Ya no se copiará Mi nube a este disco':'Mi nube se copiará a este disco y viajará con él');recarga()}},
    !quieto&&x.conectado&&{i:'salir',t:'Preparar para quitar',f:async()=>{await post('disco',{que:'soltar',v:x.id});recarga();if(est.yo.tipo==='local'&&Nativo){if(await pregunta({titulo:`${x.nombre} ya está libre`,texto:'Nimbo dejó de usarlo. Para que Android no avise de una retirada inesperada, expúlsalo también en Ajustes, Almacenamiento.',boton:'Abrir Almacenamiento'}))Nativo.almacenamiento()}else dice(`Ya puedes quitar ${x.nombre}`)}},
    !quieto&&{i:'basura',t:'Sacar de la nube',mal:1,f:async()=>{if(await pregunta({titulo:`¿Sacar ${x.nombre}?`,texto:'Los archivos del disco se quedan como están. Tu nube deja de mostrarlo y se borran sus favoritos.',boton:'Sacar',mal:1})){await post('disco',{que:'olvidar',v:x.id});recarga()}}}]);
}

// ---- Archivos ----
async function vArchivos(){
  const mio=++turno,d=await get('discos');if(mio!==turno)return;
  pinta(h`${cab('Archivos',0,h`<button class="redondo" data-busca aria-label="Buscar">${ico('buscar')}</button><button class="redondo" data-bas aria-label="Papelera">${ico('basura')}</button>`)}<div class="bloque">${d.discos.map(x=>h`<div class="fila" style="gap:0"><button class="renglon crece" style="border:0" data-d="${x.id}"><span style="width:44px;flex:none" class="${x.conectado?'':'ido'}">${crudo(String(dibujo(x,1)).replace('class="d"','class="d" height="54" width="44"'))}</span><span class="crece"><b>${x.nombre}</b><small class="num">${x.conectado?`${tam(x.libre)} libres de ${tam(x.total)}${x.lectura?', solo lectura':''}`:'Desconectado'}</small></span></button><button class="redondo" data-o="${x.id}" aria-label="Opciones de ${x.nombre}">${ico('puntos')}</button></div>`)}</div>
  <div class="seccion"><h2>Por tipo</h2></div><ul class="cuadros">${Object.entries(CLASES).map(([c,t])=>{const s=d.discos.reduce((a,x)=>a+((x.clases||{})[c]||0),0);return h`<li><button class="carta" data-c="${c}"><span class="cara" style="aspect-ratio:1.5">${figura(c,'')}</span><span class="n">${t}</span><span class="m num">${tam(s)}</span></button></li>`})}</ul>`);
  $('[data-busca]').onclick=()=>ir('#/buscar');$('[data-bas]').onclick=()=>ir('#/h/papelera');
  const de=b=>d.discos.find(x=>x.id===(b.dataset.d||b.dataset.o));
  $$('[data-d]').forEach(b=>b.onclick=()=>de(b).conectado?ir(rutaA(b.dataset.d)):opDisco(de(b)));$$('[data-o]').forEach(b=>b.onclick=()=>opDisco(de(b)));$$('[data-c]').forEach(b=>b.onclick=()=>ir('#/buscar?c='+b.dataset.c));
}
const orden={n:(a,b)=>a.n.localeCompare(b.n,'es',{numeric:true,sensitivity:'base'}),m:(a,b)=>b.m-a.m,t:(a,b)=>b.t-a.t,c:(a,b)=>a.c.localeCompare(b.c)||orden.n(a,b)};
const NOMORDEN={n:'Nombre',m:'Más nuevos primero',t:'Más pesados primero',c:'Tipo'};
async function vCarpeta(v,p,quieto){
  const mio=++turno;const d=await get('lista',{v,p});if(mio!==turno)return;if(!est.inicio)est.inicio=await get('inicio');
  aqui={v,p:d.p,lectura:d.lectura};datos=d.hay.filter(x=>!x.n.startsWith('.')||est.ocultos).sort((a,b)=>b.d-a.d||orden[est.orden](a,b)).map(x=>({...x,v,p:une(d.p,x.n)}));
  if(!quieto)limpia();const partes=d.p.split('/').filter(Boolean),y=scrollY;
  pinta(h`${cab(partes[partes.length-1]||d.disco,1,h`<button class="redondo" data-vista aria-label="${est.cuadros?'Ver como lista':'Ver como cuadros'}">${ico(est.cuadros?'lista':'cuadros')}</button><button class="redondo" data-op aria-label="Opciones de la carpeta">${ico('puntos')}</button>`)}
  ${partes.length?h`<nav class="migas" aria-label="Ruta"><button data-m="/">${d.disco}</button>${partes.map((x,i)=>h`<i>/</i><button data-m="/${partes.slice(0,i+1).join('/')}">${x}</button>`)}</nav>`:''}
  <div id="hay"></div>${d.lectura?'':h`<button class="mas" aria-label="Agregar aquí">${ico('mas')}</button>`}`);
  const mg=$('.migas');if(mg)mg.scrollLeft=9999;
  if(datos.length)lista($('#hay'),datos,{ordena:k=>{est.orden=k;guardaLocal('orden',k);vCarpeta(v,p,1)}});else pon($('#hay'),vacio('carpeta','Esta carpeta está vacía',d.lectura?'Este disco es de solo lectura.':'Toca el botón de más, o arrastra archivos hasta aquí si estás en una computadora.'));
  if(quieto)scrollTo(0,y);
  $('[data-atras]').onclick=()=>partes.length?ir(rutaA(v,padre(d.p))):ir('#/archivos');$$('[data-m]').forEach(b=>b.onclick=()=>ir(rutaA(v,b.dataset.m)));
  $('[data-vista]').onclick=()=>{est.cuadros=!est.cuadros;guardaLocal('vista',est.cuadros?'cuadros':'lista');vCarpeta(v,p,1)};
  $('[data-op]').onclick=()=>menu(partes[partes.length-1]||d.disco,[{i:'ordenar',t:`Ordenar por: ${NOMORDEN[est.orden].toLowerCase()}`,f:()=>menu('Ordenar por',Object.entries(NOMORDEN).map(([k,t])=>({i:k===est.orden?'ok':'ordenar',t,f:()=>{est.orden=k;guardaLocal('orden',k);vCarpeta(v,p,1)}})))},{i:'ok',t:'Elegir todo',f:()=>{datos.forEach(x=>sel.set(x.p,x));marcas()}},{i:'bajar',t:'Descargar esta carpeta',f:()=>bajarVarios(v,[d.p])},!d.lectura&&{i:'cuadros',t:'Acomodar archivos en carpetas',f:()=>acomodar(v,d.p)},{i:'info',t:'Mostrar archivos ocultos',si:!!est.ocultos,f:()=>{est.ocultos=!est.ocultos;vCarpeta(v,p,1)}}]);
  if($('.mas'))$('.mas').onclick=()=>menu('Agregar aquí',[{i:'subir',t:'Subir archivos',f:()=>elegir(v,d.p)},matchMedia('(hover:hover)').matches&&{i:'mover',t:'Subir una carpeta',f:()=>elegir(v,d.p,'',1)},{i:'foto',t:'Subir fotos o videos',f:()=>elegir(v,d.p,'image/*,video/*')},{i:'nueva',t:'Carpeta nueva',f:async()=>{const n=await pregunta({titulo:'Carpeta nueva',campo:'Nombre de la carpeta',boton:'Crear'});if(n){await post('carpeta',{v,p:d.p,n});recarga()}}},{i:'nota',t:'Archivo de texto nuevo',f:async()=>{const n=await pregunta({titulo:'Archivo nuevo',campo:'Nombre',valor:'nuevo.txt',boton:'Crear'});if(!n)return;if(datos.some(x=>x.n===n))return dice('Ya hay un archivo con ese nombre');const x={v,p:une(d.p,n),n};await post('texto',{v,p:x.p,texto:'',m:0});recarga();V.editar(x)}},{i:'enlace',t:'Descargar desde un enlace',f:()=>traer(v,d.p)}]);
}
/** Pinta por tandas: una carpeta de miles de archivos abre igual de rápido. */
export function lista(e,l,ops={}){
  const u=nodo(est.cuadros&&!ops.lista?h`<ul class="cuadros"></ul>`:h`<ul class="lista"></ul>`);pon(e,'');e.append(u);let k=0;const son=ops.son;
  const tabla=!est.cuadros&&!ops.lista,movil=!matchMedia('(hover:hover)').matches;if(tabla){u.classList.add('tabla');if(ops.ordena){const c=nodo(h`<div class="encab">${[['n','Nombre'],['c','Tipo'],['t','Tamaño'],['m','Modificado']].map(([k,t])=>h`<button data-k="${k}" class="${est.orden===k?'si':''}">${t}${est.orden===k?ico('atras'):''}</button>`)}</div>`);c.onclick=x=>{const b=x.target.closest('[data-k]');if(b)ops.ordena(b.dataset.k)};u.before(c)}}
  const fila=(x,i)=>est.cuadros&&!ops.lista?h`<li data-i="${i}"><button class="carta">${cara(x,1)}<span class="n">${x.n}</span><span class="m num">${x.d?'':tam(x.t)}</span></button></li>`:h`<li data-i="${i}">${movil&&!ops.quieta?h`<span class="desliza"></span>`:''}<button class="abre"><span class="uno">${cara(x)}<span class="crece"><span class="n">${x.n}</span><span class="m num">${ops.pie?ops.pie(x):x.d?dia(x.m):`${tam(x.t)}, ${dia(x.m)}`}</span></span></span>${tabla?h`<span class="col">${x.d?'Carpeta':CLASES[x.c]}</span><span class="col num">${x.d?'':tam(x.t)}</span><span class="col num">${dia(x.m)}</span>`:''}</button><button class="redondo" data-o aria-label="Opciones de ${x.n}">${ico('puntos')}</button></li>`;
  const tanda=()=>{const f=document.createElement('template');f.innerHTML=l.slice(k,k+90).map((x,i)=>fila(x,k+i)).join('');k+=90;u.append(f.content);if(k<l.length){vig.observe(u.lastElementChild)}marcas()};
  const vig=new IntersectionObserver(es=>{for(const x of es)if(x.isIntersecting){vig.unobserve(x.target);tanda()}},{rootMargin:'900px'});tanda();
  const de=ev=>{const li=ev.target.closest('li');return li&&l[li.dataset.i]};let tiempo,largo=false;
  u.onclick=ev=>{const x=de(ev);if(!x)return;if(largo){largo=false;return}if(ev.target.closest('[data-o]'))return opciones(x);if(!ops.lista||ops.elige){if(sel.size||ev.ctrlKey||ev.metaKey)return alterna(x);if(ev.shiftKey&&sel.size)return}ops.abre?ops.abre(x):abrir(x,l)};
  u.oncontextmenu=ev=>{const x=de(ev);if(x){ev.preventDefault();if(!largo)opciones(x)}};
  if(!ops.lista||ops.elige){u.onpointerdown=ev=>{largo=false;if(ev.pointerType==='mouse')return;const x=de(ev);tiempo=setTimeout(()=>{largo=true;alterna(x);navigator.vibrate&&navigator.vibrate(12)},420)};u.onpointermove=u.onpointerup=u.onpointercancel=ev=>{if(ev.type==='pointermove'&&Math.abs(ev.movementX)+Math.abs(ev.movementY)<4)return;clearTimeout(tiempo)}}
  if(movil&&!ops.quieta)deslizar(u,de,()=>largo=true)
}
/** Deslizar un renglón: a la izquierda lo borra, a la derecha lo hace favorito. */
function deslizar(u,de,gasta){let s=null;
  u.addEventListener('touchstart',e=>{const li=e.target.closest('li');s=li&&!sel.size&&!e.target.closest('[data-o]')&&e.touches.length===1?{li,x:e.touches[0].clientX,y:e.touches[0].clientY,d:0,va:null}:null},{passive:true});
  u.addEventListener('touchmove',e=>{if(!s)return;const dx=e.touches[0].clientX-s.x,dy=e.touches[0].clientY-s.y;if(s.va==null){if(Math.abs(dx)<9&&Math.abs(dy)<9)return;s.va=Math.abs(dx)>Math.abs(dy)*1.6;if(!s.va){s=null;return}s.f=$('.desliza',s.li);s.li.classList.add('jalando');gasta()}
    const lee=aqui&&aqui.lectura;s.d=lee&&dx<0?dx*.15:Math.sign(dx)*Math.min(Math.abs(dx),130);const iz=s.d<0,lleno=Math.abs(s.d)>86;if(s.iz!==iz||s.lleno!==lleno){s.iz=iz;if(lleno&&!s.lleno&&navigator.vibrate)navigator.vibrate(10);s.lleno=lleno;s.f.className='desliza '+(iz?'i':'d');s.f.innerHTML=ico(iz?'basura':'estrella');s.f.style.filter=lleno?'':'saturate(.35)'}
    $$('.abre,.redondo',s.li).forEach(b=>{b.style.transition='none';b.style.transform=`translateX(${s.d}px)`;b.style.background=''});},{passive:true});
  const fin=()=>{if(!s||!s.va){s=null;return}const{li,d}=s,x=de({target:li});s=null;$$('.abre,.redondo',li).forEach(b=>{b.style.transition='';b.style.transform=''});setTimeout(()=>li.classList.remove('jalando'),300);if(d<-86)borrar(x.v,[x.p]);else if(d>86)favorito(x)};
  u.addEventListener('touchend',fin);u.addEventListener('touchcancel',fin)}
const favorito=intenta(async x=>{const es=est.inicio&&est.inicio.favoritos.some(f=>f.v===x.v&&f.p===x.p);await post('favorito',{v:x.v,p:x.p,d:!!x.d});est.inicio=await get('inicio');dice(es?'Ya no está en favoritos':'Agregado a favoritos');if(!location.hash||location.hash==='#/')recarga()});
function alterna(x){sel.has(x.p)?sel.delete(x.p):sel.set(x.p,x);marcas()}
function limpia(){sel.clear();marcas()}
function marcas(){
  $$('#hay li').forEach(li=>{const x=datos[li.dataset.i];li.classList.toggle('sel',!!x&&sel.has(x.p))});
  const b=$('#selec');if(!b)return;b.classList.toggle('si',sel.size>0);if($('.mas'))$('.mas').classList.toggle('oculto',sel.size>0);if(!sel.size)return;
  pon(b,h`<button class="redondo" data-s="x" aria-label="Quitar selección">${ico('cerrar')}</button><b class="num">${sel.size}</b>${[['bajar','Descargar'],['mover','Mover'],['copiar','Copiar'],['basura','Borrar'],['puntos','Más']].map(([i,t])=>h`<button class="redondo" data-s="${i}" aria-label="${t}">${ico(i)}</button>`)}`);
  $$('[data-s]',b).forEach(q=>q.onclick=()=>{const l=[...sel.values()],ps=l.map(x=>x.p),v=l[0].v;({x:limpia,bajar:()=>{l.length===1&&!l[0].d?V.bajar(l[0]):bajarVarios(v,ps);limpia()},mover:()=>llevar(v,ps,1),copiar:()=>llevar(v,ps,0),basura:()=>borrar(v,ps),puntos:()=>menu(plural(l.length,'elemento'),[{i:'album',t:'Agregar a un álbum',f:()=>{elegirAlbum(l);limpia()}},{i:'escudo',t:'Guardar en la bóveda',f:()=>{aBoveda(v,ps);limpia()}},{i:'zip',t:'Comprimir en ZIP',f:()=>comprimir(v,ps)},{i:'lapiz',t:'Renombrar en serie',f:()=>enSerie(l)},{i:'ok',t:'Elegir todo',f:()=>{datos.forEach(x=>sel.set(x.p,x));marcas()}}])})[q.dataset.s]()});
}
const EDITABLE=x=>x.c==='codigo'||/\.(txt|md|csv)$/i.test(x.n);
export function abrir(x,l=[x]){
  if(x.d)return ir(rutaA(x.v,x.p));post('reciente',{v:x.v,p:x.p}).catch(()=>{});
  if(x.c==='foto'||x.c==='video'||(/\.pdf$/i.test(x.n)&&!Nativo&&matchMedia('(hover:hover)').matches)){const g=x.c==='foto'||x.c==='video'?l.filter(y=>y.c==='foto'||y.c==='video'):[x];return V.ver([...g],g.indexOf(x),{menu:(y,quita)=>opciones(y,quita),sub:y=>subtitulos(y,datos),desde:y=>{const m=$$('main .rejilla img,main .cara img').find(i=>i.src===new URL(mini(y),location.href).href||i.src===new URL(mini(y,500),location.href).href);if(!m)return null;const r=m.getBoundingClientRect();return r.bottom>0&&r.top<innerHeight?r:null}})}
  if(x.c==='musica'){const g=l.filter(y=>y.c==='musica');return V.tocar(g,g.indexOf(x))}
  if(/\.xml$/i.test(x.n)&&x.t<3e6)return menu(x.n,[{i:'peli',t:'Ver las animaciones',f:()=>verSprites(x)},{i:'lapiz',t:'Abrir en el editor',f:()=>V.editar(x)}],cara(x));
  if(EDITABLE(x)&&x.t<3e6)return V.editar(x);opciones(x);
}
export function opciones(x,quita){
  const esF=est.inicio&&est.inicio.favoritos.some(f=>f.v===x.v&&f.p===x.p),lee=aqui&&aqui.v===x.v&&aqui.lectura;
  menu(x.n,[x.d&&{i:'carpeta',t:'Abrir',f:()=>abrir(x)},EDITABLE(x)&&{i:'lapiz',t:'Abrir en el editor',f:()=>V.editar(x)},/\.xml$/i.test(x.n)&&{i:'peli',t:'Ver las animaciones',f:()=>verSprites(x)},x.c==='foto'&&!lee&&{i:'pincel',t:'Editar foto',f:()=>{V.cierraVisor();editarFoto(x)}},{i:'bajar',t:x.d?'Descargar como ZIP':'Descargar',f:()=>x.d?bajarVarios(x.v,[x.p]):V.bajar(x)},
    !x.d&&Nativo&&Nativo.abrirCon&&{i:'salir',t:'Abrir con otra app',f:()=>Nativo.abrirCon(url('archivo',{v:x.v,p:x.p,bajar:1}),x.n)},
    {i:'estrella',t:esF?'Quitar de favoritos':'Agregar a favoritos',f:()=>favorito(x)},{i:'enviar',t:'Mandar a otra pantalla',f:()=>mandar({v:x.v,p:x.p,n:x.n})},!x.d&&{i:'album',t:'Agregar a un álbum',f:()=>elegirAlbum([x])},x.d&&{i:'gota',t:'Color de la carpeta',f:()=>colorCarpeta(x)},
    !lee&&{i:'lapiz',t:'Renombrar',f:async()=>{const n=await pregunta({titulo:'Renombrar',campo:'Nombre',valor:x.n,boton:'Renombrar'});if(n&&n!==x.n){await post('renombrar',{v:x.v,p:x.p,n});recarga()}}},
    !lee&&{i:'mover',t:'Mover',f:()=>llevar(x.v,[x.p],1)},{i:'copiar',t:'Copiar',f:()=>llevar(x.v,[x.p],0)},
    !lee&&/\.(zip|jar|xapk|apks)$/i.test(x.n)&&{i:'zip',t:'Extraer aquí',f:async()=>S.espera((await post('extraer',{v:x.v,p:x.p})).tarea)},!lee&&!/\.zip$/i.test(x.n)&&{i:'zip',t:'Comprimir en ZIP',f:()=>comprimir(x.v,[x.p])},
    (!aqui||aqui.p!==padre(x.p)||aqui.v!==x.v||!location.hash.startsWith('#/a/'))&&{i:'mover',t:'Ir a su carpeta',f:()=>{V.cierraVisor();ir(rutaA(x.v,padre(x.p)))}},
    !lee&&{i:'escudo',t:'Guardar en la bóveda',f:async()=>{if(await aBoveda(x.v,[x.p]))quita&&quita()}},{i:'info',t:'Detalles',f:()=>detalles(x)},!lee&&{i:'basura',t:'Borrar',mal:1,f:async()=>{if(await borrar(x.v,[x.p]))quita&&quita()}}],cara(x));
}
const nomDisco=v=>{const d=est.inicio&&est.inicio.discos.find(x=>x.id===v);return d?d.nombre:v};
function detalles(x){const j=hoja({titulo:x.n,cara:cara(x),cuerpo:h`<div class="bloque">${[['Está en',nomDisco(x.v)],['Ruta',x.p],!x.d&&['Tamaño',tam(x.t)+` (${(x.t||0).toLocaleString('es-MX')} bytes)`],['Modificado',new Date(x.m).toLocaleString('es-MX',{dateStyle:'long',timeStyle:'short'})]].filter(Boolean).map(([a,b])=>h`<div class="renglon"><span class="crece"><small>${a}</small><b style="overflow-wrap:anywhere">${b}</b></span></div>`)}</div>${x.d?'':h`<button class="boton ancho" data-hu>${ico('llave')}Calcular su huella SHA-256 y MD5</button>`}`});const b=$('[data-hu]',j.e);if(b)b.onclick=intenta(async()=>{b.disabled=true;b.textContent='Leyendo el archivo…';S.espera((await post('huella',{v:x.v,p:x.p})).tarea,t=>{get('resultado',{id:t.id}).then(r=>{if(!b.isConnected)return;b.replaceWith(nodo(h`<div class="bloque">${[['SHA-256',r.hay.sha],['MD5',r.hay.md5]].map(([a,q])=>h`<button class="renglon" data-q="${q}"><span class="crece"><small>${a}</small><b style="overflow-wrap:anywhere;font-size:14px">${q}</b></span>${ico('copiar')}</button>`)}</div>`));$$('[data-q]',j.e).forEach(z=>z.onclick=()=>copiarTexto(z.dataset.q))}).catch(falla);return true})})}
const borrar=intenta(async(v,ps)=>{const r=await post('borrar',{v,ps});limpia();recarga();dice(ps.length===1?`${ps[0].split('/').pop()} está en la papelera`:`${ps.length} elementos en la papelera`,'Deshacer',intenta(async()=>{for(const id of r.ids)await post('restaurar',{v,id});recarga()}));return true});
const comprimir=intenta(async(v,ps)=>{const n=await pregunta({titulo:'Comprimir en ZIP',campo:'Nombre del ZIP',valor:ps.length===1?ps[0].split('/').pop().replace(/\.[^.]+$/,''):'Archivos',boton:'Comprimir'});if(!n)return;S.espera((await post('comprimir',{v,ps,n})).tarea);limpia()});
export function bajarVarios(v,ps){const a=document.createElement('a');a.href=url('zip',{v,ps:JSON.stringify(ps)});a.download=(ps.length===1?ps[0].split('/').pop()||'disco':'Nimbo')+'.zip';document.body.append(a);a.click();a.remove();dice('Preparando el ZIP para descargar')}
export async function llevar(v,ps,mover){const d=await elegirCarpeta(mover?'Mover a':'Copiar a',mover?'Mover aquí':'Copiar aquí',{v,p:padre(ps[0])});if(!d)return;try{const r=await post(mover?'mover':'copiar',{v,ps,v2:d.v,p2:d.p});limpia();if(r.tarea)S.espera(r.tarea);else dice('Movido');recarga()}catch(e){falla(e)}}
export const traer=intenta(async(v,p)=>{const e=await pregunta({titulo:'Descargar desde un enlace',texto:'Lo descarga tu nube directamente, sin pasar por este dispositivo.',campo:'Enlace del archivo',tipo:'url',pista:'https://',boton:'Descargar'});if(e)S.espera((await post('traer',{v,p,enlace:e})).tarea)});
/** Ventana para escoger una carpeta de cualquier disco. */
export function elegirCarpeta(titulo,boton,ini){return new Promise(async r=>{
  let v=ini&&ini.v,p=ini&&ini.p,val=null;const x=hoja({titulo,cuerpo:'',pie:h`<button class="boton" data-n>Carpeta nueva</button><button class="boton fuerte" data-ok>${boton}</button>`,alCerrar:()=>r(val)});const c=$('.dentro',x.e);
  const ds=(await get('discos')).discos.filter(d=>d.conectado&&!d.lectura);
  const va=intenta(async()=>{const sub=v?(await get('lista',{v,p})).hay.filter(y=>y.d&&!y.n.startsWith('.')).sort(orden.n):[];$$('footer .boton',x.e).forEach(b=>b.disabled=!v);
    pon(c,v?h`<ul class="menu"><li><button data-u>${ico('atras')}<b class="crece corta">${p==='/'?(ds.find(d=>d.id===v)||{}).nombre:p.split('/').pop()}</b></button></li>${sub.map((y,i)=>h`<li><button data-h="${i}"><span style="width:26px">${figura('carpeta')}</span><span class="crece corta">${y.n}</span></button></li>`)}</ul>${sub.length?'':h`<p class="tenue" style="padding:6px 10px">No hay carpetas adentro.</p>`}`:h`<ul class="menu">${ds.map((d,i)=>h`<li><button data-d="${i}">${ico('disco')}<span class="crece">${d.nombre}</span><span class="tenue chico num">${tam(d.libre)} libres</span></button></li>`)}</ul>`);
    $$('[data-h]',c).forEach(b=>b.onclick=()=>{p=une(p,sub[b.dataset.h].n);va()});$$('[data-d]',c).forEach(b=>b.onclick=()=>{v=ds[b.dataset.d].id;p='/';va()});if($('[data-u]',c))$('[data-u]',c).onclick=()=>{if(p==='/')v=null;else p=padre(p);va()}});
  $('[data-ok]',x.e).onclick=()=>{val={v,p};x.cerrar()};$('[data-n]',x.e).onclick=intenta(async()=>{const n=await pregunta({titulo:'Carpeta nueva',campo:'Nombre de la carpeta',boton:'Crear'});if(n){p=(await post('carpeta',{v,p,n})).p;va()}});va()})}
function elegir(v,p,acepta,carpeta){const i=document.createElement('input');i.type='file';i.multiple=true;if(acepta)i.accept=acepta;if(carpeta)i.webkitdirectory=true;i.onchange=()=>S.subir(v,p,i.files);i.style.display='none';document.body.append(i);i.click();setTimeout(()=>i.remove(),600000)}
const acomodar=intenta(async(v,p)=>{menu('Acomodar en carpetas',[['tipo','cuadros','Por tipo: Fotos, Videos, Música…'],['fecha','reloj','Por fecha: año y mes']].map(([por,i,t])=>({i,t,f:async()=>{const r=await post('ordenar',{v,p,por,prueba:true});if(!r.plan.length)return dice('No hay archivos sueltos en esta carpeta');
  if(!await pregunta({titulo:'Así quedaría',texto:h`${r.plan.map(x=>h`<span style="display:block;color:var(--tinta)"><b>${x.carpeta}</b>, ${plural(x.cuantos,'archivo')}</span>`)}`,boton:'Acomodar'}))return;const o=await post('ordenar',{v,p,por});recarga();dice(`${plural(o.hechos.length,'archivo')} en su lugar`,'Deshacer',intenta(async()=>{await post('desordenar',{v,hechos:o.hechos});recarga()}))}})))});
const enSerie=intenta(async l=>{const b=await pregunta({titulo:'Renombrar en serie',texto:`Los ${l.length} quedarán como: nombre 1, nombre 2… Conservan su extensión.`,campo:'Nombre base',boton:'Renombrar'});if(!b)return;let k=1,ya=new Set(datos.map(x=>x.n));for(const x of l){const e=x.d?'':(x.n.match(/\.[^.]+$/)||[''])[0];let n;do n=`${b} ${k++}${e}`;while(ya.has(n));await post('renombrar',{v:x.v,p:x.p,n})}limpia();recarga();dice('Renombrados')});

// ---- Buscar ----
async function vBuscar(c){
  ++turno;aqui=null;const q0=est.q||'';pinta(h`<div class="cab"><button class="redondo" data-atras aria-label="Atrás" style="margin-left:-10px">${ico('atras')}</button><input type="search" class="crece" aria-label="Buscar en tu nube" placeholder="Buscar en toda tu nube" value="${q0}"></div><div class="pestanas">${[['','Todo'],...Object.entries(CLASES)].map(([k,t])=>h`<button data-c="${k}" class="${k===c?'si':''}">${t}</button>`)}</div><div class="fila" style="margin:-2px 0 12px;gap:8px"><button class="boton chico" data-ta>${ico('tamano')}<span>Cualquier tamaño</span></button><button class="boton chico" data-fe>${ico('reloj')}<span>Cualquier fecha</span></button></div><div id="hay"></div>`);
  const i=$('input'),e=$('#hay');let t,n=0,min=0,desde=0;const va=intenta(async()=>{const mio=++n;est.q=i.value;if(!i.value.trim()&&!c&&!min&&!desde)return pon(e,vacio('buscar','Escribe parte del nombre','Busca en todos los discos conectados, con o sin acentos.'));const r=await get('buscar',{q:i.value,c,min,desde});if(mio!==n||!e.isConnected)return;datos=r.hay;r.hay.length?lista(e,r.hay,{lista:1,pie:x=>`${x.d?'':tam(x.t)+' en '}${nomDisco(x.v)}${padre(x.p)==='/'?'':padre(x.p)}`}):pon(e,vacio('buscar','No encontré nada',`Ningún archivo${i.value?` con "${i.value}"`:' de este tipo'} en los discos conectados.`))});
  const filtro=(b,tit,ops,f)=>$(b).onclick=()=>menu(tit,ops.map(([v,x])=>({i:'ok',t:x,f:()=>{f(v);$(b+' span').textContent=x;va()}})));filtro('[data-ta]','Tamaño',[[0,'Cualquier tamaño'],[1e6,'Más de 1 MB'],[1e8,'Más de 100 MB'],[1e9,'Más de 1 GB']],v=>min=v);filtro('[data-fe]','Fecha',[[0,'Cualquier fecha'],[1,'Desde ayer'],[7,'Últimos 7 días'],[30,'Últimos 30 días'],[365,'Último año']],v=>desde=v?Date.now()-v*864e5:0);
  i.oninput=()=>{clearTimeout(t);t=setTimeout(va,160)};$('[data-atras]').onclick=()=>history.back();$$('[data-c]').forEach(b=>b.onclick=()=>{c=b.dataset.c;$$('[data-c]').forEach(x=>x.classList.toggle('si',x===b));va()});if(!c)i.focus();if(!est.inicio)est.inicio=await get('inicio');va();
}

// ---- Fotos y música ----
const teja=(x,i)=>h`<button data-t="${i}" aria-label="${x.n}"><img loading="lazy" decoding="async" alt="" src="${mini(x)}">${x.c==='video'?h`<span class="play">${ico('play')}</span>`:''}</button>`;
const tejas=(l,d='')=>$$(d+'[data-t]').forEach(b=>b.onclick=()=>abrir(l[b.dataset.t],l));
async function vFotos(){
  const mio=++turno;aqui=null;let tipo=est.fotos||'foto,video';pinta(h`${cab('Fotos',0,h`<button class="redondo" data-su aria-label="Subir fotos">${ico('subir')}</button>`)}<div class="pestanas">${[['foto,video','Todo'],['foto','Fotos'],['video','Videos'],['albumes','Álbumes']].map(([k,t])=>h`<button data-k="${k}" class="${k===tipo?'si':''}">${t}</button>`)}</div><div id="gal"></div>`);
  $('[data-su]').onclick=()=>elegir('nube','/Fotos','image/*,video/*');$$('[data-k]').forEach(b=>b.onclick=()=>{est.fotos=b.dataset.k;vFotos()});
  if(tipo==='albumes')return albumes($('#gal'));
  const g=$('#gal'),l=[];let total=1,mes='',rej=null,ocupado=false;
  const vig=new IntersectionObserver(e=>{if(e.some(x=>x.isIntersecting))mas()},{rootMargin:'1400px'}),fin=nodo(h`<div style="height:1px"></div>`);
  const mas=intenta(async()=>{if(ocupado||l.length>=total)return;ocupado=true;const r=await get('galeria',{c:tipo,desde:l.length,cuantos:180});if(mio!==turno)return;total=r.total;
    if(!total){pon(g,vacio('foto','Aquí van a estar tus fotos y videos','Aparecen solos los de todos tus discos, ordenados por fecha.',h`<button class="boton fuerte" data-v>Subir fotos</button>`));$('[data-v]').onclick=()=>elegir('nube','/Fotos','image/*,video/*');return}
    for(const x of r.hay){const m=new Date(x.m).toLocaleDateString('es-MX',{month:'long',year:'numeric'});if(m!==mes){mes=m;g.append(nodo(h`<h2 class="mes">${m[0].toUpperCase()+m.slice(1).replace(' de ',' ')}</h2>`),rej=nodo(h`<div class="rejilla"></div>`))}rej.append(nodo(teja(x,l.length)));l.push(x)}
    g.append(fin);ocupado=false;vig.unobserve(fin);if(l.length<total)vig.observe(fin)});
  g.onclick=e=>{const b=e.target.closest('[data-t]');if(b)abrir(l[b.dataset.t],l)};g.oncontextmenu=e=>{const b=e.target.closest('[data-t]');if(b){e.preventDefault();opciones(l[b.dataset.t])}};await mas();
}
async function vMusica(){
  const mio=++turno;aqui=null;const r=await get('galeria',{c:'musica',cuantos:1000});if(mio!==turno)return;const l=r.hay.sort((a,b)=>a.n.localeCompare(b.n,'es',{numeric:true}));
  pinta(h`${cab('Música',0,l.length?h`<button class="redondo" data-az aria-label="Reproducir al azar">${ico('azar')}</button>`:'')}${l.length?h`<p class="tenue" style="margin:-10px 0 14px">${plural(r.total,'canción','canciones')}</p>`:''}<div id="hay"></div>`);
  if(!l.length)return pon($('#hay'),vacio('musica','Todavía no hay música','Sube canciones o conecta un disco que las tenga. Siguen sonando mientras usas lo demás.'));
  datos=l;lista($('#hay'),l,{lista:1,pie:x=>`${nomDisco(x.v)}, ${tam(x.t)}`});const mk=()=>{const a=V.actual();$$('#hay li').forEach(li=>li.classList.toggle('suena',!!a&&(l[li.dataset.i]||{}).p===a.p&&l[li.dataset.i].v===a.v))};V.siSuena(mk);mk();
  $('[data-az]').onclick=()=>{const z=[...l];for(let i=z.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[z[i],z[j]]=[z[j],z[i]]}V.tocar(z,0)};if(!est.inicio)est.inicio=await get('inicio');
}
function vHerr(){++turno;aqui=null;pinta(h`${cab('Herramientas',0,h`<button class="redondo" data-aj aria-label="Ajustes">${ico('ajustes')}</button>`)}${HERR.map(g=>h`<h2 style="margin:18px 0 6px">${g.t}</h2><ul class="herr">${g.l.map(([k,i,c,t,d])=>h`<li><button data-h="${k}"><span class="ic" style="background:var(--${c})">${ico(i)}</span><span><b>${t}</b><small>${d}</small></span></button></li>`)}</ul>`)}`);$('[data-aj]').onclick=()=>ir('#/ajustes');$$('[data-h]').forEach(b=>b.onclick=()=>b.dataset.h==='conectar'?conectarOtro():b.dataset.h==='enlace'?elegirCarpeta('¿Dónde lo guardo?','Guardar aquí',{v:'nube',p:'/'}).then(d=>d&&traer(d.v,d.p)):ir('#/h/'+b.dataset.h))}

// ---- Rutas ----
let ultima='';
const hondo=r=>{const[a,...b]=r.split('?')[0].split('/');return a===''?0:a==='a'?1+b.filter(Boolean).length:a==='h'||a==='ajustes'||a==='buscar'?2:1};
/** Entrar a una carpeta desliza hacia la izquierda; regresar, hacia la derecha; cambiar de sección, hacia arriba. */
function anima(antes,r){if(!main.animate||document.documentElement.dataset.mov==='no')return;const d=hondo(r)-hondo(antes),misma=antes.split('/')[0]===r.split('/')[0]||d;main.classList.remove('nueva');void main.offsetWidth;main.classList.add('nueva');main.animate([{opacity:0,transform:d&&misma?`translateX(${d>0?26:-26}px)`:'translateY(12px)'},{opacity:1,transform:'none'}],{duration:document.documentElement.dataset.mov==='rapido'?110:260,easing:'cubic-bezier(.2,.8,.2,1)'});setTimeout(()=>main&&main.classList.remove('nueva'),900)}
function senala(s){const a=$$('#riel a').find(x=>x.dataset.r===s),p=$('.pastilla');$$('#riel a').forEach(x=>{const es=x===a;if(es&&!x.classList.contains('aqui')){x.classList.add('salta');const b=$('.brillo',x);b.classList.remove('va');void b.offsetWidth;b.classList.add('va');setTimeout(()=>x.classList.remove('salta'),600)}x.classList.toggle('aqui',es)});if(a&&p){p.style.opacity=1;p.style.transform=`translateY(${a.offsetTop}px)`;p.style.height=a.offsetHeight+'px'}else if(p)p.style.opacity=0}
/** Jalar hacia abajo para actualizar. */
function jalar(){let y0=null,d=0,b=null;const suelta=()=>{if(y0==null)return;y0=null;if(!b)return;const e=b;b=null;if(d>95){e.style.transform='translateY(22px)';e.firstElementChild.classList.add('girar');Promise.all([post('releer').catch(()=>{}),recarga(),new Promise(r=>setTimeout(r,650))]).then(()=>{e.style.transition='transform .3s';e.style.transform='translateY(-60px)';setTimeout(()=>e.remove(),320)})}else{e.style.transition='transform .25s';e.style.transform='translateY(-60px)';setTimeout(()=>e.remove(),260)}d=0};
  main.addEventListener('touchstart',e=>{y0=scrollY<=0&&!hayHoja()&&!sel.size&&!e.target.closest('textarea,input,.repisa,.tira,.pestanas')?e.touches[0].clientY:null;d=0},{passive:true});
  main.addEventListener('touchmove',e=>{if(y0==null)return;d=e.touches[0].clientY-y0;if(d<14||scrollY>0){if(b){b.remove();b=null}return}if(!b){b=nodo(h`<div id="jala">${ico('repetir')}</div>`);document.body.append(b)}const q=Math.min(1,d/95);b.style.transform=`translateY(${-60+q*82}px)`;b.firstElementChild.style.transform=`rotate(${d*2.4}deg)`;b.style.opacity=.4+q*.6},{passive:true});main.addEventListener('touchend',suelta);main.addEventListener('touchcancel',suelta)}
export async function recarga(){ruta(true)}
const ruta=intenta(async quieto=>{
  if(V.hayVisor()&&!quieto)V.cierraVisor();const r=(location.hash||'#/').slice(2),[a,...b]=r.split('?')[0].split('/'),q=new URLSearchParams(r.split('?')[1]||'');
  if(!quieto){scrollTo(0,0);if(sel.size)limpia();if(hayHoja())cierraTodas()}
  senala({a:'archivos',buscar:'archivos',h:'herramientas',ajustes:'herramientas'}[a]||a);const antes=ultima;ultima=r;const hueso=quieto?0:setTimeout(()=>{if(main)pinta(h`<div class="hueso">${[1,2,3,4,5,6].map(()=>h`<i></i>`)}</div>`)},180);
  try{
    if(!a)await vInicio();else if(a==='archivos'){aqui=null;await vArchivos()}else if(a==='a')await vCarpeta(decodeURIComponent(b[0]),'/'+b.slice(1).map(decodeURIComponent).join('/'),quieto===true);
    else if(a==='buscar'){if(!quieto)await vBuscar(q.get('c')||'')}else if(a==='fotos'){if(!quieto)await vFotos()}else if(a==='musica'){if(!quieto)await vMusica()}else if(a==='herramientas'){if(!quieto)vHerr()}
    else{aqui=null;++turno;await herramienta(a==='ajustes'?'ajustes':b[0],b[1],quieto===true)}
    clearTimeout(hueso);if(!quieto&&main)anima(antes,r)
  }catch(e){clearTimeout(hueso);if(['entrar','mudada','modo','espera'].includes(e.clase))throw e;if(e.codigo===0&&quieto)return;pinta(h`${cab('No se pudo abrir',1)}${vacio(e.clase==='red'?'mundo':'info',e.message,e.clase==='disco'?'Conéctalo otra vez y se abrirá solo.':e.clase==='red'?'Revisa que el dispositivo donde vive esté encendido y en la misma red.':'Puede que lo hayan movido o borrado.',h`<button class="boton fuerte" data-otra>Intentar de nuevo</button>`)}`);$('[data-atras]').onclick=()=>history.length>1?history.back():ir('#/');$('[data-otra]').onclick=()=>ruta()}
});
/** Botón atrás de Android: cierra lo que esté encima antes de cambiar de pantalla. */
window.atras=()=>{const f=$('.rapido');if(f){f.cierra();return true}const tl=$('.taller');if(tl&&!hayHoja()){tl.cierra();return true}if(hayHoja()){cierraHoja();return true}if(V.hayEditor()){V.cierraEditor();return true}if(V.hayVisor()){history.back();return true}if(sel.size){limpia();return true}if(location.hash&&location.hash!=='#/'){location.hash.startsWith('#/a/')?$('[data-atras]').click():history.back();return true}return false};

// ---- Pulso: poca cosa, pocas veces ----
let pulso=null,ritmo=null;const avisados=new Set();
async function late(){
  clearTimeout(ritmo);if(document.hidden)return;let hay=false;
  try{const p=await get('pulso');hay=S.tareas(p.tareas);
    for(const m of p.para||[])recibe(m);
    for(const s of p.esperan)if(!avisados.has(s.id)){avisados.add(s.id);pregunta({titulo:'¿Dejar entrar a este dispositivo?',texto:`${s.nombre} (${s.ip}) puso bien tu contraseña y espera tu permiso.`,boton:'Dejar entrar'}).then(ok=>post('sesion',{que:ok?'aprobar':'sacar',id:s.id}).catch(falla))}
    if(pulso&&(pulso.indice!==p.indice||pulso.discos!==p.discos)&&!hayHoja()&&!$('main textarea:focus,.taller,.rapido')&&!V.hayVisor()&&!V.hayEditor()&&!sel.size&&!S.subiendo()){if(pulso.discos!==p.discos||location.hash.startsWith('#/a/')||!location.hash||location.hash==='#/')recarga()}
    pulso=p}catch(e){}
  ritmo=setTimeout(late,hay?900:est.yo.ligero?9000:6000);
}
S.siEspera(()=>{clearTimeout(ritmo);ritmo=setTimeout(late,250)});
S.siTermina(x=>{late();if(aqui&&(!x.v||x.v===aqui.v)&&!S.subiendo())recarga();else if(!location.hash||location.hash==='#/')recarga()});
document.addEventListener('visibilitychange',()=>{if(!document.hidden&&main)late()});
addEventListener('popstate',()=>{if(V.hayVisor())V.cierraVisor()});addEventListener('hashchange',()=>{if(main)ruta()});
addEventListener('keydown',e=>{if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='k'&&main){e.preventDefault();return rapido()}if(e.target.matches('input,textarea,select')){if(e.key==='Escape')hayHoja()&&cierraHoja();return}if(e.key==='Escape'){if(hayHoja())cierraHoja();else if(sel.size)limpia()}else if(main&&e.key==='/'&&!hayHoja()){e.preventDefault();ir('#/buscar')}else if(sel.size&&!hayHoja()){const l=[...sel.values()];if(e.key==='Delete')borrar(l[0].v,l.map(x=>x.p));else if(e.key==='F2'&&l.length===1)opciones(l[0])}else if((e.ctrlKey||e.metaKey)&&e.key==='a'&&aqui){e.preventDefault();datos.forEach(x=>sel.set(x.p,x));marcas()}});
let arr=0;const sol=$('#soltar');addEventListener('dragenter',e=>{if(main&&e.dataTransfer.types.includes('Files')){arr++;sol.classList.add('si')}});addEventListener('dragleave',()=>{if(--arr<=0){arr=0;sol.classList.remove('si')}});addEventListener('dragover',e=>e.preventDefault());
addEventListener('drop',async e=>{e.preventDefault();arr=0;sol.classList.remove('si');if(!main)return;const d=aqui&&!aqui.lectura?aqui:{v:'nube',p:'/'};S.subir(d.v,d.p,await S.deArrastre(e.dataTransfer))});
addEventListener('paste',e=>{if(!main||e.target.matches('input,textarea')||!e.clipboardData.files.length)return;const d=aqui&&!aqui.lectura?aqui:{v:'nube',p:'/'};S.subir(d.v,d.p,e.clipboardData.files)});
addEventListener('beforeunload',e=>{if(S.subiendo())e.preventDefault()});

// ---- Entrar ----
function entrada(msj=''){
  main=null;V.calla();cierraTodas();clearTimeout(ritmo);const cod=(location.hash.match(/c=(\d{6})/)||[])[1];
  pon($('#todo'),h`<div class="puerta"><div><img src="/icono.svg" width="68" height="68" alt=""><h1>${est.yo.nombre||'Tu nube'}</h1><p class="tenue">Está en ${est.yo.equipo}. Solo tú puedes entrar.</p><form><label class="campo"><span>Contraseña</span><input type="password" name="c" autocomplete="current-password" autofocus></label><p class="error" role="alert">${msj}</p><button class="boton fuerte ancho">Entrar</button></form><p class="tenue chico" style="margin-top:18px">También puedes escribir aquí el código de 6 números que muestra "Conectar otro dispositivo".</p></div></div>`);
  const f=$('form'),e=$('.error');const va=async(d)=>{const b=$('button',f);b.disabled=true;b.textContent='Entrando…';try{const r=await post('entrar',d);history.replaceState(null,'','/');r.espera?esperar():arranca()}catch(x){e.textContent=x.message;b.disabled=false;b.textContent='Entrar';f.c.select()}};
  f.onsubmit=ev=>{ev.preventDefault();const c=f.c.value;if(c)va(/^\s*\d{3}\s?\d{3}\s*$/.test(c)?{codigo:c}:{clave:c})};if(cod)va({codigo:cod});
}
function esperar(){main=null;pon($('#todo'),h`<div class="puerta"><div>${ico('candado')}<h1>Falta tu permiso</h1><p class="tenue">Aprueba este dispositivo desde otro donde ya entraste a tu nube. Esta pantalla avanza sola.</p></div></div>`);const t=setInterval(async()=>{const y=await get('yo').catch(()=>null);if(y&&!y.espera){clearInterval(t);arranca()}},2500)}
siPierde(e=>{if(e.clase==='mudada'||e.clase==='modo')arranca();else if(main&&e.clase==='entrar')arranca()});
/** El diseño de color es de la nube: se ve igual en todos tus dispositivos. */
function colores(y){const c=y.color||'',p=y.propio?JSON.stringify(y.propio):'';guardaLocal('color',c);if(p)guardaLocal('propio',p);window.Tema.aplica()}
export async function arranca(){
  const m=location.hash.match(/local=([\w-]+)/);if(m){document.cookie=`nimbo_local=${m[1]}; path=/; SameSite=Strict`;history.replaceState(null,'','/')}
  let y;try{y=est.yo=await get('yo')}catch(e){main=null;pon($('#todo'),h`<div class="puerta"><div>${vacio('mundo',e.clase==='mudada'?'Tu nube se mudó':'No encuentro tu nube',e.clase==='mudada'?'Ahora vive en otro dispositivo. Entra por nimbo.local o abre la app: ella la encuentra sola.':'Revisa que el dispositivo donde vive esté encendido y en la misma red.',h`<button class="boton fuerte" data-o>Intentar de nuevo</button>`)}</div></div>`);$('[data-o]').onclick=arranca;return}
  if(y.ligero&&y.tipo==='local')document.documentElement.dataset.ligero='';window.Tema.ligero=y.ligero&&y.tipo==='local';colores(y);document.title=y.nombre||'Nimbo';
  if(y.tipo==='local'&&y.modo!=='principal'){main=null;return local(y)}
  if(y.espera)return esperar();if(!y.dentro)return entrada();
  if(!main){est.vista=false;armazon();if(location.hash.length>2)get('inicio').then(d=>{est.inicio=est.inicio||d;pon($('#riel .vive'),vive())}).catch(()=>{})}await ruta();late();Nativo&&Nativo.listo&&Nativo.listo();
}
arranca();
