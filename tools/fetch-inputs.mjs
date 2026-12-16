import {readFile,mkdir,writeFile} from 'node:fs/promises';
import {join} from 'node:path';
const config=JSON.parse(await readFile(new URL('../sources.json',import.meta.url),'utf8'));
const target=process.argv[2]??'.work';
for(const [kind,s] of Object.entries(config.sources)){
 const dir=join(target,kind);
 await mkdir(dir,{recursive:true});
 for(const spec of Object.values(config.tables)){
  const name=kind==='english'?spec.source:spec.donor;
  const url='https://raw.githubusercontent.com/'+s.repo+'/'+s.commit+'/'+s.directory+'/'+name;
  const r=await fetch(url,{signal:AbortSignal.timeout(60000)});
  if(!r.ok)throw new Error(name+': HTTP '+r.status);
  const bytes=new Uint8Array(await r.arrayBuffer());
  if(bytes.length>4*1024*1024)throw new Error(name+': file exceeds limit for supported pilot tables');
  JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes));
  await writeFile(join(dir,name),bytes,{flag:'wx'});
  console.log(kind+'/'+name);
 }
}
