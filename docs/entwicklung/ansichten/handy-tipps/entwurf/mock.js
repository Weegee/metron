// Mock-ups for "settings for your phone" (0.4): invented values, not app code. index.html#a, #b, #c; add ,check for the layout check.
const P={back:'<path d="M20 12H5M11 6l-6 6 6 6"/>',go:'<path d="m9 5 7 7-7 7"/>',cloud:'<path d="M7 18a4.5 4.5 0 0 1 0-9 6 6 0 0 1 11.5 1.5A3.8 3.8 0 0 1 17.5 18z"/>',music:'<path d="M9 18V5l11-2v13"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="17.5" cy="16" r="2.5"/>',bag:'<path d="M5 8h14l-1 12H6zM9 8V6a3 3 0 0 1 6 0v2"/>',train:'<rect x="6" y="3" width="12" height="14" rx="3"/><path d="M6 11h12M9 21l2-4M15 21l-2-4"/>',pie:'<circle cx="12" cy="12" r="9"/><path d="M12 3v9h9"/>',time:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',bell:'<path d="M6 17V11a6 6 0 0 1 12 0v6l2 2H4zM10 21h4"/>',bat:'<rect x="6" y="5" width="12" height="16" rx="2"/><path d="M10 2.5h4"/>',
gear:'<path fill="currentColor" fill-rule="evenodd" stroke="none" d="M9.81,4.10 L10.22,1.35 L13.78,1.35 L14.19,4.10 L16.04,4.86 L18.27,3.21 L20.79,5.73 L19.14,7.96 L19.90,9.81 L22.65,10.22 L22.65,13.78 L19.90,14.19 L19.14,16.04 L20.79,18.27 L18.27,20.79 L16.04,19.14 L14.19,19.90 L13.78,22.65 L10.22,22.65 L9.81,19.90 L7.96,19.14 L5.73,20.79 L3.21,18.27 L4.86,16.04 L4.10,14.19 L1.35,13.78 L1.35,10.22 L4.10,9.81 L4.86,7.96 L3.21,5.73 L5.73,3.21 L7.96,4.86z M15.4,12a3.4,3.4 0 1 0 -6.8,0a3.4,3.4 0 1 0 6.8,0z"/>'};
const S=n=>`<svg viewBox="0 0 24 24" aria-hidden="true">${P[n]}</svg>`;
const ic=(n,c)=>`<span class="ic" style="background:${c}">${S(n)}</span>`;
const btn=(t,k='')=>`<button class="btn ${k}"><span>${t}</span></button>`;
const bar=(t,gear=true)=>`<header><h1>${t}</h1>${gear?`<button class="ib" aria-label="Einstellungen">${S('gear')}</button>`:''}</header>`;
const backBar=(t,icon='')=>`<header class="back"><button class="ib" aria-label="Zurück">${S('back')}</button>${icon}<h1 style="padding-left:${icon?12:4}px">${t}</h1></header>`;
const nav=(on,n)=>`<nav>${[['Überblick','pie'],['Verlauf','time'],['Hinweise','bell'],['Akku','bat']].map(([l,i])=>`<div class="${l==on?'on':''}"><span>${S(i)}${l=='Hinweise'&&n?`<em>${n}</em>`:''}</span>${l}</div>`).join('')}</nav>`;
const row=(i,a,b,c)=>`<button class="row">${i}<div><p class="b">${a}</p><p class="s">${b}</p>${c?`<p class="s">${c}</p>`:''}</div>${S('go')}</button>`;
const sec=(h,x,k='')=>`<h2 class="h">${h}</h2><div class="group ${k}">${x}</div>`;
Object.assign(P,{aod:'<rect x="6" y="2.5" width="12" height="19" rx="2.5"/><path d="M10 9h4M9 13h6"/>',hz:'<path d="M19 9a7.5 7.5 0 0 0-13.5-1M5 15a7.5 7.5 0 0 0 13.5 1"/><path d="M5 3.5V8h4.5M19 20.5V16h-4.5"/>',
moon:'<path d="M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z"/>',off:'<circle cx="12" cy="13.5" r="7.5"/><path d="M12 9.5v4l2.5 1.5M9.5 2.5h5"/>',sun:'<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5 19 19M19 5l-1.5 1.5M6.5 17.5 5 19"/>',
wifi:'<path d="M3 9a13 13 0 0 1 18 0M6.5 13a8 8 0 0 1 11 0M10 16.5a3 3 0 0 1 4 0"/><path d="M12 20h.01"/>',down:'<path d="m5 9 7 7 7-7"/>',up:'<path d="m5 15 7-7 7 7"/>'});

