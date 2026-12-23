// Mock-ups for the setup guide (0.3), not app code. index.html#a, #b, #c; add ,dark for the dark theme and ,check for the layout check.
const P={back:'<path d="M20 12H5M11 6l-6 6 6 6"/>',close:'<path d="M6 6l12 12M18 6 6 18"/>',check:'<path d="m5 12.5 4.5 4.5L19 7"/>',
ok:'<circle cx="12" cy="12" r="9"/><path d="m8 12.5 3 3 5-6"/>',lock:'<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>',
radio:'<circle cx="12" cy="12" r="9"/>',radioOn:'<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="4.5" fill="currentColor"/>',
open:'<path d="M14 5h5v5M19 5l-8 8M17 14v5H5V7h5"/>',up:'<path d="m6 15 6-6 6 6"/>'};
const S=n=>`<svg viewBox="0 0 24 24" aria-hidden="true">${P[n]}</svg>`;
const btn=(t,k='f wide')=>`<button class="btn ${k}"><span>${t}</span></button>`;
const bar=(t,icon='back')=>`<header><button class="ib" aria-label="${icon=='back'?'Zurück':'Schließen'}">${S(icon)}</button><h1>${t}</h1></header>`;
const num=a=>`<ol class="num">${a.map(x=>`<li><div>${x}</div></li>`).join('')}</ol>`;

// Facts and wording shared by all variants.
const LEVELS=[
 ['Grundwerte','Akkustand, Strom, Temperatur.','Immer an',true],
 ['Zeit je App','Wie lange jede App lief und wie viele Daten sie nutzte.','1 Schalter'],
 ['Verbrauch je App','Welche App wie viel Akku nimmt und warum.','6 Schritte, nur einmal'],
 ['Ändern aus Metron','Apps von hier aus im Hintergrund einschränken und wieder freigeben.','Shizuku muss dafür laufen']];
const SHIZUKU='<b class="b">Shizuku</b> ist eine kostenlose App, die Metron Rechte weitergibt, für die man sonst einen Computer braucht.';
const AFTER='Nach dem Einrichten darf Debugging wieder aus. Willst du aus Metron ändern, bleibt es an, und nach jedem Neustart startest du Shizuku neu.';
const BANK=`<div class="card warn"><p class="b m">Vorher wissen</p><p class="s">Manche Banking-Apps starten nicht, solange diese Schalter an sind. Nach dem Einrichten dürfen sie aus, außer du willst Apps einschränken.</p></div>`;
const STEPS=['Shizuku installieren','Entwickleroptionen freischalten','Debugging einschalten','Shizuku koppeln','Shizuku starten','Metron freischalten'];
const PC='Stattdessen mit einem Computer';

const devText=`<p class="m">Ein verstecktes Menü von Android. Dort liegt „Debugging“, der Zugang für Entwickler, den Shizuku nutzt.</p>`;
const devDo=num(['Tippe auf den Knopf, dann ganz unten siebenmal auf <b class="b">„Build-Nummer“</b>.','Gib deine PIN ein, falls Android fragt, und komm zurück.']);
const devPic=`<div class="pic"><p class="l">So sieht die Zeile aus</p><div class="r"><div><p class="m b">Build-Nummer</p><p class="s">BP4A.260205.001</p></div><p class="tag">7 × tippen</p></div></div>`;
const devBtn='„Über das Telefon“ öffnen';
const auto=t=>`<div class="check s">${S('ok')}<p>${t}</p></div>`;
// Steps Metron can check by itself; the others the user confirms.
const CHECKS=[true,true,false,false,true,true];
const SELF='Metron hakt den Schritt selbst ab.',YOU='Hier kann Metron nicht nachsehen: Du bestätigst.';

const pairIntro='<p class="m">Koppeln: Shizuku merkt sich dein Handy über einen Code. Die Schritte zeigt Metron auch als Mitteilung.</p>';
const pairDo=num(['<b class="b">„Shizuku öffnen“</b>, Mitteilungen erlauben, bei „Über Wireless-Debugging starten“ auf <b class="b">„Kopplung“</b>. Dann zurück.',
 '<b class="b">„Entwickleroptionen öffnen“</b>, dort <b class="b">„Debugging über WLAN“</b> (bei Shizuku: Wireless-Debugging), dann <b class="b">„Gerät über einen Kopplungscode koppeln“</b>.',
 'Code offen lassen, von oben wischen, in die Mitteilung von Shizuku tippen. Sie meldet „Erfolgreich gekoppelt“.']);
