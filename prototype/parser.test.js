// node prototype/parser.test.js
const {parse,unitPrice}=require('./parser.js');
const T=[
 ['சர்க்கரை ரெண்டு கிலோ துவரம் பருப்பு அரை கிலோ','sugar 2kg|toor 0.5kg'],
 ['இரண்டு கிலோ சர்க்கரை அரை கிலோ உளுந்து மூன்று ரின் சோப்பு','sugar 2kg|urad 0.5kg|rin 3'],
 ['சக்கரை ஒன்றரை கிலோ','sugar 1.5kg'],
 ['கடுகு இருநூற்று ஐம்பது கிராம்','mustard 250g'],
 ['இரண்டே கால் கிலோ வெல்லம்','jaggery 2.25kg'],
 ['இருபது ரூபாய்க்கு சர்க்கரை','sugar worth20'],
 ['முட்டை ஒரு டஜன் பால் மூணு பாக்கெட்','egg 1dz|milk 3pc'],
 ['எண்ணெய் ஒரு லிட்டர்','sunflower?3 1l'],
 ['நல்லெண்ணை அரை லிட்டர்','gingelly 0.5l'],
 ['சர்க்கரை ரெண்டு கிலோ தொண்ணூறு ரூபாய்','sugar 2kg @90'],
 ['அப்பளம் ரெண்டு பாக்கெட்','"அப்பளம்" 2pc'],
 ['பொன்னி அரிசி அஞ்சு மூட்டை சர்க்கரை மூணு மூட்டை','ponni 5bag|sugar 3bag'],
 ['ஹமாம் ரெண்டு பெட்டி','hamam 2box'],
 ['பன்னெண்டு முட்டை','egg 12'],
 ['சர்க்கரை ஒரு மூட்டை முட்டை ஒரு பெட்டி','sugar 1bag|egg 1box'],
 ['சர்க்கரை வேண்டாம்','sugar remove'],
 ['sugar 2kg colgate 1','sugar 2kg|colgate 1'],
 ['மிளகா தூள் கால் கிலோ','chilli 0.25kg'],
 ['தொவரம் பருப்பு ஒரு கிலோ','toor 1kg'],
];
let bad=0;
for(const [s,want] of T){
  const got=parse(s).map(l=>[(l.key||`"${l.raw}"`)+(l.ask?'?'+l.ask.length:''),l.qty!==undefined?l.qty+(l.unit||''):'',l.worth?'worth'+l.worth:'',l.price?'@'+l.price:'',l.remove?'remove':''].filter(Boolean).join(' ')).join('|');
  if(got!==want){bad++;console.log('FAIL',s,'\n  want',want,'\n  got ',got)}
}
const P=[ // spoken, units, saved, said before the item -> price of one unit
 [90,2,46,false,45],[45,2,46,false,45],[23,.5,46,false,46],[10,5,10,true,10],[50,5,10,false,10],[70,1,null,false,70],[40,2,null,false,null]];
for(const [a,b,c,d,want] of P){const got=unitPrice(a,b,c,d);if(got!==want){bad++;console.log('FAIL price',a,b,c,'want',want,'got',got)}}
const N=T.length+P.length;
console.log(`${N-bad}/${N} pass`);process.exit(bad?1:0);
