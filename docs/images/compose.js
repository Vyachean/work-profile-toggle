// Composes docs/images/{icon,hero,social-preview}.png from docs/screenshots and the launcher icon.
// Run after the screenshots change: node docs/images/compose.js (needs Playwright).
const fs=require('fs');const path=require('path');const {chromium}=require('playwright');
const ROOT=path.resolve(__dirname,'../..')+'/';
const R=ROOT+'docs/';
const b=n=>'data:image/png;base64,'+fs.readFileSync(R+'screenshots/'+n+'.png').toString('base64');
const vec=fs.readFileSync(ROOT+'app/src/main/res/drawable/ic_launcher_foreground.xml','utf8').match(/pathData="([^"]+)"/)[1];
// adaptive icon: the launcher shows the central 72 of 108 units
const icon=s=>`<svg width="${s}" height="${s}" viewBox="18 18 72 72"><rect x="18" y="18" width="72" height="72" rx="18" fill="#00658E"/><path fill="#fff" fill-rule="evenodd" d="${vec}"/></svg>`;
const font='<link href="https://fonts.googleapis.com/css2?family=Roboto:wght@400;500;700&display=swap" rel="stylesheet">';
const phone=(n,w,extra='')=>`<div style="width:${w}px;height:${Math.round(w*1800/945)}px;border:${w*0.028}px solid #2b2f33;border-radius:${w*0.11}px;overflow:hidden;background:#f7f9ff;box-shadow:0 10px 30px rgba(0,0,0,.25);${extra}"><img src="${b(n)}" style="width:100%;display:block;"></div>`;
(async()=>{const br=await chromium.launch();
async function shot(w,h,body,out,scale,transparent){const p=await br.newPage({viewport:{width:w,height:h},deviceScaleFactor:scale});
await p.setContent(`<!doctype html>${font}<body style="margin:0;width:${w}px;height:${h}px;overflow:hidden;font-family:Roboto">${body}</body>`,{waitUntil:'networkidle'});
await p.evaluate(()=>document.fonts.ready);await p.screenshot({path:out,omitBackground:transparent});await p.close();}
await shot(128,128,icon(128),R+'images/icon.png',2,true);
await shot(880,520,`<div style="display:flex;gap:28px;justify-content:center;align-items:center;height:520px">${phone('active',236)}${phone('paused',236)}${phone('dark',236)}</div>`,R+'images/hero.png',2,true);
await shot(1280,640,`<div style="width:1280px;height:640px;background:linear-gradient(135deg,#c7e7ff,#f7f9ff 70%);position:relative;color:#001e2e">
<div style="position:absolute;left:72px;top:110px;width:600px">${icon(112)}
<div style="font-size:60px;font-weight:700;margin-top:32px;line-height:1.1">Work Profile Toggle</div>
<div style="font-size:34px;margin-top:20px;line-height:1.35">Work profile schedule for Android.<br>Work apps off after hours.</div>
<div style="font-size:24px;margin-top:36px;color:#00658e;font-weight:500">Open source · No root · No internet access</div></div>
<div style="position:absolute;left:720px;top:64px">${phone('active',260)}</div>
<div style="position:absolute;left:970px;top:150px">${phone('dark',260)}</div></div>`,R+'images/social-preview.png',1,false);
await br.close();})();
