export function invariant(ok, message){if(!ok)throw new Error(message);}

export function object(value){return value!==null&&typeof value==="object"&&!Array.isArray(value);}

export function rowKey(row,spec){return spec.keys.map(k=>{const v=row[k];invariant((typeof v==="number"&&Number.isSafeInteger(v))||(typeof v==="string"&&v.length>0&&!v.includes("_")),`Invalid key field ${k}`);return String(v);}).join("_");}

export function indexRows(document,spec){
 invariant(object(document)&&Array.isArray(document.data_list),"Expected data_list array");
 const rows=new Map();
 for(const row of document.data_list){
  invariant(object(row),"Invalid row");
  const id=rowKey(row,spec);
  invariant(!rows.has(id),`Duplicate source ID: ${id}`);
  invariant(typeof row[spec.field]==="string",`Missing English string: ${id}`);
  rows.set(id,row[spec.field]);
 }
 return rows;
}

export function tokens(text){
 const tags=text.match(/<\/?[A-Za-z][^<>\r\n]*>|(?:\[(?:\/?[A-Za-z][A-Za-z0-9_]*(?:[=:][^\]\r\n]*)?)\])/g)||[];
 const fields=text.match(/\{(?:\d+|[A-Za-z_][A-Za-z0-9_]*)(?:[,:\s][^{}\r\n]*)?\}|%(?:\d+\$)?[-+#0 ]*\d*(?:\.\d+)?[sdifuxX]|\\[nrt]|%%/g)||[];
 return JSON.stringify([tags,fields]);
}

export function validTranslation(en,ru){return typeof ru==="string"&&ru.trim().length>0&&tokens(en)===tokens(ru);}

export function validateCatalog(catalog){
 invariant(object(catalog)&&catalog.format===1&&object(catalog.tables),"Invalid catalog format");
 for(const [table,rows] of Object.entries(catalog.tables)){
  invariant(object(rows),`Invalid table ${table}`);
  for(const [id,row] of Object.entries(rows)){
   invariant(object(row)&&typeof row.source_sha256==="string"&&/^[a-f0-9]{64}$/.test(row.source_sha256)&&["candidate","approved","missing","invalid","stale"].includes(row.status)&&(row.ru===null||typeof row.ru==="string"),`Invalid record ${table}/${id}`);
  }
 }
 return catalog;
}

export function reconcile(rows,donor,old,hash){
 invariant(object(donor)&&object(old),"Invalid donor or catalog table");
 const result=Object.create(null), retired=Object.create(null);
 for(const [id,en] of rows){
  const source_sha256=hash(en);
  const prior=Object.hasOwn(old,id)?old[id]:null;
  if(prior&&prior.source_sha256!==source_sha256){
   result[id]={source_sha256,ru:prior.ru,status:"stale",previous_source_sha256:prior.source_sha256};continue;
  }
  if(prior&&prior.status!=="missing"){
   const status=prior.status==="stale"?"stale":validTranslation(en,prior.ru)?prior.status==="approved"?"approved":"candidate":"invalid";
   result[id]={...prior,status};continue;
  }
  const ru=Object.hasOwn(donor,id)?donor[id]:null;
  invariant(ru===null||typeof ru==="string",`Invalid donor string ${id}`);
  result[id]={source_sha256,ru,status:ru===null?"missing":validTranslation(en,ru)?"candidate":"invalid"};
 }
 for(const [id,entry] of Object.entries(old))if(!rows.has(id))retired[id]=entry;
 return {rows:result,retired,orphans:Object.keys(donor).filter(id=>!rows.has(id))};
}

export function approve(rows,records,id,ru,hash){
 invariant(rows.has(id)&&Object.hasOwn(records,id),`Unknown ID ${id}`);
 const en=rows.get(id), source_sha256=hash(en);
 invariant(records[id].source_sha256===source_sha256,"Source changed; sync and review first");
 invariant(validTranslation(en,ru),"Empty translation or changed control tokens");
 records[id]={source_sha256,ru,status:"approved"};
}

export function buildTable(rows,records,hash){
 const result=Object.create(null);
 for(const [id,entry] of Object.entries(records)){
  if(entry.status!=="approved")continue;
  invariant(rows.has(id)&&hash(rows.get(id))===entry.source_sha256,`Stale approval: ${id}`);
  invariant(validTranslation(rows.get(id),entry.ru),`Invalid approval: ${id}`);
  result[id]={source_sha256:entry.source_sha256,ru:entry.ru};
 }
 return result;
}

export function summarize(rows){const out={total:0,candidate:0,approved:0,missing:0,invalid:0,stale:0};for(const r of Object.values(rows)){out.total++;out[r.status]++;}return out;}
