// Turns one spoken Tamil / Tanglish order into bill lines. No network, no model: a word list and rules.
const CAT = [
  // key, Tamil, English, base unit, retail price, wholesale price, {bag: kg per sack | box: pieces per case}, GST % (sample), other spoken names
  ['sugar','சர்க்கரை','Sugar','kg',46,42,{bag:50},5,'சக்கரை|சீனி|sugar'],
  ['ponni','பொன்னி அரிசி','Ponni rice','kg',62,55,{bag:26},0,'பொன்னி|ponni rice|ponni'],
  ['idlirice','இட்லி அரிசி','Idli rice','kg',44,38,{bag:26},0,'idli rice'],
  ['rawrice','பச்சரிசி','Raw rice','kg',52,46,{bag:26},0,'பச்சை அரிசி|raw rice'],
  ['toor','துவரம் பருப்பு','Toor dal','kg',148,134,{bag:50},0,'துவரை|toor dal'],
  ['moong','பாசிப் பருப்பு','Moong dal','kg',124,112,{bag:50},0,'பாசிபருப்பு|பயத்தம் பருப்பு|moong dal'],
  ['chana','கடலைப் பருப்பு','Chana dal','kg',96,86,{bag:50},0,'கடலைபருப்பு|chana dal'],
  ['urad','உளுந்து','Urad dal','kg',136,122,{bag:50},0,'உளுத்தம் பருப்பு|உளுந்தம் பருப்பு|urad dal'],
  ['gingelly','நல்லெண்ணெய்','Gingelly oil','l',380,352,{box:12},5,'நல்ல எண்ணெய்|gingelly oil'],
  ['sunflower','சன்ஃப்ளவர் எண்ணெய்','Sunflower oil','l',152,141,{box:12},5,'சன்பிளவர் ஆயில்|சூரியகாந்தி எண்ணெய்|sunflower oil'],
  ['coconutoil','தேங்காய் எண்ணெய்','Coconut oil','l',410,385,{box:12},5,'தேங்காண்ணெய்|coconut oil'],
  ['chilli','மிளகாய் தூள்','Chilli powder','kg',320,290,{box:20},5,'மிளகாத்தூள்|chilli powder'],
  ['turmeric','மஞ்சள் தூள்','Turmeric powder','kg',260,232,{box:20},5,'மஞ்சத்தூள்|turmeric'],
  ['mustard','கடுகு','Mustard','kg',110,96,{bag:30},5,'mustard'],
  ['jaggery','வெல்லம்','Jaggery','kg',70,61,{bag:30},0,'jaggery'],
  ['salt','உப்பு','Salt','pc',24,21,{box:25},0,'salt'],
  ['tea','டீ தூள்','Tea powder','kg',420,388,{box:24},5,'டீத்தூள்|தேயிலை|tea powder|tea'],
  ['milk','பால்','Milk','pc',26,24,{},0,'milk'],
  ['egg','முட்டை','Egg','pc',7,6,{box:210},0,'egg|eggs'],
  ['biscuit','பிஸ்கட்','Biscuit','pc',10,8.6,{box:72},5,'பிஸ்கெட்|பிஸ்கட்டு|biscuit'],
  ['hamam','ஹமாம் சோப்பு','Hamam soap','pc',42,38,{box:48},5,'ஹமாம்|hamam'],
  ['rin','ரின் சோப்பு','Rin bar','pc',20,18,{box:60},5,'ரின்|rin'],
  ['colgate','கோல்கேட் பேஸ்ட்','Colgate paste','pc',62,56,{box:72},5,'கோல்கேட்|colgate'],
  ['match','தீப்பெட்டி','Matchbox','pc',2,1.7,{box:600},5,'matchbox'],
].map(([key,ta,en,base,price,wprice,pack,gst,al])=>({key,ta,en,base,price,wprice,pack,gst,al:[ta,...al.split('|')]}));

