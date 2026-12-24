// El botón sirve desde el primer instante, sin esperar a que conteste nada.
(function(){
var a=document.getElementById('ir'),n=(+location.port||4848)+1;
function pon(p){a.href='https://'+location.hostname+':'+p+'/'+location.hash}
pon(n);
var u=navigator.userAgent,A=document.getElementById('a'),B=document.getElementById('b');
if(/iPhone|iPad|Macintosh.*Safari/.test(u)&&!/Chrome|CriOS/.test(u)){A.textContent='Mostrar detalles';B.textContent='visitar este sitio web'}
else if(/Firefox/.test(u)){A.textContent='Avanzado';B.textContent='Aceptar el riesgo y continuar'}
else if(/SamsungBrowser|Edg/.test(u)){A.textContent='Avanzado'}
var x=new XMLHttpRequest();x.open('GET','/api/hola');x.onload=function(){try{var h=JSON.parse(x.responseText);pon(h.puerto);if(h.nombre){document.title='Entrar a '+h.nombre;document.getElementById('t').textContent=h.nombre;document.getElementById('d').textContent='Está en '+h.equipo+'. Falta un paso: abrir la conexión cifrada.'}}catch(e){}};x.send();
})()
