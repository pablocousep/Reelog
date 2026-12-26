// Logo de LogEmAll: el personaje «L» y el rótulo, dibujados a mano (sin tipografías ni imágenes de terceros).
// Coordenadas propias, encajadas en un lienzo de 512. Los archivos se sacan con generar.mjs.
export const BODY="M208 97C292 98 353 162 353 240C353 292 326 330 326 358Q326 374 342 374H446C332 392 300 492 205 503C160 500 134 452 152 402L220 186C231 150 226 118 208 97z";
export const FOOT="M205 503H440C500 503 541 462 541 412C541 388 522 374 498 374H350L190 470z";
export const PLI="M205 503C300 492 332 392 446 374";
const PLS="M150 520C300 500 336 396 452 372L640 338";
const lin=(id,x1,y1,x2,y2,s)=>`<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}">${s.map(([o,c])=>`<stop offset="${o}" stop-color="${c}"/>`).join("")}</linearGradient>`;
const blur=(id,d)=>`<filter id="${id}" filterUnits="userSpaceOnUse" x="-100" y="-100" width="900" height="900"><feGaussianBlur stdDeviation="${d}"/></filter>`;
const chispa=(x,y,a,c,w=40,h=19)=>`<rect x="${-w/2}" y="${-h/2}" width="${w}" height="${h}" rx="7" fill="${c}" transform="translate(${x} ${y}) rotate(${a})"/>`;
export const CH=c=>chispa(396,152,-68,c)+chispa(427,179,-32,c)+chispa(435,220,8,c);
export const ojos=c=>`<rect x="233" y="284" width="24" height="46" rx="11" fill="${c}"/><rect x="284" y="284" width="24" height="46" rx="11" fill="${c}"/>`;
// p = colores {b: cuerpo, f: pie, r: brillo, s: sombra del pliegue, h: halo, ho: opacidad del halo}
export const cristal=(i,p)=>`<defs>${lin(i+"b",250,97,250,503,p.b)}${lin(i+"f",220,500,541,390,p.f)}${lin(i+"r",150,300,360,260,[[0,p.r],[.55,p.r+"88"],[1,p.r+"30"]])}${lin(i+"q",300,0,500,0,[[0,p.r+"00"],[.35,p.r+"33"],[1,p.r]])}${lin(i+"t",150,0,420,0,[[0,p.r+"cc"],[1,p.r+"00"]])}${blur(i+"1",7)}${blur(i+"2",15)}${blur(i+"3",24)}<clipPath id="${i}cb"><path d="${BODY}"/></clipPath><clipPath id="${i}cf"><path d="${FOOT}"/></clipPath></defs>
<g filter="url(#${i}3)" opacity="${p.ho??.4}"><path d="${BODY}${FOOT}" fill="${p.h}"/></g>
<g clip-path="url(#${i}cf)"><path d="${FOOT}" fill="url(#${i}f)"/><path d="${PLS}" fill="none" stroke="${p.s}" stroke-width="64" filter="url(#${i}2)" opacity=".95"/><path d="${PLS}" fill="none" stroke="${p.s}" stroke-width="26" filter="url(#${i}1)" opacity=".9"/><path d="${FOOT}" fill="none" stroke="url(#${i}q)" stroke-width="22" filter="url(#${i}1)" opacity=".85"/><path d="M205 503H440" stroke="${p.r}" stroke-width="12" filter="url(#${i}1)" opacity=".55"/><path d="${FOOT}" fill="none" stroke="url(#${i}q)" stroke-width="3" opacity=".7"/></g>
<g clip-path="url(#${i}cb)"><path d="${BODY}" fill="url(#${i}b)"/><path d="${BODY}" fill="none" stroke="url(#${i}r)" stroke-width="21" filter="url(#${i}1)" opacity=".85"/><path d="${PLI}" fill="none" stroke="${p.r}" stroke-width="44" filter="url(#${i}2)" opacity=".8"/><path d="M152 402L220 186C231 150 226 118 208 97M152 402C134 452 160 500 205 503" fill="none" stroke="${p.r}" stroke-width="9" filter="url(#${i}1)" opacity=".9"/><path d="${BODY}" fill="none" stroke="${p.r}" stroke-width="2.5" opacity=".55"/></g>`;
export const enc=(g,s=.91)=>`<g transform="translate(256 258) scale(${s}) translate(-345 -302)">${g}</g>`;
const h=c=>[1,3,5].map(i=>parseInt(c.slice(i,i+2),16)),mix=(a,b,t)=>"#"+h(a).map((v,i)=>Math.round(v+(h(b)[i]-v)*t).toString(16).padStart(2,"0")).join("");
const W="#FFFFFF",K="#000000";
// L clara sobre color: las sombras salen del propio fondo
const clara=(bg,t=bg)=>({b:[[0,W],[.35,mix(W,t,.07)],[.62,mix(W,t,.26)],[.8,mix(W,t,.18)],[1,W]],f:[[0,mix(W,t,.05)],[.45,mix(W,t,.4)],[1,W]],r:W,s:mix(t,K,.18),h:mix(bg,K,.55),ho:.28});
// L oscura sobre fondo claro
const oscura=(k,bg)=>({b:[[0,mix(k,W,.2)],[.35,mix(k,W,.09)],[.62,k],[.8,mix(k,W,.03)],[1,mix(k,W,.14)]],f:[[0,mix(k,W,.12)],[.45,mix(k,W,.06)],[1,mix(k,W,.22)]],r:mix(k,W,.3),s:mix(k,K,.75),h:mix(bg,K,.5),ho:.16});
export const CORAL="#FF5147",NEGRO="#0B0B0D",CREMA="#F6F1E7",TINTA="#17171B";
// Los dos logos: «crema» (L oscura, icono principal) y «negro» (L blanca, dentro de la app)
export const LOGOS={
 crema:{bg:CREMA,g:s=>enc(cristal("c",oscura(TINTA,CREMA))+ojos(W)+CH(CORAL),s)},
 negro:{bg:NEGRO,g:s=>enc(cristal("n",clara(NEGRO,"#8E93A6"))+ojos(NEGRO)+CH(CORAL),s)},
};
// La L blanca sin ojos ni chispas ni halo (en sus coordenadas): la animación de carga los dibuja aparte para poder moverlos
export const MASCOTA=cristal("n",clara(NEGRO,"#8E93A6")).replace(/<g filter="url\(#n3\)"[\s\S]*?<\/g>/,"").replace(/<filter id="n3"[\s\S]*?<\/filter>/,"");
// Rótulo propio, dibujado a trazo (sin tipografías de terceros)
export const rotulo=(c1,c2,h=60)=>{const p=(d,c)=>`<path d="${d}" fill="none" stroke="${c}" stroke-width="35" stroke-linecap="round" stroke-linejoin="round"/>`;let x=18,o="";
 o+=p(`M${x} -162V-18H${x+78}`,c1);x+=78+34;                      // L
 o+=`<circle cx="${x+53}" cy="-68" r="53" fill="none" stroke="${c1}" stroke-width="35"/>`;x+=106+47; // o
 o+=`<circle cx="${x+53}" cy="-68" r="53" fill="none" stroke="${c1}" stroke-width="35"/>`+p(`M${x+106} -119V-6A53 50 0 0 1 ${x+14} 28`,c1);x+=106+54; // g
 o+=p(`M${x+88} -162H${x}V-18H${x+88}M${x} -91H${x+78}`,c1);x+=88+52; // E
 o+=p(`M${x} -119V-18M${x} -76A43 43 0 0 1 ${x+86} -76V-18M${x+86} -76A43 43 0 0 1 ${x+172} -76V-18`,c1);x+=172+46; // m
 o+=p(`M${x} -18L${x+64} -162L${x+128} -18M${x+26} -62H${x+102}`,c2);x+=128+48; // A
 o+=p(`M${x} -162V-18`,c2);x+=54;o+=p(`M${x} -162V-18`,c2);x+=18;
 return `<svg xmlns="http://www.w3.org/2000/svg" width="${Math.round(h*x/256)}" height="${h}" viewBox="0 -184 ${x} 256">${o}</svg>`};