// The same texts in all three variants.
const measure='Nach dem Umstellen misst Metron bei dir nach: erste Zahl ab 7 Tagen, fertig nach 28.';
const T=[
 {id:'aod',set:'Always-on-Display',now:'an',to:'aus',title:'Always-on-Display ausschalten',est:'Geschätzt 5 bis 9 % am Tag',ev:'Belegt',src:'DXOMARK, Pixel 7 Pro: mit Always-on-Display etwa 36 mA statt 10 mA.',down:'Uhrzeit und Mitteilungen siehst du erst nach dem Antippen.',after:measure},
 {id:'hz',set:'Bildwiederholrate',now:'bis 120 Hz',to:'60 Hz',title:'Bildwiederholrate auf 60 Hz',est:'Geschätzt 2 bis 5 % am Tag',ev:'Belegt'},
 {id:'moon',set:'Design',now:'hell',to:'dunkel',title:'Dunkles Design',est:'Geschätzt 1 bis 2 % am Tag',ev:'Belegt'},
 {id:'off',set:'Bildschirm geht aus',now:'nach 10 Minuten',to:'früher',title:'Bildschirm früher ausschalten',est:'',ev:'Ersparnis nicht belegt',src:'Wir haben keine Messung gefunden, wie viel das spart.',down:'Beim Lesen geht der Bildschirm eher aus.',after:'Metron kann es bei dir messen: erste Zahl ab 7 Tagen, fertig nach 28.'}];
const [AOD,,,OFF]=T;
const each='Prozent vom Akku, jede Schätzung für sich.';
const R=[
 {id:'sun',title:'Helligkeit gesenkt',res:'Vorläufig, Tag 9 von 28: bisher weniger als vorher'},
 {id:'wifi',title:'WLAN-Suche ausgeschaltet',res:'Kein Unterschied messbar'}];
const measured='Auf deinem Handy gemessen';

const ico=n=>`<span class="ic o">${S(n)}</span>`;
const tip=t=>`<button class="row">${ico(t.id)}<div><p class="b">${t.title}</p><p class="s">Jetzt: ${t.now}</p>${t.est?`<p class="est">${t.est}</p>`:''}<p class="lab">${t.ev}</p></div>${S('go')}</button>`;
const tips=(list=T,more='')=>`<h2 class="h">Für dein Handy</h2><p class="note">${each}</p><div class="group ${more}">${list.map(tip).join('')}</div>`;
const result=r=>`<div class="log"><div class="top">${ico(r.id)}<div><p class="b">${r.title}</p><p class="s" style="color:var(--on)">${r.res}</p><p class="lab">${measured}</p></div></div></div>`;
const rest=`<div class="group less">${T.slice(2).map(tip).join('')}</div>`;
const followed=(list=R)=>sec('Befolgt',list.map(result).join(''));
// What one tip says when opened: sheet in A and C, in place in B.
const body=(t,here)=>`${t.est&&!here?`<p class="b">${t.est.replace('% am Tag','% vom Akku am Tag')}</p>`:''}<div>${here?(t.est?'<p class="l">Quelle</p>':''):`<p class="l">${t.ev}</p>`}<p class="t">${t.src}</p></div><div><p class="l">Nachteil</p><p class="t">${t.down}</p></div><p class="s">${t.after}</p><div class="btns col2">${btn('Einstellungsseite öffnen','f')}${btn('Passt so für mich')}</div>`;
const sheet=t=>`<div class="scrim"></div><div class="sheet"><div class="grip"></div><div class="top">${ico(t.id)}<div><p class="s">Jetzt: ${t.now}</p><p class="big">${t.title}</p></div></div>${body(t)}</div>`;

// The Findings page as built (invented findings).
const wolke=ic('cloud','#1769aa'),klang=ic('music','#5a3ec8');
const finding=(i,a,b,c)=>`<button class="row">${i}<div><p class="b">${a}</p><p class="s">${b}</p><p class="s">${c}</p><p class="lab">Ersparnis nicht belegt</p></div>${S('go')}</button>`;
const heute=sec('Heute','<p class="s" style="padding:12px 0">Gerade fällt nichts auf.</p>');
const woche=sec('7 Tage',finding(klang,'Hintergrunddaten für Klangkiste ausschalten','Klangkiste nutzt im Hintergrund 6-mal so viel mobile Daten','264 MB, sonst 44 MB'));
const hints=b=>bar('Hinweise')+`<main>${b}</main>`+nav('Hinweise',1);

