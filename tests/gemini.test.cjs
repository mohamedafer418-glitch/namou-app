const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const html=fs.readFileSync(require('node:path').join(__dirname,'../index.html'),'utf8');
const source=html.slice(html.indexOf('  function geminiRequestBody('),html.indexOf('  async function callAnthropicChat('));
function client(fetch,profile={geminiKey:'test'}) {
  const ctx={fetch,profile,AbortController,TextDecoder,setTimeout,clearTimeout,statusMessage:()=>null};
  vm.createContext(ctx);
  vm.runInContext(source+';globalThis.api={requestGemini,geminiRequestBody,geminiEvent};',ctx);
  return ctx.api;
}
test('fast mode streams text across UTF-8 and SSE boundaries',async()=>{
  const event=t=>'data: '+JSON.stringify({candidates:[{content:{parts:[{text:t}]}}]})+'\r\n\r\n';
  const bytes=new TextEncoder().encode(event('مرحبًا')+event(' بك'));
  let request;
  const api=client(async(url,opts)=>{
    request={url,body:JSON.parse(opts.body)};
    return new Response(new ReadableStream({start(c){
      for(let i=0;i<bytes.length;i+=3)c.enqueue(bytes.slice(i,i+3));
      c.close();
    }}));
  });
  const pieces=[];
  const result=await api.requestGemini([{role:'user',content:'سؤال'}],'تعليمات',null,{onText:t=>pieces.push(t)});
  assert.equal(result,'مرحبًا بك');
  assert.deepEqual(pieces,['مرحبًا','مرحبًا بك']);
  assert.match(request.url,/gemini-3\.5-flash-lite:streamGenerateContent/);
  assert.equal(request.body.generationConfig.thinkingConfig.thinkingLevel,'minimal');
  assert.equal(request.body.systemInstruction.parts[0].text,'تعليمات');
});
test('balanced non-streaming responses and image payload',async()=>{
  let request;
  const api=client(async(url,opts)=>{
    request={url,body:JSON.parse(opts.body)};
    return Response.json({candidates:[{content:{parts:[{thought:true,text:'hidden'},{text:'done'}]}}]});
  },{geminiKey:'test',geminiSpeed:'balanced'});
  assert.equal(await api.requestGemini([{role:'user',content:'hi'}],'system',{mimeType:'image/jpeg',base64:'abc'}),'done');
  assert.match(request.url,/gemini-3\.8-flash:generateContent/);
  assert.equal(request.body.generationConfig.thinkingConfig.thinkingLevel,'low');
  assert.equal(request.body.contents[0].parts[0].inlineData.data,'abc');
});
test('cancellation is forwarded and HTTP errors are reported',async()=>{
  const controller=new AbortController();
  const api=client(async(_url,opts)=>{
    assert.equal(opts.signal.aborted,true);
    throw new Error('aborted');
  });
  controller.abort();
  await assert.rejects(api.requestGemini([],'',null,{signal:controller.signal}),/aborted/);
  const failing=client(async()=>Response.json({error:{message:'quota'}},{status:429}));
  await assert.rejects(failing.requestGemini([],'',null),/quota/);
});