// Said alone, these could mean several things. We ask instead of guessing.
const VAGUE = {'எண்ணெய்':['sunflower','gingelly','coconutoil'],'ஆயில்':['sunflower','gingelly','coconutoil'],'oil':['sunflower','gingelly','coconutoil'],
  'அரிசி':['ponni','idlirice','rawrice'],'rice':['ponni','idlirice','rawrice'],'பருப்பு':['toor','moong','chana'],'dal':['toor','moong','chana'],'சோப்பு':['hamam','rin'],'soap':['hamam','rin']};

// Sounds the recogniser and dialects mix up are folded together before matching.
const fold = s => s.normalize('NFC').toLowerCase().replace(/[^\u0b80-\u0bffa-z0-9. ]/g,'')
  .replace(/[ழள]/g,'ல').replace(/[ணந]/g,'ன').replace(/ற/g,'ர').replace(/[ஸஷஜ]/g,'ச').replace(/ஃப/g,'ப')
  .replace(/ீ/g,'ி').replace(/ூ/g,'ு').replace(/ே/g,'ெ').replace(/ோ/g,'ொ').replace(/([க-ஹ])்\1/g,'$1').replace(/ெய்/g,'ை').trim();

const NUM = {};
('ஒரு ஒன்று ஒண்ணு one:1|இரண்டு ரெண்டு two:2|மூன்று மூணு three:3|நான்கு நாலு four:4|ஐந்து அஞ்சு five:5|ஆறு six:6|ஏழு seven:7|எட்டு eight:8|ஒன்பது ஒம்பது nine:9|பத்து ten:10|'+
 'பதினொன்று பதினொண்ணு:11|பன்னிரண்டு பன்னெண்டு:12|பதினைந்து பதினஞ்சு:15|இருபது twenty:20|இருபத்தைந்து இருபத்தஞ்சு:25|முப்பது:30|நாற்பது நாப்பது:40|ஐம்பது அம்பது fifty:50|அறுபது:60|எழுபது:70|எண்பது எம்பது:80|தொண்ணூறு தொன்னூறு:90|'+
 'நூறு நூற்று hundred:100|நூற்றைம்பது நூத்தம்பது:150|இருநூறு இருநூற்று எரநூறு:200|முந்நூறு முன்னூறு:300|நானூறு:400|ஐநூறு ஐந்நூறு அஞ்ஞூறு:500|எழுநூற்று எழுநூறு:700|ஆயிரம்:1000|'+
 'அரை half:.5|கால்:.25|முக்கால்:.75|ஒன்றரை ஒண்ணரை:1.5|இரண்டரை ரெண்டரை:2.5|மூன்றரை மூணரை:3.5|நாலரை:4.5|ஒன்றே:1|இரண்டே ரெண்டே:2|மூன்றே மூணே:3')
 .split('|').forEach(e=>{const [w,v]=e.split(':');w.split(' ').forEach(x=>NUM[fold(x)]=+v)});
const UNIT = {};
('கிலோ kg kilo:kg|கிராம் gram g:g|லிட்டர் litre l:l|மில்லி ml:ml|பாக்கெட் பாக்கெட்டு packet பீஸ் piece:pc|டஜன் dozen:dz|மூட்டை மூட்ட bag:bag|பெட்டி கேஸ் case box:box')
 .split('|').forEach(e=>{const [w,v]=e.split(':');w.split(' ').forEach(x=>UNIT[fold(x)]=v)});
// முட்டை (egg) and மூட்டை (sack) differ only in vowel length, which fold() drops: a sack needs its long vowel.
const unitOf = w => { const u=w&&UNIT[fold(w)]; return u==='bag'&&!/மூ|bag/i.test(w)?undefined:u };
const SKIP = new Set('அப்புறம் மற்றும் வேணும் வேண்டும் கொடுங்க குடுங்க சார் அண்ணா அக்கா போடு போடுங்க and உம்'.split(' ').map(fold));
const RS = new Set(['ரூபாய்','ரூபா','rupees','rs'].map(fold)), RSFOR = new Set(['ரூபாய்க்கு','ரூபாக்கு'].map(fold)), NO = new Set(['வேண்டாம்','வேணாம்','cancel'].map(fold));

