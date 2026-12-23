// Mock-ups for "fix it from Metron" (0.3): invented apps and values, not app code. index.html#a, #b, #c; add ,check for the layout check.
const P={back:'<path d="M20 12H5M11 6l-6 6 6 6"/>',go:'<path d="m9 5 7 7-7 7"/>',cloud:'<path d="M7 18a4.5 4.5 0 0 1 0-9 6 6 0 0 1 11.5 1.5A3.8 3.8 0 0 1 17.5 18z"/>',music:'<path d="M9 18V5l11-2v13"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="17.5" cy="16" r="2.5"/>',bag:'<path d="M5 8h14l-1 12H6zM9 8V6a3 3 0 0 1 6 0v2"/>',train:'<rect x="6" y="3" width="12" height="14" rx="3"/><path d="M6 11h12M9 21l2-4M15 21l-2-4"/>',pie:'<circle cx="12" cy="12" r="9"/><path d="M12 3v9h9"/>',time:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',bell:'<path d="M6 17V11a6 6 0 0 1 12 0v6l2 2H4zM10 21h4"/>',bat:'<rect x="6" y="5" width="12" height="16" rx="2"/><path d="M10 2.5h4"/>',
gear:'<path fill="currentColor" fill-rule="evenodd" stroke="none" d="M9.81,4.10 L10.22,1.35 L13.78,1.35 L14.19,4.10 L16.04,4.86 L18.27,3.21 L20.79,5.73 L19.14,7.96 L19.90,9.81 L22.65,10.22 L22.65,13.78 L19.90,14.19 L19.14,16.04 L20.79,18.27 L18.27,20.79 L16.04,19.14 L14.19,19.90 L13.78,22.65 L10.22,22.65 L9.81,19.90 L7.96,19.14 L5.73,20.79 L3.21,18.27 L4.86,16.04 L4.10,14.19 L1.35,13.78 L1.35,10.22 L4.10,9.81 L4.86,7.96 L3.21,5.73 L5.73,3.21 L7.96,4.86z M15.4,12a3.4,3.4 0 1 0 -6.8,0a3.4,3.4 0 1 0 6.8,0z"/>'};
const S=n=>`<svg viewBox="0 0 24 24" aria-hidden="true">${P[n]}</svg>`;
const ic=(n,c)=>`<span class="ic" style="background:${c}">${S(n)}</span>`;
const wolke=ic('cloud','#1769aa'),klang=ic('music','#5a3ec8'),markt=ic('bag','#a4510f'),fahr=ic('train','#1c7a3d');
const btn=(t,k='')=>`<button class="btn ${k}"><span>${t}</span></button>`;
const bar=(t,gear=true)=>`<header><h1>${t}</h1>${gear?`<button class="ib" aria-label="Einstellungen">${S('gear')}</button>`:''}</header>`;
const backBar=(t,icon='')=>`<header class="back"><button class="ib" aria-label="Zurück">${S('back')}</button>${icon}<h1 style="padding-left:${icon?12:4}px">${t}</h1></header>`;
const nav=(on,n)=>`<nav>${[['Überblick','pie'],['Verlauf','time'],['Hinweise','bell'],['Akku','bat']].map(([l,i])=>`<div class="${l==on?'on':''}"><span>${S(i)}${l=='Hinweise'&&n?`<em>${n}</em>`:''}</span>${l}</div>`).join('')}</nav>`;
const row=(i,a,b,c)=>`<button class="row">${i}<div><p class="b">${a}</p><p class="s">${b}</p>${c?`<p class="s">${c}</p>`:''}</div>${S('go')}</button>`;
const sec=(h,x,k='')=>`<h2 class="h">${h}</h2><div class="group ${k}">${x}</div>`;
const rWolke=row(wolke,'Akkunutzung von Wolkenblick einschränken','Wolkenblick braucht dauernd Akku, ohne offen zu sein','310 mAh, sonst 45 mAh');
const rKlang=row(klang,'Hintergrunddaten für Klangkiste ausschalten','Klangkiste nutzt im Hintergrund 6-mal so viel mobile Daten','264 MB, sonst 44 MB');
const recs=sec('Heute',rWolke,'strong')+sec('7 Tage',rKlang);

