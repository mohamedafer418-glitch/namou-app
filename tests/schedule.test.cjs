const test=require('node:test'),assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const html=fs.readFileSync(require('node:path').join(__dirname,'../index.html'),'utf8');
const source=html.slice(html.indexOf('  function parseScheduleProposal('),html.indexOf('  let pendingSchedule'));
function todayKey(d=new Date()){
  const pad=n=>String(n).padStart(2,'0');
  return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate());
}
const ctx={todayKey};vm.createContext(ctx);
vm.runInContext(source+';globalThis.api={parseScheduleProposal,scheduleOverlaps};',ctx);
const {parseScheduleProposal:parse,scheduleOverlaps:overlaps}=ctx.api;
const actions=html.slice(html.indexOf('  let lastScheduleTarget'),html.indexOf("  $('#scheduleRows').addEventListener"));
vm.runInContext(actions+';globalThis.actions={scheduleIntent,relativeScheduleTime,resolveScheduleOperations,claimsScheduleChange};',ctx);
const {scheduleIntent,relativeScheduleTime,resolveScheduleOperations}=ctx.actions;
const now=new Date(2026,11,22,10,0);
test('parses multiple editable tasks and fenced JSON',()=>{
  const fence=String.fromCharCode(96).repeat(3);
  const raw=fence+'json\n'+JSON.stringify({tasks:[
    {task:'مراجعة',date:'2026-12-22',time:'11:00',category:'study',duration:45},
    {task:'راحة',date:'2026-12-23',time:null,category:'rest',duration:15}
  ]})+'\n'+fence;
  const result=parse(raw,now);
  assert.equal(result.length,2);
  assert.equal(result[0].reminder,true);
  assert.equal(result[1].time,'');
  assert.equal(result[0].duration,45);
});
test('rejects invalid dates and times, and past appointments',()=>{
  for(const [date,time] of [['2026-02-30',''],['2026-12-21',''],['2026-12-22','09:00'],['2026-12-23','25:00']]){
    assert.throws(()=>parse(JSON.stringify({task:'test',date,time}),now));
  }
});
test('detects overlaps including midnight and ignores unselected proposals',()=>{
  const conflicts=overlaps([
    {date:'2026-12-23',time:'00:10',duration:20},
    {date:'2026-12-23',time:'00:20',duration:20},
    {date:'2026-12-23',time:'00:15',duration:20,selected:false}
  ],[{date:'2026-12-22',time:'23:50',duration:30}]);
  assert.equal(conflicts.has(0),true);
  assert.equal(conflicts.has(1),true);
  assert.equal(conflicts.has(2),false);
});
test('routes the reported Arabic request and correction to scheduling',()=>{
  assert.equal(scheduleIntent('اضف لجدولي ان ادرس بعد30دقيقة',false).requested,true);
  assert.equal(scheduleIntent('ليس زولوجي بل فيزيولوجي',true).edit,true);
  assert.equal(scheduleIntent('اشرح جدول الضرب',false).requested,false);
  const relative=relativeScheduleTime('بعد ٣٠ دقيقة',new Date(2026,11,22,23,45));
  assert.equal(relative.date,'2026-12-23');
  assert.equal(relative.time,'00:15');
  assert.equal(ctx.actions.claimsScheduleChange('تم، ضفت لك جلسة زولوجي كمان نص ساعة.'),true);
  assert.equal(ctx.actions.claimsScheduleChange('ولا يهمك، عدلتها لفيزيولوجي.'),true);
});
test('correction keeps the real task reference and its time',()=>{
  const refs=[{ref:'S1',kind:'saved',item:{id:'t1',task:'زولوجي',date:'2026-12-23',time:'10:00',cat:'study',duration:45,reminder:true}}];
  const result=resolveScheduleOperations(JSON.stringify({operations:[{action:'update',target:'S1',task:'فيزيولوجي'}]}),refs,now,true);
  assert.equal(result.items[0].target.id,'t1');
  assert.equal(result.items[0].task,'فيزيولوجي');
  assert.equal(result.items[0].time,'10:00');
  assert.equal(result.items[0].reminder,true);
  assert.throws(()=>resolveScheduleOperations(JSON.stringify({operations:[{action:'create',task:'بديل',date:'2026-12-23'}]}),refs,now,true));
  assert.throws(()=>resolveScheduleOperations(JSON.stringify({operations:[{action:'update',target:'S99',task:'بديل'}]}),refs,now,true));
});
test('saving writes selected tasks to today and future dates only after validation',async()=>{
  const start=html.indexOf('  async function saveSchedulePreview(');
  const end=html.indexOf('  let lastScheduleTarget',start);
  const writes=[],reminders=[],stored={};
  const today=todayKey(),tomorrowDate=new Date();tomorrowDate.setDate(tomorrowDate.getDate()+1);
  const tomorrow=todayKey(tomorrowDate);
  let rows=[
    {selected:true,task:'مراجعة',date:today,time:'',cat:'study',duration:30,reminder:false},
    {selected:true,task:'درس',date:tomorrow,time:'12:00',cat:'study',duration:45,reminder:true},
    {selected:false,task:'تجاهل',date:tomorrow,time:'',cat:'personal',duration:30,reminder:false}
  ];
  const dom={checked:false,disabled:false,textContent:''};
  const env={todayKey,Date,tasks:[],scheduleSaving:false,pendingSchedule:rows,
    requestNotifPermission:async()=>true,
    $:()=>dom,readScheduleRows:()=>rows,loadScheduleExisting:async()=>[],
    scheduleOverlaps:()=>new Set(),storeGet:async k=>stored[k]||[],
    storeSet:async(k,v)=>{writes.push(k);stored[k]=v;},scheduleReminder:t=>reminders.push(t),
    renderTasks(){},updateProgress(){},renderWeekStrip(){},renderCalendarList(){},
    assistHistory:[],renderThread(){},clearReminder(){},lastScheduleTarget:null,
    clearSchedulePreview(){env.pendingSchedule=[];},updateScheduleWarning(){},toast(){}};
  vm.createContext(env);
  vm.runInContext(html.slice(start,end)+';globalThis.save=saveSchedulePreview;',env);
  assert.equal(writes.length,0);
  await env.save();
  assert.deepEqual(writes,['tasks:'+today,'tasks:'+tomorrow]);
  assert.equal(stored['tasks:'+tomorrow][0].reminder,true);
  assert.equal(stored['tasks:'+tomorrow][0].duration,45);
  assert.equal(reminders.length,0);
  rows=[{selected:true,task:'خطأ',date:'2000-01-01',time:'',duration:30,reminder:false}];
  await env.save();
  assert.equal(writes.length,2);
  assert.ok(dom.textContent);
});
test('saving an edit replaces the original task and preserves its fields',async()=>{
  const start=html.indexOf('  async function saveSchedulePreview('),end=html.indexOf('  let lastScheduleTarget',start);
  const today=todayKey(),original={id:'t1',text:'زولوجي',cat:'study',time:'',image:'image',priority:true,done:false};
  const stored={['tasks:'+today]:[original]},history=[];
  const dom={checked:false,disabled:false,textContent:''};
  const env={todayKey,Date,tasks:[original],scheduleSaving:false,pendingSchedule:[{}],lastScheduleTarget:null,
    $:()=>dom,readScheduleRows:()=>[{selected:true,target:{id:'t1',date:today},task:'فيزيولوجي',date:today,time:'',cat:'study',duration:30,reminder:false}],
    loadScheduleExisting:async()=>[{...original,date:today}],scheduleOverlaps:()=>new Set(),
    storeGet:async k=>stored[k]||[],storeSet:async(k,v)=>{stored[k]=v;},clearReminder(){},scheduleReminder(){},
    renderTasks(){},updateProgress(){},renderWeekStrip(){},renderCalendarList(){},renderThread(){},
    clearSchedulePreview(){env.pendingSchedule=[];},updateScheduleWarning(){},toast(){},assistHistory:history};
  vm.createContext(env);vm.runInContext(html.slice(start,end)+';globalThis.save=saveSchedulePreview;',env);
  await env.save();
  assert.equal(stored['tasks:'+today].length,1);
  assert.equal(stored['tasks:'+today][0].text,'فيزيولوجي');
  assert.equal(stored['tasks:'+today][0].image,'image');
  assert.equal(stored['tasks:'+today][0].priority,true);
  assert.match(history[0].content,/عُدّلت/);
});