const pairPic=`<div class="pic"><p class="l">Beispiel: so etwa sieht die Mitteilung aus</p><div class="r"><div><p class="s">Shizuku · Kopplungsdienst gefunden</p><p class="m b">Kopplungscode eingeben</p></div><p class="code">482913</p></div></div>`;
const pairBtns=`${btn('Shizuku öffnen')}${btn('Entwickleroptionen öffnen','t wide')}<div class="pair">${btn('Klappt nicht?','x')}${btn('Gekoppelt, weiter','x')}</div>`;

const unlockText=`<p class="m">Shizuku fragt, ob Metron darf: tippe auf „Immer zulassen“. Dann fragt Metron, ob es sich das Leserecht dauerhaft geben soll. Damit bleiben die Werte auch ohne Shizuku.</p>`;
const unlockBtn='Freischalten …';
const HELP=`<ul class="help"><li><b>Nur bei deinem Xiaomi</b>Ist aus Schritt 3 auch „USB-Debugging (Sicherheitseinstellungen)“ an? Dafür kann ein Xiaomi-Konto (Mi-Konto) nötig sein.</li>
<li><b>Shizuku fragt nicht, oder es schlägt fehl</b>In Shizuku auf „Start“ tippen, dann hier wieder auf „Freischalten“. Startet es nicht: „Debugging über WLAN“ aus- und einschalten.</li>
<li><b>Shizuku hört von selbst auf</b>Erlaube ihm, im Hintergrund zu laufen, und lass Debugging bis zum Ende an.${btn('Akku-Seite von Shizuku öffnen','x start')}</li></ul>`;
const PC_LAST='Nichts hilft? Mit einem Computer';

// Level list: state is icon plus word.
const level=(l,i,extra='')=>{const [name,text,effort,on]=l;return `<div class="lv ${on?'on':''}">${S(on?'ok':'lock')}<div><h3>${name}</h3><p class="s">${text}</p><p class="tag">${effort}</p>${extra}</div></div>`};

// A: one step per screen.
const prog=n=>`<div class="prog" aria-hidden="true">${STEPS.map((_,i)=>`<i class="${i<n-1?'d':i==n-1?'c':''}"></i>`).join('')}</div>`;
const step=(n,body,foot,top='')=>bar(`Schritt ${n} von 6`,'close')+`<main>${top}${prog(n)}<h2>${STEPS[n-1]}</h2>${body}</main><footer>${foot}</footer>`;
const a1=bar('Einrichten')+`<main style="gap:10px"><h2>Was Metron dir zeigen kann</h2><div class="group">${LEVELS.map((l,i)=>level(l,i,i==1?btn('Nutzungszugriff erlauben','x start'):'')).join('')}</div>
<p class="s">${SHIZUKU}</p><p class="s">${AFTER}</p></main><footer>${btn('Verbrauch je App freischalten')}${btn(PC,'x wide')}</footer>`;
const a2=step(2,devText+devDo+devPic+BANK,auto(SELF)+btn(devBtn)+btn('Klappt nicht?','x wide'));
const a3=step(4,pairIntro+pairDo+pairPic,`<p class="s">${YOU}</p>`+pairBtns);
const a4=step(6,unlockText+btn(unlockBtn)+`<div class="card"><button class="btn x start" aria-expanded="true"><span style="padding-left:0">Klappt nicht? ${S('up')}</span></button>${HELP}</div>`,auto(SELF)+btn(PC_LAST,'x wide'));

// B: one page, the next open step is expanded.
const row=(i,done,note)=>`<button class="st ${done?'done':''}">${done?S('ok'):`<span class="no">${i+1}</span>`}<p class="m">${STEPS[i]}</p>${note?`<span class="s">${note}</span>`:''}</button>`;
const list=(cur,body)=>`<div class="steps">${cur>3?`<button class="st done">${S('ok')}<p class="m">Schritte 1 bis ${cur-1}</p><span class="s">fertig</span></button>`:''}${STEPS.map((t,i)=>cur>3&&i<cur-1?'':i==cur-1?`<div class="open"><div class="top"><span class="no">${i+1}</span><h3>${t}</h3></div>${body}</div>`:row(i,i<cur-1,i<cur-1?'fertig':CHECKS[i]?'prüft Metron':'bestätigst du')).join('')}</div>`;
const head=n=>`<p class="s">Für „Verbrauch je App“: ${n} von 6 fertig</p>`;
const mini=[['Grundwerte','Akkustand, Strom, Temperatur.','an',true],['Zeit je App','Laufzeit und Daten, per Nutzungszugriff.',''],
 ['Verbrauch je App','Akku je App und warum.','6 Schritte'],['Ändern aus Metron','Apps von hier aus einschränken.','mit Shizuku']];