// Advice sheet of 0.2; only the buttons under the reason are new.
const cmp=`<div class="cmp"><span>Gemessen</span><span><i style="width:100%"></i></span><span>310 mAh</span><span>Normal</span><span class="n"><i style="width:15%"></i></span><span>45 mAh</span></div>`;
const sheet=shizuku=>`<div class="scrim"></div><div class="sheet"><div class="grip"></div><div class="top">${wolke}<div><p class="s">Wolkenblick braucht dauernd Akku, ohne offen zu sein</p><p style="font-size:1.25rem;line-height:1.35">Akkunutzung von Wolkenblick einschränken</p></div></div>${cmp}<p class="s">Im Hintergrund wach gehalten: 1 h 50 min, sonst 9 min. Du hast die App nicht länger benutzt als sonst.</p>${shizuku
 ?`<div class="btns col2">${btn('Einschränken …','f')}${btn('Ist in Ordnung')}${btn('Bis zum nächsten Laden ausblenden')}</div>`
 :`<p class="s" style="color:var(--on)">Dort <b>„Hintergrundnutzung zulassen“</b> ausschalten.</p><div class="btns col2">${btn('Akkuseite von Wolkenblick öffnen','f')}${btn('Erledigt, nachmessen')}${btn('Ist in Ordnung')}${btn('Bis zum nächsten Laden ausblenden')}</div>`}</div>`;
const confirm=where=>`<div class="scrim"></div><div class="dialog" role="dialog"><h3>Wolkenblick im Hintergrund einschränken?</h3>
<div><p class="l">Das ändert sich</p><p>Akkunutzung im Hintergrund: erlaubt → <b>eingeschränkt</b></p></div>
<div><p class="l">Das geht dann nicht mehr</p><p>Nachrichten und Warnungen der App kommen verspätet oder gar nicht, solange sie zu ist. Widget und Abgleich stehen still.</p></div>
<div><p class="l">Zurücknehmen</p><p>Jederzeit ${where}. Nach 7 Tagen steht dort auch, ob es geholfen hat.</p></div>
<div class="btns">${btn('Abbrechen')}${btn('Einschränken','f')}</div></div>`;
const hints=body=>bar('Hinweise')+`<main>${body}</main>`;

// A: the section "Befolgt" is the log.
const entry=(i,a,b,c,undo)=>`<div class="log"><div class="top">${i}<div><p class="b">${a}</p><p class="s">${b}</p><p class="s" style="color:var(--on)">${c}</p></div></div>${undo?`<div class="btns" style="margin-left:40px">${btn('Zurücknehmen')}</div>`:'<div style="height:8px"></div>'}</div>`;
const logA=sec('Heute','<p class="s" style="padding:12px 0">Gerade fällt nichts auf.</p>')+sec('7 Tage',rKlang)+sec('Befolgt',
 entry(wolke,'Wolkenblick: im Hintergrund eingeschränkt','Heute 14:05 · vorher erlaubt','Misst nach, Ergebnis ab 30. Dez.',true)+
 entry(markt,'Marktfuchs: Hintergrunddaten aus','12. Dez. · vorher an','Hat geholfen: 96 MB am Tag, jetzt 4 MB',true));

