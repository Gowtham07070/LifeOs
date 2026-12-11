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
