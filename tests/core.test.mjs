import test from 'node:test';
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {indexRows,reconcile,approve,buildTable,validTranslation,validateCatalog} from '../tools/core.mjs';
const hash=s=>createHash('sha256').update(s).digest('hex');
const spec={keys:['id'],field:'en'};
test('keys fail closed',()=>{
 assert.throws(()=>indexRows({data_list:[{id:1,en:'a'},{id:1,en:'b'}]},spec),/Duplicate/);
 assert.throws(()=>indexRows({data_list:[{en:'a'}]},spec),/Invalid key/);
 assert.throws(()=>indexRows({data_list:[{id:1}]},spec),/Missing English/);
});
test('candidate does not enter package; approval does',()=>{
 const rows=new Map([['1','Hello {0}'],['2','No'],['3','<b>Yes</b>']]);
 const {rows:records}=reconcile(rows,{'1':'Привет {0}','3':'Да'}, {},hash);
 assert.equal(records['1'].status,'candidate');
 assert.equal(records['2'].status,'missing');
 assert.equal(records['3'].status,'invalid');
 assert.deepEqual(Object.keys(buildTable(rows,records,hash)),[]);
 assert.throws(()=>approve(rows,records,'1','Привет',hash),/control tokens/);
 approve(rows,records,'1','Привет {0}',hash);
 assert.equal(buildTable(rows,records,hash)['1'].ru,'Привет {0}');
 assert.doesNotThrow(()=>validateCatalog({format:1,tables:{sample:records}}));
});
test('update retains approval only with exact source',()=>{
 const old=new Map([['1','Hello'],['2','Old'],['3','Removed']]);
 const {rows:records}=reconcile(old,{'1':'Привет','2':'Старое'}, {},hash);
 approve(old,records,'1','Привет',hash);
 approve(old,records,'2','Старое',hash);
 const fresh=new Map([['1','Hello'],['2','New']]);
 assert.throws(()=>buildTable(fresh,records,hash),/Stale approval/);
 const n=reconcile(fresh,{'2':'Новое','9':'Лишнее'},records,hash);
 assert.equal(n.rows['1'].status,'approved');
 assert.equal(n.rows['2'].status,'stale');
 assert.equal(n.rows['2'].ru,'Старое');
 assert.ok(n.retired['3']);
 assert.deepEqual(n.orphans,['9']);
 assert.deepEqual(Object.keys(buildTable(fresh,n.rows,hash)),['1']);
});
test('control token validation',()=>{
 assert.equal(validTranslation('<b>Yes</b> %s','<b>Да</b> %s'),true);
 assert.equal(validTranslation('<b>Yes</b> %s','Да %s'),false);
 assert.equal(validTranslation('Hello {0}','Привет {1}'),false);
});
