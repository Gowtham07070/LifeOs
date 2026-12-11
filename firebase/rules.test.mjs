import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import {initializeTestEnvironment,assertSucceeds,assertFails} from '@firebase/rules-unit-testing';
import {doc,setDoc,updateDoc,getDoc,getDocs,collection,query,where,limit,serverTimestamp} from 'firebase/firestore';

test('friend consent, task roles, revocation and finance denial',async()=>{
 const env=await initializeTestEnvironment({projectId:'demo-lifeos',firestore:{rules:readFileSync('firebase/firestore.rules','utf8')}});
 try{
  await env.clearFirestore();
  const a=env.authenticatedContext('alice').firestore(),b=env.authenticatedContext('bob').firestore(),e=env.authenticatedContext('eve').firestore(),anon=env.unauthenticatedContext().firestore();
  for(const [client,id] of [[a,'alice'],[b,'bob'],[e,'eve']])await assertSucceeds(setDoc(doc(client,'profiles',id),{uid:id,displayName:id,updatedAt:serverTimestamp()}));
  await assertFails(setDoc(doc(e,'profiles','alice'),{uid:'alice',displayName:'forged',updatedAt:serverTimestamp()}));
  await assertFails(getDocs(collection(a,'profiles')));
  await assertFails(getDoc(doc(anon,'profiles','alice')));
  const c=client=>doc(client,'connections','alice~bob');
  const invite={senderUid:'alice',recipientUid:'bob',status:'PENDING',createdAt:serverTimestamp(),updatedAt:serverTimestamp()};
  await assertFails(setDoc(c(e),invite));
  await assertSucceeds(setDoc(c(a),invite));
  await assertFails(getDoc(c(e)));
  await assertSucceeds(getDocs(query(collection(a,'connections'),where('senderUid','==','alice'),limit(100))));
  await assertFails(getDocs(query(collection(e,'connections'),limit(100))));
  await assertFails(updateDoc(c(a),{status:'ACCEPTED',updatedAt:serverTimestamp()}));
  const task=client=>doc(client,'connections','alice~bob','tasks','test');
  const draft={ownerUid:'alice',assigneeUid:'bob',title:'Test',notes:'',dueDate:null,state:'ASSIGNED',revision:0,signedOffBy:null,signedOffAt:null,createdAt:serverTimestamp(),updatedAt:serverTimestamp()};
  await assertFails(setDoc(task(a),draft));
  await assertSucceeds(updateDoc(c(b),{status:'ACCEPTED',updatedAt:serverTimestamp()}));
  await assertFails(setDoc(task(e),draft));
  await assertSucceeds(setDoc(task(a),draft));
  await assertSucceeds(getDoc(task(b)));
  await assertFails(getDoc(task(e)));
  const change=(state,revision,extra={})=>({state,revision,updatedAt:serverTimestamp(),...extra});
  await assertFails(updateDoc(task(a),change('ACCEPTED',1)));
  await assertSucceeds(updateDoc(task(b),change('ACCEPTED',1)));
  await assertFails(updateDoc(task(b),change('IN_PROGRESS',1)));
  await assertSucceeds(updateDoc(task(b),change('IN_PROGRESS',2)));
  await assertFails(updateDoc(task(b),change('SUBMITTED',3,{signedOffBy:'alice',signedOffAt:serverTimestamp()})));
  await assertSucceeds(updateDoc(task(b),change('SUBMITTED',3,{signedOffBy:'bob',signedOffAt:serverTimestamp()})));
  await assertFails(updateDoc(task(b),change('COMPLETED',4)));
  await assertSucceeds(updateDoc(task(a),change('COMPLETED',4)));
  await assertFails(updateDoc(task(a),{title:'changed'}));
  await assertFails(setDoc(doc(a,'private_users','alice','finance','one'),{amount:100}));
  await assertFails(getDoc(doc(b,'private_users','alice','finance','one')));
  await assertSucceeds(updateDoc(c(a),{status:'REVOKED',updatedAt:serverTimestamp()}));
  await assertFails(getDoc(task(b)));
  await assertFails(getDoc(task(a)));
  await assertFails(updateDoc(c(b),{status:'ACCEPTED',updatedAt:serverTimestamp()}));
 }finally{await env.cleanup();}
});