// A: a further section on Findings.
const aStart=hints(heute+woche+tips(T.slice(0,2),'more'));
const aList=hints(tips());
const aDone=hints(rest+followed());

// B: one row on Findings, a page of its own.
const entryRow=`<div class="group"><button class="row">${ico('gear')}<div><p class="b">4 Einstellungen könnten Akku sparen</p><p class="s">Spar-Check für dein Handy</p></div>${S('go')}</button></div>`;
const item=(t,open)=>`<section class="x"><button class="row" aria-expanded="${!!open}">${ico(t.id)}<div><p class="b">${t.set}</p><p class="s">Jetzt: ${t.now} →\u00a0${t.to}</p>${t.est?`<p class="est">${t.est}</p>`:''}<p class="lab">${t.ev}</p></div>${S(open?'up':'down')}</button>${open?`<div class="body">${body(t,true)}</div>`:''}</section>`;
const page=b=>backBar('Spar-Check')+`<main style="padding-bottom:12px;gap:8px">${b}</main>`;
const bPage=page(followed()+`<h2 class="h">Zum Umstellen</h2><p class="note">${each}</p>`+T.map(t=>item(t)).join(''));
const bAod=page(`<p class="note" style="margin-top:0">${each}</p>`+item(AOD,true)+item(T[1])+item(T[2]));
const bOff=page(`<p class="note" style="margin-top:0">${each}</p>`+item(T[1])+item(T[2])+item(OFF,true));

// C: the tips sit with the consumer in the Overview.
const leg=(c,t,hint)=>hint?`<button><i style="background:${c}"></i><span>${t}<em>${hint}</em></span>${S('go')}</button>`:`<div><i style="background:${c}"></i>${t}</div>`;
const app=(i,n,l,p)=>`<button class="row">${i}<div><p class="b">${n}</p><p class="s">${l}</p></div><p class="pct">${p}</p></button>`;
const overview=bar('Überblick')+`<main><p class="s">Stand 17:08</p>
<section class="card plain"><h2 class="l">Akkuverbrauch</h2><p class="s">Heute seit 06:40</p><div class="ring"><div class="donut"><div><b>31 %</b><span class="s">übrig</span></div></div><div class="leg">${leg('var(--primary)','Apps 44 %')}${leg('#8b5a00','Bildschirm 34 %','4 Tipps')}${leg('#0b57d0','Mobilfunk 6 %')}${leg('#4f5b70','Android 12 %','1 Ergebnis')}${leg('#7b6f73','Übrige 4 %')}</div></div></section>
<section class="card plain"><h2 class="l">Apps 44 %</h2><div>${app(klang,'Klangkiste','12 min auf dem Bildschirm','13 %')}${app(wolke,'Wolkenblick','4 h 12 min im Hintergrund','7 %')}</div></section></main>`+nav('Überblick',1);
const facts=x=>`<div class="group">${x.map(([a,b])=>`<div class="row" style="min-height:48px"><div><p class="s">${a}</p></div><p class="pct">${b}</p></div>`).join('')}</div>`;
const detail=(t,b)=>backBar(t)+`<main>${b}</main>`;
const screenFacts=facts([['Anteil am Verbrauch heute','34 %'],['Aktiv','3 h 40 min']]);
const cScreen=detail('Bildschirm',screenFacts+tips());
const cDone=detail('Bildschirm',rest+followed(R.slice(0,1))+sec('Weitere Teile',['Mobilfunk|6 %','WLAN|2 %'].map(x=>{const[a,b]=x.split('|');return `<div class="row" style="min-height:48px"><div><p class="s">${a}</p></div><p class="pct">${b}</p></div>`}).join('')));
const cSystem=detail('Android',facts([['Anteil am Verbrauch heute','12 %']])+`<h2 class="h">Für dein Handy</h2><div class="group"><p class="s" style="padding:12px 0">Gerade passt hier kein Tipp.</p></div>`+followed(R.slice(1)));

