(function(){var t='';try{t=localStorage.getItem('tema')||''}catch(e){}
var n=t?t==='noche':matchMedia('(prefers-color-scheme: dark)').matches;
document.documentElement.dataset.tema=n?'noche':'dia';
var m=document.querySelector('meta[name=theme-color]');if(m)m.content=n?'#11143a':'#eceffa'})()