test('encrypted backup owner and compare-and-set rules',async()=>{
 const env=await initializeTestEnvironment({projectId:'demo-lifeos',firestore:{rules:readFileSync('firebase/firestore.rules','utf8')}});
 try{
  await env.clearFirestore();
  const a=env.authenticatedContext('alice').firestore(),b=env.authenticatedContext('bob').firestore();
  const {Bytes}=await import('firebase/firestore');
  const ref=client=>doc(client,'vault_backups','alice');
  const payload={ciphertext:Bytes.fromUint8Array(new Uint8Array(64)),revision:1,device:'device1',operation:'op1',updatedAt:serverTimestamp()};
  await assertFails(setDoc(ref(b),payload));
  await assertSucceeds(setDoc(ref(a),payload));
  await assertFails(getDoc(ref(b)));
  await assertFails(updateDoc(ref(a),{revision:3,updatedAt:serverTimestamp()}));
  await assertSucceeds(updateDoc(ref(a),{revision:2,device:'other',operation:'op2',updatedAt:serverTimestamp()}));
  await assertFails(updateDoc(ref(a),{revision:2,operation:'stale',updatedAt:serverTimestamp()}));
 }finally{await env.cleanup();}
});

test('shared company consent and exact expense split',async()=>{
 const env=await initializeTestEnvironment({projectId:'demo-lifeos',firestore:{rules:readFileSync('firebase/firestore.rules','utf8')}});
 try{
  await env.clearFirestore();
  const a=env.authenticatedContext('alice').firestore(),b=env.authenticatedContext('bob').firestore(),e=env.authenticatedContext('eve').firestore();
  for(const [client,id] of [[a,'alice'],[b,'bob'],[e,'eve']])await assertSucceeds(setDoc(doc(client,'profiles',id),{uid:id,displayName:id,updatedAt:serverTimestamp()}));
  const company=client=>doc(client,'companies','acme');
  await assertSucceeds(setDoc(company(a),{ownerUid:'alice',name:'ACME',createdAt:serverTimestamp()}));
  const member=client=>doc(client,'company_memberships','acme~bob');
  await assertFails(setDoc(member(e),{companyId:'acme',ownerUid:'alice',memberUid:'bob',status:'PENDING',updatedAt:serverTimestamp()}));
  await assertSucceeds(setDoc(member(a),{companyId:'acme',ownerUid:'alice',memberUid:'bob',status:'PENDING',updatedAt:serverTimestamp()}));
  const expense=client=>doc(client,'companies','acme','expenses','one');
  const empty={uid:null,amount:0,paid:0};
  await assertSucceeds(setDoc(expense(a),{title:'Hosting',payerUid:'alice',amount:10000,split:false,s1:empty,s2:empty,s3:empty,s4:empty,createdAt:serverTimestamp(),updatedAt:serverTimestamp()}));
  await assertFails(getDoc(expense(b)));
  await assertFails(updateDoc(member(a),{status:'ACCEPTED',updatedAt:serverTimestamp()}));
  await assertSucceeds(updateDoc(member(b),{status:'ACCEPTED',updatedAt:serverTimestamp()}));
  await assertSucceeds(getDoc(expense(b)));await assertFails(getDoc(expense(e)));
  const split={split:true,s1:{uid:'alice',amount:5000,paid:0},s2:{uid:'bob',amount:5000,paid:0},updatedAt:serverTimestamp()};
  await assertFails(updateDoc(expense(b),split));
  await assertFails(updateDoc(expense(a),{...split,s2:{uid:'bob',amount:5001,paid:0}}));
  await assertFails(updateDoc(expense(a),{...split,s2:{uid:'eve',amount:5000,paid:0}}));
  await assertSucceeds(updateDoc(expense(a),split));
  await assertFails(updateDoc(expense(b),{s2:{uid:'bob',amount:5000,paid:1000},updatedAt:serverTimestamp()}));
  await assertFails(updateDoc(expense(a),{s2:{uid:'bob',amount:5000,paid:5001},updatedAt:serverTimestamp()}));
  await assertSucceeds(updateDoc(expense(a),{s2:{uid:'bob',amount:5000,paid:2000},updatedAt:serverTimestamp()}));
  await assertSucceeds(updateDoc(member(a),{status:'REVOKED',updatedAt:serverTimestamp()}));
  await assertFails(getDoc(expense(b)));
 }finally{await env.cleanup();}
});