function dist(a,b){ let d=[...Array(b.length+1).keys()];
  for(let i=1;i<=a.length;i++){let p=d[0];d[0]=i;for(let j=1;j<=b.length;j++){const q=d[j];d[j]=Math.min(d[j]+1,d[j-1]+1,p+(a[i-1]!==b[j-1]));p=q}}
  return d[b.length]/Math.max(a.length,b.length,1) }
function match(words, cat=CAT){           // -> {n words used, key, near:[keys]} or null
  let best=null;
  for(let n=Math.min(3,words.length);n;n--){
    const w=fold(words.slice(0,n).join(' '));
    for(const [v,keys] of Object.entries(VAGUE)) if(n===1&&w===fold(v)) return best||{n,near:keys,said:words[0]};
    const r=cat.map(c=>({key:c.key,d:Math.min(...c.al.map(a=>dist(w,fold(a))))})).sort((a,b)=>a.d-b.d);
    if(r[0].d<=.26&&(!best||r[0].d<best.d-.12)) best={n,key:r[0].key,d:r[0].d,near:r[1].d-r[0].d<.08?[r[0].key,r[1].key]:null};
  }
  return best;
}
function parse(text, cat=CAT){
  const w=text.replace(/(\d)([^\d.\s])/g,'$1 $2').split(/[\s,]+/).filter(Boolean), ev=[];
  for(let i=0;i<w.length;){
    const f=fold(w[i]);
    if(!f||SKIP.has(f)){i++;continue}
    if(NO.has(f)){ev.push({t:'no'});i++;continue}
    let v=/^\d*\.?\d+$/.test(f)?+f:NUM[f];
    if(v!==undefined){
      i++;
      for(;i<w.length;i++){const g=fold(w[i]),x=/^\d+$/.test(g)?undefined:NUM[g]; if(x===undefined)break;
        if(x===1000&&v<100)v*=1000; else if(v>=100&&x<100&&x>=1||v%1===0&&x<1&&w[i-1].endsWith('ே'))v+=x; else break}
      const g=i<w.length?fold(w[i]):'';
      if(RSFOR.has(g)){ev.push({t:'worth',v});i++}
      else if(RS.has(g)){ev.push({t:'price',v});i++}
      else if(unitOf(w[i])){ev.push({t:'qty',v,u:unitOf(w[i])});i++}
      else ev.push({t:'qty',v});
      continue;
    }
    if(unitOf(w[i])){ev.push({t:'qty',v:1,u:unitOf(w[i])});i++;continue}
    const m=match(w.slice(i),cat);
    if(m){ev.push({t:'item',key:m.near&&!m.key?m.near[0]:m.key,ask:m.near,said:m.said});i+=m.n}
    else{const p=ev[ev.length-1]; if(p&&p.raw)p.raw+=' '+w[i]; else ev.push({t:'item',raw:w[i]}); i++}
  }
  // People say "sugar 2 kg, dal 1 kg" or "2 kg sugar, 1 kg dal", and rarely mix. The first pair sets the order.
  const q=ev.findIndex(e=>e.t==='qty'||e.t==='worth'), it=ev.findIndex(e=>e.t==='item'), qFirst=q>-1&&q<it;
  const out=[]; let hold={};
  for(const e of ev){
    const last=out[out.length-1];
    if(e.t==='item'){out.push({key:e.key,raw:e.raw,ask:e.ask,said:e.said,...hold});hold={}}
    else if(e.t==='no'){if(last)last.remove=true}
    else{const o=e.t==='qty'?{qty:e.v,unit:e.u}:e.t==='price'?{price:e.v,each:!last}:{worth:e.v};
      if(e.t==='price'?!last:(qFirst||!last))Object.assign(hold,o); else Object.assign(last,o)}
  }
  return out;
}
// A spoken price may be for the whole line ("2 kg, 90 rupees") or for one unit ("10-rupee biscuit, 5").
// Returns the price of one unit: whichever reading is nearer the saved price. null = cannot tell, so ask.
function unitPrice(spoken, units, saved, each){
  if(each||units===1) return spoken;
  if(saved==null) return null;
  const off=p=>Math.abs(Math.log(p/saved)), whole=spoken/units;
  return off(whole)<=off(spoken)?whole:spoken;
}
if(typeof module!=='undefined')module.exports={parse,unitPrice,CAT,fold};