// B: a page of its own.
const change=(i,a,when,before,now,result)=>`<section class="card" style="padding:14px 16px 4px;gap:6px"><div class="top">${i}<div><p class="b">${a}</p><p class="s">${when}</p></div></div><p class="s" style="color:var(--on)">Vorher: ${before} · Jetzt: <b>${now}</b></p><p class="s">${result}</p><div class="btns">${btn('Zurücknehmen','t')}</div></section>`;
const pageB=backBar('Änderungen')+`<main><p class="s">Was Metron an deinem Handy geändert hat. Jede Änderung lässt sich einzeln zurücknehmen.</p>
${change(wolke,'Wolkenblick: Akkunutzung im Hintergrund','Heute 14:05','erlaubt','eingeschränkt','Misst nach, Ergebnis ab 30. Dez.')}
${change(markt,'Marktfuchs: Hintergrunddaten','12. Dez. 09:20','an','aus','Hat geholfen: 96 MB am Tag, jetzt 4 MB')}
${change(fahr,'Fahrplan Nah: Akkunutzung im Hintergrund','2. Dez. 18:44','erlaubt','eingeschränkt','Kaum Unterschied: 38 mAh, jetzt 35 mAh')}</main>`;
const befolgtB=sec('Befolgt',row(markt,'Marktfuchs: hat geholfen','96 MB am Tag, seit dem 12. Dez. 4 MB'));

// C: the app page holds a card with the present settings.
const set=(name,state,extra,button,k='')=>`<div class="set ${k}"><p class="s">${name}</p><p class="b">${state}</p>${extra}${button?`<div class="btns">${button}</div>`:''}</div>`;
const card=x=>`<section class="card"><h2 class="b">Einstellungen dieser App</h2><div>${x}</div></section>`;
const facts=`<section class="group"><div class="row" style="min-height:48px"><div><p class="s">Anteil am Verbrauch</p></div><p class="pct">7 %</p></div><div class="row" style="min-height:48px"><div><p class="s">Im Hintergrund</p></div><p class="pct">4 h 12 min</p></div><div class="row" style="min-height:48px"><div><p class="s">Bildschirm an</p></div><p class="pct">6 min</p></div></section>`;
const appPage=x=>backBar('Wolkenblick',wolke)+`<main>${x}${facts}</main>`;
const data=b=>set('Hintergrunddaten (mobil)','An','',b);
const cStart=appPage(card(set('Akkunutzung im Hintergrund','Erlaubt',`<p class="s">Metron rät: einschränken. Die App braucht dauernd Akku, ohne offen zu sein: 310 mAh, sonst 45 mAh.</p>`,btn('Einschränken …','f')+btn('Ist in Ordnung'),'hint')+data(btn('Ausschalten …'))));
const cDone=appPage(card(set('Akkunutzung im Hintergrund','Eingeschränkt',`<p class="s">Von Metron geändert, heute 14:05. Vorher: erlaubt.</p><p class="s">Misst nach, Ergebnis ab 30. Dez.</p>`,btn('Zurücknehmen','t'))+data(btn('Ausschalten …'))));
const cNo=appPage(card(set('Akkunutzung im Hintergrund','Erlaubt',`<p class="s">Metron rät: einschränken. 310 mAh, sonst 45 mAh.</p><p class="s" style="color:var(--on-ter)">Dort <b>„Hintergrundnutzung zulassen“</b> ausschalten.</p>`,btn('Akkuseite öffnen','f')+btn('Erledigt, nachmessen')+btn('Ist in Ordnung'),'hint')+set('Hintergrunddaten (mobil)','Stand ohne Shizuku nicht lesbar','',btn('Datenseite öffnen'))));
const app=(i,n,l,p)=>`<button class="row">${i}<div><p class="b">${n}</p>${l}</div><p class="pct">${p}</p></button>`;
const overview=bar('Überblick')+`<main><p class="s">Seit dem Laden heute 06:40</p>${sec('Apps',
 app(klang,'Klangkiste','<p class="s">2 h 5 min auf dem Bildschirm</p>','18 %')+
 app(wolke,'Wolkenblick','<p class="tag">Von Metron eingeschränkt</p>','7 %')+
 app(fahr,'Fahrplan Nah','<p class="tag">Von Metron eingeschränkt</p>','3 %')+
 app(markt,'Marktfuchs','<p class="tag">Von Metron: Hintergrunddaten aus</p>','1 %'))}</main>`;

