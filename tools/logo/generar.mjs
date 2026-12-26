// Saca todos los iconos de LogEmAll (web, Android y Google Play) a partir de logo.mjs.
// Uso: node tools/logo/generar.mjs   (necesita playwright con Chromium, y Python con Pillow para los WebP;
//      si playwright no está en el proyecto, PLAYWRIGHT=/ruta/a/node_modules/)
import {createRequire} from "module"; import {writeFileSync,mkdirSync,rmSync,mkdtempSync} from "fs"; import {execFileSync} from "child_process"; import {tmpdir} from "os"; import {join,dirname} from "path"; import {fileURLToPath} from "url";
import {LOGOS,BODY,FOOT,CORAL,MASCOTA,rotulo} from "./logo.mjs";
const {chromium}=createRequire(process.env.PLAYWRIGHT||import.meta.url)("playwright");
const R=join(dirname(fileURLToPath(import.meta.url)),"../.."),RES=join(R,"android/app/src/main/res"),T=mkdtempSync(join(tmpdir(),"logo-"));
const S=(vb,inner,s=512)=>`<svg xmlns="http://www.w3.org/2000/svg" width="${s}" height="${s}" viewBox="${vb}">${inner}</svg>`;
const {crema,negro}=LOGOS;
const redondo=l=>`<defs><clipPath id="m"><rect width="512" height="512" rx="116"/></clipPath></defs><g clip-path="url(#m)"><rect width="512" height="512" fill="${l.bg}"/>${l.g()}</g>`;
const lleno=(l,s)=>`<rect width="512" height="512" fill="${l.bg}"/>${l.g(s)}`;
const suelto="40 40 432 432";   // la L sin fondo, recortada
const cuerpo="104 65 470 470";  // la L de la animación de carga

/* ---- Vectores de la web ---- */
writeFileSync(join(R,"icon.svg"),S("0 0 512 512",redondo(crema)));
writeFileSync(join(R,"logo.svg"),S(suelto,negro.g(),432));
writeFileSync(join(R,"mascota.svg"),S(cuerpo,MASCOTA,470));
writeFileSync(join(R,"rotulo.svg"),rotulo("#fff",CORAL,60));

/* ---- Imágenes ---- */
const b=await chromium.launch(),p=await b.newPage();
const foto=async(svg,px,out,trans=true)=>{await p.setViewportSize({width:px,height:px});await p.setContent(`<style>*{margin:0}svg{display:block;width:${px}px;height:${px}px}</style>${svg}`);await p.screenshot({path:out,omitBackground:trans});};
await foto(S("0 0 512 512",redondo(crema)),192,join(R,"icon-192.png"));
await foto(S("0 0 512 512",redondo(crema)),512,join(R,"icon-512.png"));
await foto(S("0 0 512 512",lleno(crema,.78)),512,join(R,"icon-maskable.png"),false);
await foto(S("0 0 512 512",lleno(crema)),180,join(R,"apple-touch-icon.png"),false);
await foto(S("0 0 512 512",lleno(crema)),120,join(R,"logemall_icon.png"),false);      // pantalla de consentimiento de Google
await foto(S("0 0 512 512",lleno(crema)),512,join(R,"play/icono-512.png"),false);
const webp=[];
for(const [d,k] of [["mdpi",1],["hdpi",1.5],["xhdpi",2],["xxhdpi",3],["xxxhdpi",4]])for(const [n,l] of [["ic_launcher",crema],["ic_launcher_negro",negro]]){
 const dir=join(RES,"mipmap-"+d);mkdirSync(dir,{recursive:true});
 await foto(S("-12 -12 536 536",redondo(l)),48*k,join(dir,n+".png"));                  // Android 7
 const t=join(T,`${n}-${d}.png`);await foto(S("-128 -128 768 768",l.g()),108*k,t);webp.push(t,join(dir,n+"_foreground.webp"));   // 108 dp, lo visible son 72
}
const t=join(T,"logo.png");await foto(S(suelto,negro.g()),640,t);mkdirSync(join(RES,"drawable-nodpi"),{recursive:true});webp.push(t,join(RES,"drawable-nodpi/logo.webp"));
const mt=join(T,"mascota.png");await foto(S(cuerpo,MASCOTA),470,mt);webp.push(mt,join(RES,"drawable-nodpi/mascota.webp"));
await b.close();
execFileSync("python3",["-c","import sys;from PIL import Image\na=sys.argv[1:]\nfor i in range(0,len(a),2):Image.open(a[i]).save(a[i+1],lossless=True,quality=100,method=6)",...webp]);
rmSync(T,{recursive:true});