const b1=bar('Einrichten')+`<main style="gap:4px"><div class="group">${mini.map(([n,t,e,on])=>`<div class="lv ${on?'on':''}" style="padding:4px 0">${S(on?'ok':'lock')}<div><p class="m b">${n}</p><p class="s">${t}</p></div>${e?`<p class="tag">${e}</p>`:btn('Zugriff<br>erlauben','t')}</div>`).join('')}</div>
${list(1,`<p class="s">${SHIZUKU}</p>${btn('Shizuku-Seite öffnen')}`)}</main><footer style="padding:0 16px 4px">${btn(PC,'x wide')}</footer>`;
const b2=bar('Einrichten')+`<main style="gap:6px">${head(1)}${list(2,devText+devDo+BANK+btn(devBtn)+btn('Klappt nicht?','x wide'))}</main>`;
const b3=bar('Einrichten')+`<main style="gap:6px">${head(3)}${list(4,pairIntro+pairDo+pairBtns)}</main>`;
const b4=bar('Einrichten')+`<main style="gap:6px">${head(5)}${list(6,unlockText+btn(unlockBtn)+`<button class="btn x start" aria-expanded="true"><span style="padding-left:0">Klappt nicht? ${S('up')}</span></button>`+HELP)}</main><footer>${btn(PC_LAST,'x wide')}</footer>`;

// C: the wish first, then only its steps.
const wish=(t,x,effort,sel,extra='')=>`<button class="wish ${sel?'sel':''}" role="radio" aria-checked="${!!sel}">${S(sel?'radioOn':'radio')}<div><h3>${t}</h3><p class="s">${x}</p><p class="tag">${effort}</p>${extra}</div></button>`;
const route=`<p class="s" style="color:var(--on);margin-top:6px">Du installierst Shizuku, schaltest die Entwickleroptionen, USB-Debugging und Debugging über WLAN ein, koppelst und startest Shizuku und erlaubst Metron.</p>`;
const c1=bar('Einrichten')+`<main style="gap:8px"><h2>Was möchtest du sehen?</h2><p class="s">Akkustand, Strom und Temperatur siehst du schon.</p>
${wish('Wie lange jede App lief','Dazu, wie viele Daten sie nutzte.','1 Schalter: Nutzungszugriff')}
${wish('Welche App den Akku leert','Und warum: wie viel sie rechnet und das Handy wach hält.','6 Schritte, nur einmal',true,route)}
${wish('Apps auch einschränken','Von hier aus im Hintergrund, und wieder zurück.','6 Schritte, Shizuku muss laufen')}
<p class="s">${SHIZUKU}</p></main><footer>${btn('Weiter')}${btn(PC,'x wide')}</footer>`;
const goal='<p class="goal">Ziel: Welche App den Akku leert</p>';
const c2=step(2,devText+devDo+devPic+BANK,auto(SELF)+btn(devBtn)+btn('Klappt nicht?','x wide'),goal);
const c3=step(4,pairIntro+pairDo+pairPic,`<p class="s">${YOU}</p>`+pairBtns,goal);
const c4=bar('Fertig','close')+`<main>${goal}<h2>Du siehst jetzt, welche App den Akku leert</h2>
<div class="card ok">${['Shizuku installiert und gestartet','Metron erlaubt','Werte bleiben auch ohne Shizuku'].map(t=>`<div class="check m">${S('ok')}<p>${t}</p></div>`).join('')}</div>
<div class="card"><h3>Debugging darf wieder aus</h3><p class="s">Schalte USB-Debugging, Debugging über WLAN und die Entwickleroptionen aus, wenn du willst. Die Werte bleiben, auch nach einem Neustart. Banking-Apps, die das störte, starten dann wieder.</p>${btn('Entwickleroptionen öffnen','t start')}</div>
<div class="card"><h3>Auch Apps einschränken?</h3><p class="s">Dann lass die Schalter an: Dafür muss Shizuku laufen. Nach einem Neustart startest du Shizuku neu.</p></div></main><footer>${btn('Verbrauch ansehen')}</footer>`;