const V={
 a:{t:'A: Protokoll unter „Hinweise“',s:'Kein neuer Ort: „Befolgt“ zeigt, was geändert wurde, was es brachte, und nimmt es zurück.',c:[
  ['1 · Rat mit Shizuku','Das Blatt aus 0.2, der Knopf ändert selbst.',hints(recs)+nav('Hinweise',2)+sheet(true)],
  ['2 · Bestätigen','Was sich ändert, was ausfällt, wie zurück.',hints(recs)+nav('Hinweise',2)+confirm('unter Hinweise › Befolgt')],
  ['3 · Sehen und zurücknehmen','„Befolgt“ ist das Protokoll. „Zurücknehmen“ fragt kurz nach.',hints(logA)+nav('Hinweise',1)],
  ['4 · Ohne Shizuku','Der Knopf öffnet die Seite, du tippst selbst. Danach „Erledigt“.',hints(recs)+nav('Hinweise',2)+sheet(false)]]},
 b:{t:'B: eigene Seite „Änderungen“',s:'„Hinweise“ bleibt wie in 0.2. Alles Geänderte steht gesammelt auf einer Seite in den Einstellungen.',c:[
  ['1 · Rat mit Shizuku','Das Blatt aus 0.2, der Knopf ändert selbst.',hints(recs+befolgtB)+nav('Hinweise',2)+sheet(true)],
  ['2 · Bestätigen','Was sich ändert, was ausfällt, wie zurück.',hints(recs+befolgtB)+nav('Hinweise',2)+confirm('unter Einstellungen › Änderungen')],
  ['3 · Kurze Meldung danach','„Ansehen“ führt zur neuen Seite. Die Meldung verschwindet nach 10 s.',hints(sec('Heute','<p class="s" style="padding:12px 0">Gerade fällt nichts auf.</p>')+sec('7 Tage',rKlang)+befolgtB)+nav('Hinweise',1)+`<div class="snack" role="status"><div>Wolkenblick eingeschränkt</div>${btn('Ansehen')}</div>`],
  ['4 · Seite „Änderungen“','Später über Zahnrad › Änderungen. „Zurücknehmen“ fragt kurz nach.',pageB],
  ['5 · Ohne Shizuku','Der Knopf öffnet die Seite, du tippst selbst. Nichts im Protokoll.',hints(recs+befolgtB)+nav('Hinweise',2)+sheet(false)]]},
 c:{t:'C: Karte auf der App-Seite',s:'Jede App zeigt ihre Einstellungen und was Metron daran geändert hat. Kein Protokoll an anderer Stelle.',c:[
  ['1 · App-Seite mit Shizuku','Vom Rat: Blatt › „Bei der App ändern“. Oder die App antippen.',cStart],
  ['2 · Bestätigen','Was sich ändert, was ausfällt, wie zurück.',cStart+confirm('auf der Seite dieser App')],
  ['3a · In der App-Liste','Geänderte Apps tragen eine Zeile.',overview+nav('Überblick',1)],
  ['3b · Zurücknehmen','Antippen, Karte lesen, „Zurücknehmen“ fragt kurz nach.',cDone],
  ['4 · Ohne Shizuku','Der Knopf öffnet die Seite. Den Stand der Daten kann Metron so nicht lesen.',cNo]]}};
const [key,check]=location.hash.slice(1).split(',');
const v=V[key||'a'];
document.body.innerHTML=`<div class="title">${v.t}<small>${v.s}</small></div><div class="board">${v.c.map(([h,t,x])=>`<div class="col"><div class="cap"><b>${h}</b><span>${t}</span></div><div class="phone">${x}</div></div>`).join('')}</div>`;
const w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);for(let n;n=w.nextNode();)n.nodeValue=n.nodeValue.replace(/(\d) (MB|mAh|min|h|s|%)(?![a-zäöü])/gi,'$1\u00a0$2').replace(/(\d\.) (Dez)/g,'$1\u00a0$2');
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
