// Aurora de fondo. Se calcula en un lienzo diminuto y el navegador lo estira: sale difuminada gratis y casi no gasta.
let c,x,img,W=0,H=0,reloj=0,t=Math.random()*900,lento=0,antes=0;
const B=[.1,.3,.2,.36],F=[1,.85,.6,.5],quieto=matchMedia('(prefers-reduced-motion: reduce)');
function mide(){const ancha=innerWidth>innerHeight,w=ancha?88:46,h=ancha?52:80;if(w!==W||h!==H){W=c.width=w;H=c.height=h;img=x.createImageData(W,H)}}
function dibuja(){
  const T=window.Tema,C=T.colores,D=img.data,n=T.esNoche,K=n?.95:.62,TOPE=n?.56:.4,A=W/H*1.3;if(!C.length)return;
  for(let i=0;i<W;i++){const u=i/W*A;
    const cen=[],lum=[];for(let k=0;k<4;k++){const f=k*1.7;cen[k]=B[k]+.085*Math.sin(u*2.6+t*.13+f)+.045*Math.sin(u*6.1-t*.19+f*2);lum[k]=F[k]*(n&&k===3?.45:1)*(.58+.42*Math.sin(u*3.7+t*.21+f*3)*Math.sin(u*1.9-t*.11+f))*(.84+.16*Math.sin(u*27+2*Math.sin(u*7+t*.27)+t*.6+f))}
    for(let j=0;j<H;j++){const v=j/H;let s=0,r=0,g=0,b=0;
      for(let k=0;k<4;k++){const d=v-cen[k],q=d>0?d*11:d*-3.6,m=1/(1+q*q),L=lum[k]*m*m;s+=L;r+=L*C[k][0];g+=L*C[k][1];b+=L*C[k][2]}
      const e=v<.38?1:Math.max(.12,1-(v-.38)*1.75),a=Math.min(TOPE,1-1/(1+s*K*1.35))*e,o=(j*W+i)*4;D[o]=r/s;D[o+1]=g/s;D[o+2]=b/s;D[o+3]=a*255}}
  x.putImageData(img,0,0)}
function sigue(){clearTimeout(reloj);const viva=window.Tema.modo()==='viva'&&!quieto.matches&&!document.hidden&&!document.querySelector('#visor,.editor');
  if(viva)reloj=setTimeout(()=>requestAnimationFrame(z=>{const ya=performance.now();if(antes&&ya-antes>240)lento++;else lento=Math.max(0,lento-.2);antes=ya;t+=.075;dibuja();if(lento<12)sigue()}),66);else{antes=0;if(!document.hidden&&window.Tema.modo()==='viva'&&!quieto.matches)reloj=setTimeout(sigue,900)}}
export function aurora(){
  const m=window.Tema.modo();if(m==='no'){clearTimeout(reloj);c&&c.remove();c=null;W=0;return}
  if(!c){c=document.createElement('canvas');c.id='aurora';c.setAttribute('aria-hidden','true');x=c.getContext('2d');document.body.prepend(c)}mide();dibuja();lento=0;antes=0;sigue()}
addEventListener('tema',aurora);addEventListener('resize',()=>{if(c){mide();dibuja()}});document.addEventListener('visibilitychange',()=>{if(c&&!document.hidden){antes=0;sigue()}});quieto.addListener&&quieto.addListener(aurora);aurora();