/* ---- Vectores de Android (un color): hueco del pliegue y ojos recortados ---- */
const borde=r=>{const P=[[205,503],[300,492],[332,392],[446,374]],o=[];for(let i=0;i<=28;i++){const t=i/28,u=1-t,q=j=>u*u*u*P[0][j]+3*u*u*t*P[1][j]+3*u*t*t*P[2][j]+t*t*t*P[3][j],d=j=>3*(u*u*(P[1][j]-P[0][j])+2*u*t*(P[2][j]-P[1][j])+t*t*(P[3][j]-P[2][j])),n=Math.hypot(d(0),d(1));o.push([q(0)-d(1)/n*r,q(1)+d(0)/n*r]);}
 for(let a=75;a>=0;a-=15)o.push([446+r*Math.cos(a*Math.PI/180),374+r*Math.sin(a*Math.PI/180)]);
 const k=o.findIndex(v=>v[1]<=503),[A,B]=[o[k-1],o[k]],c=(A[1]-503)/(A[1]-B[1]);return [[A[0]+(B[0]-A[0])*c,503],...o.slice(k)];};
const f=n=>+n.toFixed(1),pie=r=>"M"+borde(r).map(v=>v.map(f).join(",")).join("L")+"L498,374C522,374 541,388 541,412C541,462 500,503 440,503Z";
const rr=(x,y,w,h,r)=>`M${f(x+r)},${f(y)}h${f(w-2*r)}a${r},${r} 0 0 1 ${r},${r}v${f(h-2*r)}a${r},${r} 0 0 1 ${-r},${r}h${f(2*r-w)}a${r},${r} 0 0 1 ${-r},${-r}v${f(2*r-h)}a${r},${r} 0 0 1 ${r},${-r}z`;
const L1=(r,g=0)=>BODY.replace(/z$/,"Z")+rr(233-g/2,284-g/2,24+g,46+g,11+g/2)+rr(284-g/2,284-g/2,24+g,46+g,11+g/2)+pie(r);
const chispas=[[396,152,-68],[427,179,-32],[435,220,8]].map(([x,y,a])=>`<group android:translateX="${x}" android:translateY="${y}" android:rotation="${a}"><path android:fillColor="#FFFFFF" android:pathData="${rr(-21,-11,42,22,8)}" /></group>`).join("\n        ");
const vec=(com,w,h,vw,vh,s,x,y,in_)=>`<?xml version="1.0" encoding="utf-8"?>
<!-- ${com} (sale de tools/logo/generar.mjs) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${w}dp" android:height="${h}dp" android:viewportWidth="${vw}" android:viewportHeight="${vh}">
    <group android:scaleX="${s}" android:scaleY="${s}" android:translateX="${x}" android:translateY="${y}">
        ${in_}
    </group>
</vector>
`;
const ruta=d=>`<path android:fillColor="#FFFFFF" android:fillType="evenOdd" android:pathData="${d}" />`;
// Icono temático: 45 dp de alto, como los de Google, con ojos y pliegue algo más abiertos para que se lean
writeFileSync(join(RES,"drawable/ic_launcher_monochrome.xml"),vec("Icono temático de Material You: la L de LogEmAll en un color",108,108,432,432,.44,65.5,84,ruta(L1(13,5))+"\n        "+chispas));
// Notificaciones y widgets: solo la L, con ojos y pliegue algo más grandes para que se vean en 24 dp
writeFileSync(join(RES,"drawable/ic_stat_logo.xml"),vec("La L de LogEmAll en un color, para la barra de estado y los widgets",24,24,24,24,.0535,-6.457,-4.05,ruta(L1(15,8))));
// Rótulo: 200 × 80 dp es lo que pide la pantalla de arranque de Android 12
const trazos=[...rotulo("#FFFFFF",CORAL).matchAll(/<path d="([^"]+)"[^>]*stroke="([^"]+)"|<circle cx="([^"]+)" cy="([^"]+)" r="([^"]+)"[^>]*stroke="([^"]+)"/g)].map(m=>m[1]?[m[1],m[2]]:[`M${m[3]-m[5]} ${m[4]}a${m[5]} ${m[5]} 0 1 1 ${2*m[5]} 0a${m[5]} ${m[5]} 0 1 1 ${-2*m[5]} 0z`,m[6]])
 .map(([d,c])=>`<path android:strokeColor="${c}" android:strokeWidth="35" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="${d}" />`).join("\n        ");
writeFileSync(join(RES,"drawable/rotulo.xml"),vec("Rótulo «LogEmAll», dibujado a trazo",246,60,1049,256,1,0,184,trazos));
writeFileSync(join(RES,"drawable/rotulo_arranque.xml"),vec("Rótulo «LogEmAll» para la pantalla de arranque",200,80,200,80,.14,26.6,47.9,trazos));
console.log("listo");
