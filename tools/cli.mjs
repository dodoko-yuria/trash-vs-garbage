import { readFile, writeFile, mkdir, rename, rm } from 'node:fs/promises';
import { resolve, join, dirname } from 'node:path';
import { createHash, randomUUID } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { invariant, indexRows, validateCatalog, reconcile, approve, buildTable, summarize } from './core.mjs';

const root = fileURLToPath(new URL('../', import.meta.url));
const config = JSON.parse(await readFile(join(root,'sources.json'),'utf8'));
const hash = text => createHash('sha256').update(text,'utf8').digest('hex');
const read = async path => JSON.parse(await readFile(path,'utf8'));
const serialize = value => JSON.stringify(value,null,2)+'\n';
async function atomic(path,value){
  await mkdir(dirname(resolve(path)),{recursive:true});
  const tmp=resolve(path)+'.'+randomUUID()+'.tmp';
  try { await writeFile(tmp,serialize(value),{flag:'wx'}); await rename(tmp,resolve(path)); }
  finally { await rm(tmp,{force:true}); }
}
async function load(path, allowMissing=false){
  try{return validateCatalog(await read(path));}
  catch(e){if(allowMissing&&e.code==='ENOENT')return {format:1,tables:{},retired:{}};throw e;}
}
async function source(dir,table){
  invariant(Object.hasOwn(config.tables,table),'Unsupported table: '+table);
  return indexRows(await read(join(dir,config.tables[table].source)),config.tables[table]);
}
function usage(){throw new Error('Usage: sync <source-dir> <donor-dir> <catalog.json> | review <source-dir> <catalog.json> <table> <review.json> | approve <source-dir> <catalog.json> <table> <id> <translation.txt> | build <source-dir> <catalog.json> <new-output-dir>');}
async function main(){
 const [cmd,...a]=process.argv.slice(2);
 if(cmd==='sync'&&a.length===3){
  const [src,donor,path]=a, catalog=await load(path,true);
  const report={};
  catalog.retired ??= {};
  for(const [table,spec] of Object.entries(config.tables)){
   const r=reconcile(await source(src,table),await read(join(donor,spec.donor)),catalog.tables[table]??{},hash);
   catalog.tables[table]=r.rows;
   catalog.retired[table]={...(catalog.retired[table]??{}),...r.retired};
   report[table]={...summarize(r.rows),removed:Object.keys(r.retired).length,orphan_donor:r.orphans.length};
  }
  catalog.sources=config.sources;
  await atomic(path,catalog);
  console.log(serialize(report));return;
 }
 if(cmd==='review'&&a.length===4){
  const [src,path,table,out]=a,catalog=await load(path),rows=await source(src,table);
  invariant(Object.hasOwn(catalog.tables,table),'Table not synchronized');
  invariant(resolve(path)!==resolve(out),'Review output cannot overwrite catalog');
  await atomic(out,[...rows].map(([id,en])=>({id,en,...catalog.tables[table][id]})));return;
 }
 if(cmd==='approve'&&a.length===5){
  const [src,path,table,id,file]=a,catalog=await load(path);
  invariant(Object.hasOwn(catalog.tables,table),'Table not synchronized');
  const ru=(await readFile(file,'utf8')).replace(/\r?\n$/,'');
  approve(await source(src,table),catalog.tables[table],id,ru,hash);
  await atomic(path,catalog);return;
 }
 if(cmd==='build'&&a.length===3){
  const [src,path,out]=a,catalog=await load(path),files={},payload={};
  invariant(JSON.stringify(catalog.sources)===JSON.stringify(config.sources),'Source pins changed; synchronize first');
  let count=0;
  for(const table of Object.keys(config.tables)){
   invariant(Object.hasOwn(catalog.tables,table),'Table not synchronized: '+table);
   const entries=buildTable(await source(src,table),catalog.tables[table],hash);
   const content=serialize(entries);
   if(Object.keys(entries).length){
    const name='tables/'+table+'.json';
    payload[name]=content;files[name]=hash(content);
    count+=Object.keys(entries).length;
   }
  }
  invariant(count>0,'No approved translations; refusing to build empty package');
  await mkdir(out,{recursive:false});
  try {
   await mkdir(join(out,'tables'));
   for(const [name,content] of Object.entries(payload))await writeFile(join(out,name),content,{flag:'wx'});
   await writeFile(join(out,'manifest.json'),serialize({format:1,kind:'localization-data-preview',version:'0.1.0-dev',locale:'ru-RU',game:config.game,sources:config.sources,approved_entries:count,files}),{flag:'wx'});
  } catch(e){await rm(out,{recursive:true,force:true});throw e;}
  console.log('Approved entries: '+count);return;
 }
 usage();
}
try{await main();}catch(e){console.error(e.message);process.exitCode=1;}
