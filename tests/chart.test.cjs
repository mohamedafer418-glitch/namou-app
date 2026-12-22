const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const html=fs.readFileSync(require('node:path').join(__dirname,'../index.html'),'utf8');
const source=html.slice(html.indexOf('  function renderProgressChart(){'),html.indexOf("  $('#chartSwitch').querySelectorAll"));
function render(mode,days){
  const elements={chartGraphic:{},chartTable:{}};
  const ctx={chartMode:mode,chartDays:days,$:s=>elements[s.slice(1)],Intl};
  vm.createContext(ctx);
  vm.runInContext(source+';renderProgressChart();',ctx);
  return elements;
}
test('bars and lines show daily totals and accessible table',()=>{
  const days=[{date:new Date(2026,11,21),done:2,total:3},{date:new Date(2026,11,22),done:1,total:2}];
  const bars=render('bars',days), line=render('line',days);
  assert.match(bars.chartGraphic.innerHTML,/<rect /);
  assert.match(line.chartGraphic.innerHTML,/<polyline /);
  assert.equal((bars.chartTable.innerHTML.match(/<tr>/g)||[]).length,3);
  assert.match(line.chartGraphic.innerHTML,/role="img"/);
});
test('empty periods have a readable message and valid coordinates',()=>{
  const result=render('line',[{date:new Date(2026,11,22),done:0,total:0}]);
  assert.doesNotMatch(result.chartGraphic.innerHTML,/NaN|Infinity/);
  assert.match(result.chartGraphic.innerHTML,/لا توجد مهام/);
});
