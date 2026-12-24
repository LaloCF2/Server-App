// Colores de la nube. Corre antes de pintar nada, para que nunca parpadee en el tema equivocado.
(function(){
if(!Array.prototype.flatMap)Array.prototype.flatMap=function(f){return[].concat.apply([],this.map(f))};
var P={
 papel:{n:'Papel picado',h:236,s:1,a:'#e4007c',b:'#2b34a8',u:['#e4007c','#7a5cff','#0fa9a4','#ff9417']},
 boreal:{n:'Aurora boreal',h:197,s:1,a:'#0a7d62',b:'#14608a',u:['#19e6a0','#17b8d4','#7b5cff','#a8ff78']},
 oceano:{n:'Océano',h:214,s:1,a:'#0b67cc',b:'#0d4f9e',u:['#22b8ff','#3d6bff','#1de0d0','#8fd8ff']},
 atardecer:{n:'Atardecer',h:322,s:.85,a:'#d43d1a',b:'#7b2d8e',u:['#ff7a3c','#ff3d7f','#a43bff','#ffc24a']},
 uva:{n:'Uva',h:266,s:1,a:'#7c3aed',b:'#5b2bb0',u:['#9b5cff','#ff5ce1','#5b6cff','#c7a2ff']},
 nopal:{n:'Nopal',h:146,s:.75,a:'#2c7a30',b:'#23613c',u:['#5fd068','#c5e84b','#17b897','#2f9e62']},
 cereza:{n:'Cereza',h:346,s:.8,a:'#c8102e',b:'#861437',u:['#ff4d6d','#ff9a5c','#c2185b','#ff8fab']},
 cempasuchil:{n:'Cempasúchil',h:30,s:.8,a:'#ad4e08',b:'#8a3b12',u:['#ffb020','#ff7a1a','#ff4d4d','#ffe08a']},
 grafito:{n:'Grafito',h:222,s:.22,a:'#46546b',b:'#3b475a',u:['#8fa3bf','#b8c4d6','#6b7d99','#dfe6ef']}
};
function leer(k,d){try{return localStorage.getItem(k)||d}catch(e){return d}}
function rgb(x){x=x.replace('#','');return[0,2,4].map(function(i){return parseInt(x.substr(i,2),16)})}
function hex(c){return'#'+c.map(function(v){return('0'+Math.max(0,Math.min(255,Math.round(v))).toString(16)).slice(-2)}).join('')}
function deHsl(h,s,l){s=Math.min(1,s);var a=s*Math.min(l,1-l),f=function(n){var k=(n+h/30)%12;return l-a*Math.max(-1,Math.min(k-3,9-k,1))};return[f(0)*255,f(8)*255,f(4)*255]}
function aHsl(c){var r=c[0]/255,g=c[1]/255,b=c[2]/255,M=Math.max(r,g,b),m=Math.min(r,g,b),l=(M+m)/2,d=M-m;if(!d)return[0,0,l];var s=d/(1-Math.abs(2*l-1)),h=M===r?((g-b)/d+6)%6:M===g?(b-r)/d+2:(r-g)/d+4;return[h*60,s,l]}
function luz(c){var q=c.map(function(v){v/=255;return v<=.03928?v/12.92:Math.pow((v+.055)/1.055,2.4)});return .2126*q[0]+.7152*q[1]+.0722*q[2]}
function contraste(a,b){var x=luz(a),y=luz(b);return(Math.max(x,y)+.05)/(Math.min(x,y)+.05)}
/** Mueve la luz del color hasta que se lea bien sobre el fondo. */
function legible(c,fondo,min,paso){var x=aHsl(c);for(var i=0;i<60&&contraste(c,fondo)<min;i++){x[2]=Math.max(0,Math.min(1,x[2]+paso));c=deHsl(x[0],x[1],x[2])}return c}
var mq=matchMedia('(prefers-color-scheme: dark)');
function noche(){var m=leer('tema','');if(m)return m==='noche';try{if(window.Nativo&&Nativo.noche)return!!Nativo.noche()}catch(e){}return mq.matches}
function paleta(){var k=leer('color','papel');if(k==='propio')try{var c=JSON.parse(leer('propio',''));if(c&&/^#[0-9a-f]{6}$/i.test(c.a)&&c.u.length>2&&c.u.every(function(x){return/^#[0-9a-f]{6}$/i.test(x)})){var h=aHsl(rgb(c.u[1]));return{n:'A tu gusto',h:h[0],s:Math.min(1,h[1]*1.1),a:c.a,b:hex(legible(rgb(c.u[1]),[255,255,255],5,-.02)),u:[c.u[0],c.u[1],c.u[2],c.u[0]]}}}catch(e){}return P[k]||P.papel}
function aplica(){
 var n=noche(),p=paleta(),d=document.documentElement,E=d.style,h=p.h,s=p.s,v={},H=function(S,L){return deHsl(h,S*s,L)},B=[255,255,255];
 if(n){v={fondo:H(.55,.145),papel:H(.49,.208),alto:H(.48,.27),tinta:H(1,.975),tenue:H(.47,.79),linea:H(.45,.325)}}
 else{v={fondo:H(.6,.955),papel:B,alto:H(.6,.975),tinta:H(.5,.18),tenue:H(.24,.4),linea:H(.42,.885)}}
 v.acento=legible(rgb(p.a),B,4.6,-.015);v['acento-texto']=legible(rgb(p.a),n?v.papel:v.fondo,4.8,n?.02:-.015);
 v.anil=n?legible(rgb(p.b),v.papel,5,.02):rgb(p.b);v.repisa=n?legible(rgb(p.b),v.fondo,2.6,.02):rgb(p.b);
 for(var k in v)E.setProperty('--'+k,hex(v[k]));
 var a=auroraModo();E.setProperty('--vidrio','rgba('+v.papel.map(Math.round).join()+','+(a==='no'?1:n?.8:.78)+')');
 d.dataset.tema=n?'noche':'dia';d.dataset.mov=leer('mov','');d.dataset.aurora=a;E.setProperty('--z',{chica:.92,grande:1.12}[leer('letra','')]||1);E.setProperty('--foto-lado',{chicas:'78px',grandes:'170px'}[leer('fotosLado','')]||'108px');
 var f=hex(v.fondo),m=document.querySelector('meta[name=theme-color]');if(m)m.content=f;
 try{window.Nativo&&Nativo.pintar&&Nativo.pintar(f,n)}catch(e){}
 T.colores=p.u.map(rgb);T.esNoche=n;dispatchEvent(new Event('tema'))}
function auroraModo(){var a=leer('aurora','');if(a)return a;return T.ligero?'quieta':'viva'}
var T=window.Tema={P:P,aplica:aplica,noche:noche,ligero:false,colores:[],esNoche:false,modo:auroraModo,paleta:paleta,pon:function(k,x){try{x?localStorage.setItem(k,x):localStorage.removeItem(k)}catch(e){}aplica()},leer:leer};
aplica();
// El sistema cambió de claro a oscuro con la página abierta
if(mq.addEventListener)mq.addEventListener('change',aplica);else mq.addListener(aplica);
document.addEventListener('visibilitychange',function(){if(!document.hidden&&noche()!==T.esNoche)aplica()});
})();
