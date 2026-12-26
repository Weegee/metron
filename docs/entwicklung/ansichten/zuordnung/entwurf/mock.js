// Both variants show the same invented figures; ?v=a or ?v=b.
const C={apps:'#8e4962',android:'#4f5b6e',hw:'#0b57d0',rest:'#7a7174'};
const G=[
 ['Apps',48,C.apps,[['LibrePods',24,'Prozessor, 17 h im Hintergrund'],['Tidal',13,'Mobilfunk, 12 min auf dem Bildschirm'],['Vanadium',11,'48 min auf dem Bildschirm']]],
 ['Android',13,C.android,[['System UI',7,'Prozessor'],['Android-System',5,'Vor allem: Prozessor'],['Ruhezustand',1,'']]],
 ['Hardware',36,C.hw,[['Bildschirm',15,'2 h 5 min aktiv'],['Telefonate',9,''],['Mobilfunk',6,'10 h 10 min aktiv'],['Prozessor',4,''],['WLAN',2,'']]],
 ['Nicht zuzuordnen',3,C.rest,[['Nicht zugeordnet',3,'Gemessen minus Androids Schätzungen']]]];
const N={Hardware:'Was die Teile selbst brauchten, ohne das, was Apps und Android zählen.','Nicht zuzuordnen':'Der Akku gab mehr ab, als Android mit seinen Schätzungen erklärt.'};
const p=n=>`${n<10?n+',0':n} %`;
const row=(r,c)=>`<div class="row"><div class="ic">${r[0][0]}</div><div class="t">${r[0]}<small>${r[2]}</small><i style="width:${r[1]/24*100}%;background:${c}"></i></div><span class="v">${p(r[1])}</span></div>`;
const bar=t=>`<div class="bar0">${t}</div>`;
const phone=(cap,html)=>`<div class="phone"><div class="cap">${cap}</div>${html}</div>`;
const ring=`<div class="card"><h2>Akkuverbrauch</h2><p class="n">Seit So., 20. Dez., 22:40, davon 17 h 30 min auf Akku</p><div class="ring"><div class="disc"><b><span>31 %<small>übrig</small></span></b></div><div class="leg">${G.map(g=>`<div><i style="background:${g[2]}"></i>${g[0]} ${g[1]} %</div>`).join('')}</div></div><p class="n">Alle Anteile hier: vom Gesamtverbrauch in diesem Zeitraum.</p></div>`;
const f=(a,b)=>`<div class="f"><span>${a}</span><span>${b}</span></div>`;
const sec=(t,n,rows)=>`<div class="sec"><h2>${t}</h2>${n?`<p class="n">${n}</p>`:''}${rows}</div>`;
const card=g=>`<div class="card"><h2>${g[0]} ${g[1]} %</h2>${N[g[0]]?`<p class="n">${N[g[0]]}</p>`:''}${g[3].map(r=>row(r,g[2])).join('')}</div>`;
const share=v=>`<div class="sec">${f('Anteil am Gesamtverbrauch',p(v))}</div>`;
// Variant B leads through a page per group and shows the whole path in the title.
const B=location.search.includes('v=b');
const app=share(24)+sec('Wofür LibrePods Strom brauchte','Anteile am Verbrauch von LibrePods',f('Prozessor ›','57 % der App, 410 mAh')+f('Bluetooth ›','31 % der App, 220 mAh')+f('Wachhalten','13 % der App, 90 mAh'))+sec('Aktivität','',f('Im Hintergrund','17 h 10 min')+f('CPU-Zeit','2 h 22 min'));
const hw=share(6)+`<div class="sec"><p class="n">Nur der Teil, den Android keiner App zurechnet.</p>${f('Aktiv','10 h 10 min')}${f('Aktiv, Anteil an der Akkuzeit','58 %')}</div>`+sec('Wer Mobilfunk genutzt hat','Zählt bei den Apps und bei Android, nicht hier.',f('Tidal ›','210 mAh')+f('Android-System ›','30 mAh'));
const an=share(5)+sec('Wofür Android-System Strom brauchte','Anteile am Verbrauch von Android-System',f('Prozessor ›','60 % davon, 90 mAh')+f('Wachhalten','20 % davon, 30 mAh')+f('Mobilfunk ›','20 % davon, 30 mAh'))+sec('Was das Handy wachhielt','',f('Bildschirm','2 h 5 min')+f('WLAN','22 min'))+sec('Was das Handy geweckt hat','',f('WLAN','212-mal'));
const groups=`<div class="card">${G.map(g=>`<div class="row"><div class="ic" style="background:${g[2]};color:#fff">${g[0][0]}</div><div class="t">${g[0]}<small>${g[3].slice(0,3).map(r=>r[0]).join(', ')}</small><i style="width:${g[1]/48*100}%;background:${g[2]}"></i></div><span class="v">${g[1]} % ›</span></div>`).join('')}</div>`;
document.body.innerHTML=B
 ?phone('1 Übersicht',bar('Metron')+ring+groups)+phone('2 Gruppe Hardware (neu)',bar('← Hardware')+share(36)+card(G[2]))+phone('3 App',bar('← LibrePods')+app)+phone('4 Hardware',bar('← Mobilfunk')+hw)+phone('5 Android',bar('← Android-System')+an)
 :phone('1 Übersicht (gescrollt)',bar('Metron')+ring+G.map(card).join(''))+phone('2 App',bar('← LibrePods')+app)+phone('3 Hardware',bar('← Mobilfunk')+hw)+phone('4 Android',bar('← Android-System')+an);