const V={
 a:{t:'A: Assistent, ein Schritt je Bildschirm',s:'Immer nur eine Sache. Fortschritt oben, Knopf unten, Metron hakt selbst ab.',c:[
  ['1 · Was ist möglich','Vier Stufen, was sie zeigen und was sie kosten.',a1],
  ['2 · Ein Schritt','Knopf öffnet die passende Seite. Zurück kommt man zum nächsten Schritt.',a2],
  ['3 · Koppeln','Der schwierigste Schritt in drei Handgriffen.',a3],
  ['4 · „Klappt nicht?“ offen','Hier auf einem Xiaomi: nur dessen Zusatzschalter erscheint.',a4]]},
 b:{t:'B: Checkliste auf einer Seite',s:'Alle Schritte sichtbar. Der nächste ist offen, fertige sind abgehakt und eingeklappt.',c:[
  ['1 · Stufen und Liste','Oben, was möglich ist, darunter der ganze Weg.',b1],
  ['2 · Ein Schritt','Schritt 1 ist abgehakt, Schritt 2 offen.',b2],
  ['3 · Koppeln','Gleiche Handgriffe, mitten in der Liste.',b3],
  ['4 · „Klappt nicht?“ offen','Hier auf einem Xiaomi: nur dessen Zusatzschalter erscheint.',b4]]},
 c:{t:'C: Erst der Wunsch, dann der Weg',s:'Du wählst, was du sehen willst, und bekommst nur die Schritte dafür.',c:[
  ['1 · Wunsch wählen','Die Auswahl zeigt sofort, was zu tun ist.',c1],
  ['2 · Ein Schritt','Das Ziel bleibt oben stehen.',c2],
  ['3 · Koppeln','Gleiche Handgriffe wie in A.',c3],
  ['4 · Fertig','Was wieder aus darf, und was das nächste Ziel wäre.',c4]]}};

const [key,...flags]=location.hash.slice(1).split(',');
const v=V[key||'a'];
if(flags.includes('dark'))document.documentElement.classList.add('dark');
document.body.innerHTML=`<div class="title">${v.t}<small>${v.s}</small></div><div class="board">${v.c.map(([h,t,x])=>`<div class="col"><div class="cap"><b>${h}</b><span>${t}</span></div><div class="phone">${x}</div></div>`).join('')}</div>`;
const w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);for(let n;n=w.nextNode();)n.nodeValue=n.nodeValue.replace(/(\d) (×|von|min)(?![a-zäöü])/gi,'$1\u00a0$2').replace(/(von) (\d)/g,'$1\u00a0$2').replace(/(Build|USB|Wireless|Banking|Mi)-(?=[A-Z])/g,'$1\u2011');
if(flags.includes('check')){
 const bad=[],phones=[...document.querySelectorAll('.phone')];
 const rgb=c=>c.match(/[\d.]+/g).map(Number),lum=([r,g,b])=>[r,g,b].map(x=>{x/=255;return x<=.03928?x/12.92:((x+.055)/1.055)**2.4}).reduce((s,x,i)=>s+x*[.2126,.7152,.0722][i],0);
 const bg=e=>{for(;e;e=e.parentElement){const c=rgb(getComputedStyle(e).backgroundColor);if(c.length<4||c[3]>0)return c}return[255,255,255]};
 let min=99;
 phones.forEach((p,i)=>{const R=p.getBoundingClientRect(),n=i+1;
  p.querySelectorAll('button').forEach(b=>{const r=b.getBoundingClientRect();if(r.height<47.9||r.width<47.9)bad.push(`${n} target ${Math.round(r.width)}x${Math.round(r.height)} ${b.textContent}`)});
  const m=p.querySelector('main');if(m&&m.scrollHeight>m.clientHeight+1)bad.push(`${n} main overflow ${m.scrollHeight-m.clientHeight}`);
  p.querySelectorAll('*').forEach(e=>{const r=e.getBoundingClientRect();if(e.closest('svg'))return;
   if(r.width&&(r.right>R.right+.5||r.bottom>R.bottom+.5))bad.push(`${n} outside ${e.textContent.slice(0,30)}`);
   if(e.clientWidth&&e.scrollWidth>e.clientWidth+1)bad.push(`${n} wide ${e.textContent.slice(0,30)}`);
   if(![...e.childNodes].some(c=>c.nodeType==3&&c.nodeValue.trim()))return;
   const s=getComputedStyle(e),a=lum(rgb(s.color)),b=lum(bg(e)),k=(Math.max(a,b)+.05)/(Math.min(a,b)+.05);min=Math.min(min,k);
   if(k<4.5)bad.push(`${n} contrast ${k.toFixed(2)} ${e.textContent.slice(0,30)}`);
   if(parseFloat(s.fontSize)<12)bad.push(`${n} small ${e.textContent.slice(0,30)}`)})});
 document.querySelectorAll('.cap').forEach((c,i)=>{if(c.scrollHeight>c.clientHeight+1)bad.push(`cap ${i+1} overflow`)});
 const b=document.querySelector('.board').getBoundingClientRect();
 document.body.innerHTML=`<pre id="r">SIZE ${Math.ceil(b.width)} ${Math.ceil(b.bottom)}\nMINCONTRAST ${min.toFixed(2)}\n${bad.join('\n')||'OK'}</pre>`;
}
