// Mock-ups for the recommendations page of Metron 0.2: invented values, not app code.
const P={gear:'<path fill="currentColor" fill-rule="evenodd" stroke="none" d="M9.81,4.10 L10.22,1.35 L13.78,1.35 L14.19,4.10 L16.04,4.86 L18.27,3.21 L20.79,5.73 L19.14,7.96 L19.90,9.81 L22.65,10.22 L22.65,13.78 L19.90,14.19 L19.14,16.04 L20.79,18.27 L18.27,20.79 L16.04,19.14 L14.19,19.90 L13.78,22.65 L10.22,22.65 L9.81,19.90 L7.96,19.14 L5.73,20.79 L3.21,18.27 L4.86,16.04 L4.10,14.19 L1.35,13.78 L1.35,10.22 L4.10,9.81 L4.86,7.96 L3.21,5.73 L5.73,3.21 L7.96,4.86z M15.4,12a3.4,3.4 0 1 0 -6.8,0a3.4,3.4 0 1 0 6.8,0z"/>',go:'<path d="m9 5 7 7-7 7"/>',head:'<path d="M4 14v-2a8 8 0 0 1 16 0v2M4 14h3v6H4zM17 14h3v6h-3z"/>',map:'<path d="M12 21s7-7 7-12a7 7 0 0 0-14 0c0 5 7 12 7 12z"/><circle cx="12" cy="9" r="2.5"/>',cell:'<path d="M5 20v-4M10 20v-8M15 20V8M20 20V4"/>',music:'<path d="M9 18V5l11-2v13"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="17.5" cy="16" r="2.5"/>',pie:'<circle cx="12" cy="12" r="9"/><path d="M12 3v9h9"/>',time:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',bell:'<path d="M6 17V11a6 6 0 0 1 12 0v6l2 2H4zM10 21h4"/>',bat:'<rect x="6" y="5" width="12" height="16" rx="2"/><path d="M10 2.5h4"/>'};
const S=n=>`<svg viewBox="0 0 24 24" aria-hidden="true">${P[n]}</svg>`;
const ic=(n,c)=>`<span class="ic" style="background:${c}">${S(n)}</span>`;
const R={
 pods:{i:ic('head','#5a3ec8'),t:'LibrePods hält das Handy wach',d:'App beenden',v:'2 h 22 min',n:'4 min',p:3,w:'Seit dem Laden um 06:37, der Bildschirm war dabei aus. Hilft Beenden nicht: Akkunutzung auf „Eingeschränkt“.',k:'bad',h:'Bis zum nächsten Laden ausblenden'},
 maps:{i:ic('map','#1c7a3d'),t:'Organic Maps braucht dreimal so viel wie sonst',d:'Standort nur bei Nutzung erlauben',v:'620 mAh',n:'190 mAh',p:31,w:'GPS lief 9 h, sonst 1 h. Auf dem Bildschirm war die App nicht länger als sonst.',k:'warn',h:'7 Tage ausblenden'},
 cell:{i:ic('cell','#1769aa'),t:'An Werktagen oft schwacher Empfang',d:'WLAN-Telefonie einschalten',v:'38 %',n:'6 %',p:16,nl:'Wochenende',w:'Bei schwachem Empfang sendet das Handy stärker. Mobilfunk brauchte an Werktagen 14 % des Akkus, am Wochenende 5 %.',k:'warn',h:'4 Wochen ausblenden'}};
const cmp=(r)=>`<div class="cmp"><span>Gemessen</span><span><i style="width:100%"></i></span><span>${r.v}</span><span>${r.nl||'Normal'}</span><span class="n"><i style="width:${r.p}%"></i></span><span>${r.n}</span></div>`;
const two=r=>`<p class="s">Gemessen <span class="b">${r.v}</span>, ${r.nl?'am Wochenende':'normal'} <span class="b">${r.n}</span></p>`;
const bar=`<header><h1>Hinweise</h1><button class="ib" aria-label="Einstellungen">${S('gear')}</button></header>`;
const nav=n=>`<nav>${[['Überblick','pie'],['Verlauf','time'],['Hinweise','bell'],['Akku','bat']].map(([l,i])=>`<div class="${l=='Hinweise'?'on':''}"><span>${S(i)}${l=='Hinweise'?`<em>${n}</em>`:''}</span>${l}</div>`).join('')}</nav>`;
const btns=r=>`<div class="btns"><button class="btn f">Erledigt, nachmessen</button><button class="btn">Ist in Ordnung</button><button class="btn">${r.h}</button></div>`;
const card=r=>`<section class="card ${r.k}"><div class="top">${r.i}<div><p class="s">${r.t}</p><p class="do">${r.d}</p></div>${S('go')}</div>${two(r)}<p class="s">${r.w}</p>${btns(r)}</section>`;
const done=`<h2 class="h">Befolgt</h2><section class="card ok"><div class="top">${ic('music','#111827')}<div><p class="do">Hat geholfen: Tidal</p><p class="s">Mobile Daten im Hintergrund, am Tag: vorher 283 MB, seit dem 18. Dez. 12 MB</p></div></div></section>`;
const row=(r,x)=>`<button class="row">${r.i}<div><p class="b">${r.d}</p><p class="s">${r.t}</p><p class="s">${r.v}, ${r.nl?'am Wochenende':'sonst'} ${r.n}</p></div>${S('go')}</button>`;
const rowDone=`<h2 class="h">Befolgt</h2><div class="group"><button class="row">${ic('music','#111827')}<div><p class="b">Tidal: hat geholfen</p><p class="s">283 MB am Tag, seit dem 18. Dez. 12 MB</p></div>${S('go')}</button></div>`;
const rows=`<h2 class="h">Heute</h2><div class="group strong">${row(R.pods)}</div><h2 class="h">7 Tage</h2><div class="group">${row(R.maps)}</div><h2 class="h">Ab 4 Wochen</h2><div class="group">${row(R.cell)}</div>${rowDone}`;
const sheet=r=>`<div class="scrim"></div><div class="sheet"><div class="grip"></div><div class="top">${r.i}<div><p class="s">${r.t}</p><p style="font-size:1.25rem">${r.d}</p></div></div>${cmp(r)}<p class="s">${r.w}</p><p class="s">Normal ist der mittlere Wert deiner letzten 6 Wochen.</p><div class="btns" style="flex-direction:column;align-items:flex-start"><button class="btn f">Erledigt, nachmessen</button><button class="btn">Ist in Ordnung</button><button class="btn">${r.h}</button></div></div>`;
const seg=k=>`<div class="seg">${['Heute 1','7 Tage 1','4 Wochen 1'].map((l,i)=>`<button class="${i==k?'on':''}">${l}</button>`).join('')}</div>`;
const big=r=>`<section class="card ${r.k}"><div class="top">${r.i}<div><p class="s">${r.t}</p><p class="do">${r.d}</p></div>${S('go')}</div>${cmp(r)}<p class="s">${r.w}</p>${btns(r)}</section>`;
const pages={
 a1:()=>bar+`<main><h2 class="h">Heute</h2>${card(R.pods)}<h2 class="h">7 Tage</h2>${card(R.maps)}</main>`+nav(3),
 a2:()=>bar+`<main><h2 class="h">Ab 4 Wochen</h2>${card(R.cell)}${done}</main>`+nav(3),
 b1:()=>bar+`<main>${rows}</main>`+nav(3),
 b2:()=>bar+`<main>${rows}</main>`+nav(3)+sheet(R.maps),
 c1:()=>bar+`<main>${seg(1)}${big(R.maps)}<p class="s">Verglichen mit deinen letzten 6 Wochen.</p></main>`+nav(3),
 c2:()=>bar+`<main>${seg(2)}${big(R.cell)}${done}</main>`+nav(3)};
document.body.innerHTML=pages[location.hash.slice(1)||'a1']();
