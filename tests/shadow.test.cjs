const test=require('node:test'),assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const html=fs.readFileSync(require('node:path').join(__dirname,'../index.html'),'utf8');
test('shadow scene has the elements used by rank and motion controls',()=>{
  for(const id of ['shadowWrap','shadowAura','shadowEyes','rankSpikes','rankCrest','rankCrown','rankWings','selectedShadowArt','shadowAwaken']){
    assert.equal((html.match(new RegExp('id="'+id+'"','g'))||[]).length,1,id);
  }
  assert.match(html,/prefers-reduced-motion:reduce/);
  assert.match(html,/shadow-vapor/);
});
test('foreground uses only owned elite artwork and falls back to the sentinel',()=>{
  const start=html.indexOf('  function updateShadowArt(){'),end=html.indexOf('  function awakenShadow()',start);
  const classes=new Set(),attrs={},wrap={classList:{toggle:(key,on)=>on?classes.add(key):classes.delete(key)}};
  const image={getAttribute:k=>attrs[k],removeAttribute:k=>delete attrs[k],set src(v){attrs.src=v;}};
  const name={};
  const env={shadowState:{equippedElite:'e1'},collection:{elites:{}},ELITE_SOLDIERS:[{id:'e1',name:'حارس',src:'data:image/example'}],
    $:s=>({'#shadowWrap':wrap,'#selectedShadowArt':image,'#shadowArtName':name})[s]};
  vm.createContext(env);vm.runInContext(html.slice(start,end)+';globalThis.update=updateShadowArt;',env);
  env.update();assert.equal(image.hidden,true);assert.equal(classes.has('has-selected'),false);
  env.collection.elites.e1=1;env.update();
  assert.equal(image.hidden,false);assert.equal(attrs.src,'data:image/example');assert.equal(name.textContent,'حارس');
  env.shadowState.equippedElite=null;env.update();
  assert.equal(image.hidden,true);assert.equal(attrs.src,undefined);
});