const V={
 a:{t:'A: Abschnitt unter „Hinweise“',s:'Kein neuer Ort: die Tipps sind Zeilen wie die Hinweise, Ergebnisse stehen unter „Befolgt“.',c:[
  ['1 · Ankunft','Erst die Hinweise, darunter beginnt „Für dein Handy“.',aStart],
  ['2 · Weiter unten','Alle Tipps, die passen. Die größte Ersparnis zuerst.',aList],
  ['3 · Belegter Tipp','Blatt von unten: Quelle, Nachteil, Seite öffnen.',aList+sheet(AOD)],
  ['4 · Nicht belegt','Ohne Zahl. Metron kann selbst messen.',aList+sheet(OFF)],
  ['5 · Ergebnis','Unter den Tipps, im Abschnitt „Befolgt“.',aDone]]},
 b:{t:'B: eigene Seite „Spar-Check“',s:'Eine Zeile unter „Hinweise“ führt zu einer Seite, die jede Einstellung mit Stand und Vorschlag zeigt.',c:[
  ['1 · Ankunft','Eine Zeile über den Hinweisen.',hints(entryRow+heute+woche)],
  ['2 · Spar-Check','Ergebnisse oben, darunter die Einstellungen.',bPage],
  ['3 · Belegter Tipp','Klappt an Ort und Stelle auf. Hier etwas gescrollt.',bAod],
  ['4 · Nicht belegt','Ohne Zahl. Metron kann selbst messen.',bOff]]},
 c:{t:'C: dort, wo der Akku hingeht',s:'Die Tipps stehen beim Verbraucher, den sie betreffen, unter seinem Anteil am heutigen Verbrauch.',c:[
  ['1 · Ankunft','Die Legende sagt, wo es etwas gibt. Antippen öffnet den Verbraucher.',overview],
  ['2 · Bildschirm','Erst der Anteil, darunter die Tipps dazu.',cScreen],
  ['3 · Belegter Tipp','Blatt von unten: Quelle, Nachteil, Seite öffnen.',cScreen+sheet(AOD)],
  ['4 · Nicht belegt','Ohne Zahl. Metron kann selbst messen.',cScreen+sheet(OFF)],
  ['5 · Ergebnis beim Bildschirm','Weiter unten auf derselben Seite.',cDone],
  ['6 · Ergebnis beim System','Die WLAN-Suche steht beim Verbraucher „Android“.',cSystem]]}};
const [key,check]=location.hash.slice(1).split(',');
const v=V[key||'a'];
document.body.innerHTML=`<div class="title">${v.t}<small>${v.s}</small></div><div class="board">${v.c.map(([h,t,x])=>`<div class="col"><div class="cap"><b>${h}</b><span>${t}</span></div><div class="phone">${x}</div></div>`).join('')}</div>`;
const w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);for(let n;n=w.nextNode();)n.nodeValue=n.nodeValue.replace(/(\d) (MB|mAh|mA|Hz|min|h|s|%)(?![a-zäöü])/gi,'$1\u00a0$2').replace(/(\d\.) (Dez)/g,'$1\u00a0$2');
if(check){
 const bad=[],phones=[...document.querySelectorAll('.phone')];
 phones.forEach((p,i)=>{const P=p.getBoundingClientRect(),n=i+1;
  p.querySelectorAll('button').forEach(b=>{const r=b.getBoundingClientRect();if(r.height<47.9||r.width<47.9)bad.push(`${n} target ${Math.round(r.width)}x${Math.round(r.height)} ${b.textContent}`)});
  const m=p.querySelector('main');if(m&&m.scrollHeight>m.clientHeight+1)bad.push(`${n} main overflow ${m.scrollHeight-m.clientHeight}`);
  p.querySelectorAll('.sheet,.dialog').forEach(s=>{const r=s.getBoundingClientRect();if(r.top<P.top+24||r.bottom>P.bottom+1)bad.push(`${n} overlay outside ${Math.round(r.top-P.top)}`)});
  p.querySelectorAll('p,h1,h2,h3,button,span').forEach(e=>{if(e.clientWidth&&e.scrollWidth>e.clientWidth+1)bad.push(`${n} wide ${e.textContent.slice(0,30)}`)})});
 document.querySelectorAll('.cap').forEach((c,i)=>{if(c.scrollHeight>c.clientHeight+1)bad.push(`cap ${i+1} overflow`)});
 const b=document.querySelector('.board').getBoundingClientRect();
 document.body.innerHTML=`<pre id="r">SIZE ${Math.ceil(b.width)} ${Math.ceil(b.bottom)}\n${bad.join('\n')||'OK'}</pre>`;
}
