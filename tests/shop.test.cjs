const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const html = fs.readFileSync(require('node:path').join(__dirname, '../index.html'), 'utf8');
function section(start, end) {
  const a = html.indexOf(start), b = html.indexOf(end, a + start.length);
  assert.ok(a >= 0 && b > a);
  return html.slice(a, b);
}
function setup(points = 1000) {
  const content = {innerHTML:'', querySelectorAll:() => []};
  const saved = {};
  const context = {
    window:{_streak:{points}}, collection:{plants:{},soldiers:{},elites:{}},
    shadowState:{ownedRanks:[],equippedRank:null}, SHOP_UNLOCK_LEVEL:3,
    ELITE_SOLDIERS:[], $:()=>content, isShopUnlocked:()=>true,
    document:{documentElement:{style:{setProperty(){}}}},
    storeSet:async (key,value)=>{saved[key]=JSON.stringify(value);},
    renderPoints(){}, renderCollection(){}, playChime(){}, toast(){},
    handleRankAction:async()=>{}, handleEliteBuy:async()=>{}
  };
  vm.createContext(context);
  vm.runInContext(section('  const SHADOW_RANKS', '  // نخبة الظل'), context);
  vm.runInContext(section('  let shopTab =', '  async function handleEliteBuy(') +
    '\nthis.api={buyShopProduct,renderShop,plantPrice,PLANT_SPECIES,SOLDIER_TYPES,SHADOW_RANKS,getDecor:()=>gardenDecor};', context);
  return {context, api:context.api, content, saved};
}
test('expanded collections have unique ids and accessible plant shop', () => {
  const {api,content}=setup();
  assert.equal(api.PLANT_SPECIES.length,24);
  assert.equal(api.SOLDIER_TYPES.length,16);
  assert.equal(api.SHADOW_RANKS.length,8);
  assert.equal(new Set(api.PLANT_SPECIES.map(p=>p.id)).size,24);
  api.renderShop();
  assert.match(content.innerHTML,/data-product="plant"/);
});
test('plant purchases persist and cannot be charged twice', async () => {
  const {api,context,saved}=setup(50);
  await api.buyShopProduct('plant','p1');
  await api.buyShopProduct('plant','p1');
  assert.equal(context.window._streak.points,30);
  assert.equal(context.collection.plants.p1,1);
  assert.ok(saved.collection && saved.streak);
});
test('decor is equipped without paying again and insufficient funds are preserved', async () => {
  const {api,context}=setup(100);
  await api.buyShopProduct('decor','dew');
  await api.buyShopProduct('decor','classic');
  await api.buyShopProduct('decor','dew');
  await api.buyShopProduct('plant','p24');
  assert.equal(context.window._streak.points,20);
  assert.equal(api.getDecor().equipped,'dew');
  assert.equal(context.collection.plants.p24,undefined);
});
