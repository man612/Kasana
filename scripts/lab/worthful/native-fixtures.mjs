// Synthetic local preview only. No real identity, database, or external services.
import { randomUUID } from 'node:crypto';
import { writeFileSync } from 'node:fs';
import { planningFixtures } from './native-planning-fixtures.mjs';
const uid=9001;
const now=new Date();
const day=d=>d.toISOString().slice(0,10);
const stamp=now.toISOString();
const id=(n)=>'00000000-0000-4000-8000-'+String(n).padStart(12,'0');
const monthStart=new Date(now.getFullYear(),now.getMonth()-11,1,12);
const catDefs=[
 ['Gaji','#35b779'],['Freelance','#35b779'],['Makan & minum','#e39740'],
 ['Belanja rumah','#467fe0'],['Transportasi','#9069d8'],['Hunian & tagihan','#467fe0'],
 ['Kesehatan','#e45c61'],['Hiburan','#d9af35'],['Belanja pribadi','#9069d8'],
 ['Keluarga','#e39740'],['Transfer internal','#888888']
];
const categories=catDefs.map(([name,color],i)=>({id:id(100+i),name,color,icon:["money-20-filled","briefcase-20-filled","food-20-filled","shopping-bag-20-filled","vehicle-car-20-filled","home-20-filled","heart-pulse-20-filled","movies-and-tv-20-filled","wallet-20-filled","people-20-filled","arrow-swap-20-filled"][i],key:null,type:'custom',parentId:null,userId:uid,defaultTagIds:[],applyDefaultTagsOnAiCategorization:false,subCategories:[]}));
const defs=[['BCA - Gaji','current-account',8500000,'BCA','#3466ac'],['Jago - Dana darurat','saving',14500000,'J','#e39740'],['Mandiri - Operasional','current-account',3500000,'M','#467fe0'],['GoPay','digital-wallet',1200000,'G','#35b779'],['DANA','digital-wallet',700000,'D','#467fe0'],['Dompet tunai','cash',850000,'Rp','#9069d8']];
const accounts=defs.map(([name,accountCategory,initialBalance,logoInitials,logoColor],i)=>({id:id(200+i),name,accountCategory,initialBalance,refInitialBalance:initialBalance,currentBalance:initialBalance,refCurrentBalance:initialBalance,creditLimit:0,refCreditLimit:0,type:'system',currencyCode:'IDR',userId:uid,status:'active',defaultPaymentType:null,excludeFromStats:false,logoDomain:null,logoInitials,logoColor,logoIcon:null,logoImageId:null,needsRelink:false,createdAt:monthStart.toISOString(),updatedAt:stamp}));
let tx=[],seq=1000,seed=49187;
function rand(){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296}
function add(date,amount,ai,ci,note,type='expense',extra={}){
 if(date>now)return;
 const a=accounts[ai],c=categories[ci], time=date.toISOString();
 const row={id:id(seq++),amount,refAmount:amount,note,time,userId:uid,transactionType:type,paymentType:ai===5?'cash':ai===3||ai===4?'qris':'bankTransfer',accountId:a.id,categoryId:c.id,currencyCode:'IDR',accountType:'system',refCurrencyCode:'IDR',transferNature:'not_transfer',transferId:null,originalId:'',externalData:{},commissionRate:0,refCommissionRate:0,cashbackAmount:0,originalAmount:null,originalCurrencyCode:null,externalUrl:null,externalReference:null,location:null,refundLinked:false,isPlanned:false,creatorSnapshot:null,createdAt:time,updatedAt:time,category:c,account:{id:a.id,name:a.name,currencyCode:'IDR',accountCategory:a.accountCategory},payeeId:null,tags:[],splits:[],...extra};
 tx.push(row);a.currentBalance+=(type==='income'?amount:-amount);a.refCurrentBalance=a.currentBalance;
}
function move(date,amount,from,to,note){if(date>now)return;const transferId=id(seq++);const extra={transferNature:'transfer_between_user_accounts',transferId};add(date,amount,from,10,note,'expense',extra);add(date,amount,to,10,note,'income',extra)}
const daily=[
 [2,'Nasi ayam & es teh',27000],[2,'Kopi susu',23000],[2,'Warung makan siang',19000],[2,'Makan malam keluarga',85000],
 [3,'Belanja mingguan supermarket',245000],[3,'Buah dan sayur pasar',56000],[4,'Pertalite',80000],[4,'Parkir motor',3000],
 [4,'Ojek online',24000],[6,'Apotek - vitamin',42000],[7,'Bioskop akhir pekan',65000],[8,'Kebutuhan pribadi',115000],
 [2,'Bakso dan minuman',28000],[2,'Sarapan bubur',16000],[3,'Sabun dan kebutuhan rumah',73000]
];
for(let m=0;m<12;m++){
 const y=monthStart.getFullYear(),mo=monthStart.getMonth()+m;
 const date=(d,h=12)=>new Date(y,mo,d,h,Math.floor(rand()*60));
 add(date(1,8),8750000,0,0,'Gaji bulanan','income');
 add(date(6,10),1250000+Math.floor(rand()*8)*250000,0,1,'Pembayaran proyek freelance','income');
 add(date(2),1750000,0,5,'Sewa tempat tinggal');add(date(4),240000,0,5,'Token listrik');
 add(date(5),350000,0,9,'Kiriman keluarga');add(date(9),139000,0,7,'Langganan streaming');
 add(date(12),55000,0,5,'Paket internet seluler');add(date(17),325000,0,5,'Internet rumah');
 add(date(21),54000,0,7,'Langganan musik');move(date(3),1500000,0,1,'Tabungan dana darurat');
 move(date(3,13),1000000,0,2,'Anggaran operasional');move(date(4,9),800000,0,3,'Top up GoPay');
 move(date(4,10),650000,0,4,'Top up DANA');move(date(5,9),700000,0,5,'Tarik tunai ATM');
 for(let j=0;j<30;j++){const [ci,note,base]=daily[Math.floor(rand()*daily.length)];const a=[2,3,4,5][Math.floor(rand()*4)];const amount=Math.round(base*(.8+rand()*.4)/1000)*1000;add(date(1+Math.floor(rand()*28),9+Math.floor(rand()*12)),amount,a,ci,note);}
}
tx.sort((a,b)=>b.time.localeCompare(a.time));
const total=()=>accounts.reduce((s,a)=>s+a.currentBalance,0);
const subscriptions=[['Internet rumah',325000,17,'bill'],['Streaming film',139000,9,'subscription'],['Musik premium',54000,21,'subscription'],['Paket internet',55000,12,'bill']].map(([name,expectedAmount,d,type],i)=>{
 const due=new Date(now.getFullYear(),now.getMonth()+(now.getDate()>=d?1:0),d,12);
 return {id:id(400+i),userId:uid,name,type,transactionType:'expense',expectedAmount,expectedCurrencyCode:'IDR',frequency:'monthly',startDate:day(monthStart),endDate:null,accountId:accounts[0].id,categoryId:categories[5].id,payeeId:null,tagIds:[],matchingRules:{rules:[]},isActive:true,notes:null,dueDate:day(due),anchorDay:d,maxOccurrences:null,finishedAt:null,nextDueDate:day(due),currentPeriod:{id:id(450+i),dueDate:day(due),status:'upcoming'},paidPeriodsCount:11,linkedTransactionsCount:11,logoDomain:null,logoInitials:name[0],logoColor:'#467fe0',logoIcon:null,logoImageId:null,account:{id:accounts[0].id,name:accounts[0].name,currencyCode:'IDR'},category:categories[5],createdAt:monthStart.toISOString(),updatedAt:stamp};
});
const currency={currency:'Indonesian Rupiah',digits:0,number:360,code:'IDR',isDisabled:false};
const base={id:id(300),userId:uid,currencyCode:'IDR',exchangeRate:1,liveRateUpdate:false,isDefaultCurrency:true,currency};
const entitlements={features:['data_export','attachments','budget_plan','goals'],readOnly:false,seats:2,plan:'essential',trialEndsAt:null,budgetPlanTrialEndsAt:null,subscriptions:[],trialUsage:{},featureTrials:{}};
const user={id:uid,username:'raka-demo',email:'raka@preview.test',firstName:'Raka (Simulasi)',lastName:'Pratama',middleName:'',avatar:'',totalBalance:total(),defaultCategoryId:categories[2].id,role:'common',appStoreAccountToken:id(901),createdAt:monthStart.toISOString(),entitlements};
let settings={locale:'id',showSupportButton:false,ui:{transactionsTable:{columnOrder:['date','category','amount','refAmount','originalAmount','account','payee','note','tags','categorizationSource','group','refundIndicator','splitIndicator'],visibleColumns:['date','account','category','payee','amount','refAmount','note','tags'],columnWidths:[],mobileView:'list',desktopView:'table',alwaysShowLockedCells:false}},dashboard:{widgets:[{widgetId:'balance-trend',colSpan:2},{widgetId:'spending-categories',colSpan:1},{widgetId:'subscriptions-overview',colSpan:1},{widgetId:'latest-records',colSpan:1,rowSpan:1,config:{compact:false,showTime:true}}]}};
function mergeSettings(old,patch){if(!patch||typeof patch!=='object'||Array.isArray(patch))return patch;const result={...old};for(const [key,value] of Object.entries(patch)){if(['__proto__','constructor','prototype'].includes(key))continue;result[key]=mergeSettings(result[key],value);}return result;}
function filter(q,includePlanned=false){let rows=(includePlanned?[...tx,...planned].sort((a,b)=>b.time.localeCompare(a.time)):tx).filter(t=>(!q.get('from')||t.time.slice(0,10)>=q.get('from').slice(0,10))&&(!q.get('to')||t.time.slice(0,10)<=q.get('to').slice(0,10)));for(const [k,p] of [['accountIds','accountId'],['categoryIds','categoryId'],['ids','id']])if(q.get(k))rows=rows.filter(t=>q.get(k).split(',').includes(t[p]));if(q.get('transactionType'))rows=rows.filter(t=>t.transactionType===q.get('transactionType'));if(q.get('noteSearch'))rows=rows.filter(t=>t.note.toLowerCase().includes(q.get('noteSearch').toLowerCase()));if(q.get('excludeTransfer')==='true')rows=rows.filter(t=>!t.transferId);if(q.get('isPlanned')==='true')rows=rows.filter(t=>t.isPlanned);if(q.get('isPlanned')==='false')rows=rows.filter(t=>!t.isPlanned);return rows;}
function flow(rows){const clean=rows.filter(t=>!t.transferId);const sum=k=>clean.filter(t=>t.transactionType===k).reduce((s,t)=>s+t.amount,0);const income=sum('income'),expense=sum('expense');const transfers=new Set(rows.filter(t=>t.transferId).map(t=>t.transferId)).size;return {count:clean.length+transfers,income,expense,net:income-expense,transfers};}
function history(q){const start=q.get('from')?.slice(0,10)||day(monthStart),end=q.get('to')?.slice(0,10)||day(now);const first=new Date(start+'T12:00:00Z'),last=new Date(end+'T12:00:00Z');const result=[];const asc=[...tx].reverse();const balances=accounts.map(a=>a.initialBalance);let i=0;for(let d=first;d<=last&&result.length<1500;d=new Date(+d+86400000)){const date=day(d);while(i<asc.length&&asc[i].time.slice(0,10)<=date){const t=asc[i++],index=accounts.findIndex(a=>a.id===t.accountId);balances[index]+=t.amount*(t.transactionType==='income'?1:-1);}const sum=balances.reduce((s,v)=>s+v,0);result.push({date,accountsBalance:sum,portfoliosBalance:0,venturesBalance:0,vehiclesBalance:0,loansBalance:0,totalBalance:sum,byAccount:balances.slice()});}return result;}
const tags=[['Harian','#467fe0'],['Kebutuhan rutin','#35b779'],['Proyek freelance','#9069d8'],['Transportasi','#e39740'],['Keluarga','#e45c61']].map(([name,color],i)=>({id:id(500+i),userId:uid,name,color,icon:null,description:null,createdAt:stamp,remindersCount:0}));
const logo=(name,color)=>({logoDomain:null,logoInitials:name.slice(0,2).toUpperCase(),logoColor:color,logoIcon:null,logoImageId:null});
const merchants=[['Gaji bulanan','PT Aruna Digital',0],['Pembayaran proyek freelance','Studio Sagara',1],['Nasi ayam','Warung Bu Sari',2],['Kopi susu','Kedai Rona',2],['supermarket','Pasar Swalayan',3],['Pertalite','SPBU Nusantara',4],['Sewa tempat','Hunian Cempaka',5],['Token listrik','PLN',5],['Internet rumah','Internet rumah',5],['Paket internet','Operator seluler',5],['streaming','Streaming film',7],['musik','Musik premium',7],['Apotek','Apotek Sehat',6],['Kiriman keluarga','Keluarga',9]];
const payees=merchants.map(([,name,ci],i)=>({id:id(550+i),userId:uid,name,normalizedName:name.toLowerCase(),defaultCategoryId:categories[ci].id,categorizationMode:'hint',defaultTagIds:[],defaultLocation:null,logoSource:'manual',...logo(name,categories[ci].color),createdAt:stamp,updatedAt:stamp,aliases:[],defaultCategory:categories[ci]}));
for(const t of tx){if(t.transferId)continue;const i=merchants.findIndex(([match])=>t.note.toLowerCase().includes(match.toLowerCase()));if(i>=0)t.payeeId=payees[i].id;const ci=categories.findIndex(c=>c.id===t.categoryId);const tag=ci===1?2:ci===4?3:ci===9?4:ci===5?1:ci===2||ci===3?0:-1;if(tag>=0)t.tags=[tags[tag]];}
const payeeRows=(rows=tx)=>payees.map(p=>{const matches=rows.filter(t=>t.payeeId===p.id);return {...p,stats:{payeeId:p.id,transactionCount:matches.length,netFlowRef:matches.reduce((sum,t)=>sum+(t.transactionType==='income'?t.refAmount:-t.refAmount),0),firstSeenAt:matches.at(-1)?.time??null,lastSeenAt:matches[0]?.time??null,topCategoryId:p.defaultCategoryId}};});
const planned=[['Servis motor berkala',275000,4,5],['Belanja kebutuhan rumah',450000,3,10],['Pembayaran proyek desain',2250000,1,12]].map(([note,amount,ci,days],i)=>{const t=tx.find(t=>!t.transferId&&t.categoryId===categories[ci].id);const time=new Date(+now+days*86400000).toISOString();return {...t,id:id(650+i),note,amount,refAmount:amount,time,createdAt:stamp,updatedAt:stamp,isPlanned:true,creatorSnapshot:null,payeeId:null};});
const plannedSummary=()=>accounts.flatMap(a=>{const rows=planned.filter(t=>t.accountId===a.id);if(!rows.length)return [];const delta=rows.reduce((sum,t)=>sum+(t.transactionType==='income'?t.amount:-t.amount),0);return [{accountId:a.id,currencyCode:'IDR',plannedDelta:delta,refPlannedDelta:delta,count:rows.length,latestTime:rows.map(t=>t.time).sort().at(-1)}];});
const groups=[['Kebutuhan rumah berkala',3],['Transportasi dan mobilitas',4]].map(([name,ci],i)=>{const rows=tx.filter(t=>t.categoryId===categories[ci].id&&!t.transferId).slice(0,6);return {id:id(680+i),name,note:'Kelompok transaksi simulasi',icon:null,iconColor:categories[ci].color,createdAt:stamp,updatedAt:stamp,transactionCount:rows.length,dateFrom:rows.at(-1)?.time??null,dateTo:rows[0]?.time??null,netRefAmount:rows.reduce((sum,t)=>sum+(t.transactionType==='income'?t.refAmount:-t.refAmount),0),transactions:rows};});
const planning=planningFixtures({id,day,now,stamp,monthStart,accounts,categories,tags,tx,planned,subscriptions,uid,logo});
const summary={transactions:tx.length,accounts:accounts.length,categories:categories.length,subscriptions:subscriptions.length,months:12,balance:total(),negativeAccounts:accounts.filter(a=>a.currentBalance<0).map(a=>a.name),income:flow(tx).income,expense:flow(tx).expense};
writeFileSync(new URL('./native-fixture.json',import.meta.url),JSON.stringify({synthetic:true,summary,user,accounts,categories,transactions:tx,subscriptions,planned,tags,payees:payeeRows(),groups,goals:planning.goals,trackers:planning.trackers,budgetPlan:planning.plan},null,2));
console.log('[native-lab] synthetic fixture:',JSON.stringify(summary));
const emptyLists=new Set(['/account-group','/tags','/payees/lookup','/loans','/vehicles','/venture/deals','/venture/platforms','/investments/portfolios','/investments/portfolios/summaries','/trackers','/goals','/budget-plans','/transaction-templates','/bank-data-providers','/subscription-candidates','/transaction-automations','/user/currencies/rates','/user/sessions']);
const seen=new Set();
function respond(req,res){const u=new URL(req.url,'http://127.0.0.1:18766'),p=u.pathname.replace(/^\/api\/v1/,'');const q=u.searchParams;const method=req.method;const json=(v,status=200,raw=false)=>{res.statusCode=status;res.setHeader('Content-Type','application/json; charset=utf-8');res.setHeader('Cache-Control','no-store');res.end(JSON.stringify(raw?v:status===200?{status:'success',response:v}:{status:'error',response:{code:'NOT_FOUND',message:String(v)}}));};
 if(p==='/auth/get-session')return json({session:{id:id(902),token:'native-fixture-session',userId:id(901),createdAt:stamp,updatedAt:stamp,expiresAt:new Date(Date.now()+86400000).toISOString()},user:{id:id(901),name:'Raka (Simulasi)',email:user.email,emailVerified:true,image:null,createdAt:stamp,updatedAt:stamp}},200,true);
 if(p==='/user/settings'&&['PATCH','PUT'].includes(method)){let b='';req.on('data',x=>b+=x);req.on('end',()=>{try{settings=mergeSettings(settings,JSON.parse(b));json(settings)}catch{json('Invalid settings',400)}});return;}
 if(method!=='GET')return json('Mode preview: mutasi finansial tidak tersedia',405);
 if(p==='/sse/events'){res.writeHead(200,{'Content-Type':'text/event-stream','Cache-Control':'no-cache','Connection':'keep-alive'});res.write(': connected\n\n');return;}
 if(p==='/import/batch-delete/status')return json({state:'idle'});
 if(p==='/user/ai/categorization/status')return json({status:'idle'});
 if(p==='/auth/list-accounts'||p==='/auth/passkey/list-user-passkeys')return json([],200,true);
 if(p==='/bank-data-providers')return json({providers:[]});
 if(p==='/bank-data-providers/connections')return json({connections:[]});
 if(p==='/investments/portfolios')return json({data:[]});
 if(p==='/investments/portfolios/annualized-returns')return json([]);
 if(p==='/transactions/trash')return json([]);
 if(p==='/automations')return json([]);
 if(p==='/user/settings/ai/custom-instructions')return json({instructions:null});
 if(p==='/user/settings/ai/features')return json({features:[],aiAllowance:null});
 if(p==='/transaction-groups')return json(groups.map(({transactions,...g})=>q.get('includeTransactions')==='true'?{...g,transactions}:g));
 if(p.startsWith('/transaction-groups/')){const g=groups.find(g=>g.id===p.split('/').at(-1));return g?json(g):json('Grup tidak ditemukan',404);}
 if(p==='/tags')return json(tags);
 if(p==='/payees/lookup')return json(payees);
 if(p==='/payees/ignored-names')return json([]);
 if(p.startsWith('/payees/')){const payee=payeeRows().find(v=>v.id===p.split('/').at(-1));return payee?json(payee):json('Penerima tidak ditemukan',404);}
 if(p==='/budget-plans')return json([planning.plan]);
 if(p==='/budget-plans/'+planning.plan.id)return json({plan:planning.plan,accountIds:accounts.map(a=>a.id),lines:planning.lines});
 if(p==='/budget-plans/'+planning.plan.id+'/periods')return json(planning.periods);
 if(p==='/budget-plans/'+planning.plan.id+'/trends'){const until=planning.periods.findIndex(x=>x.id===q.get('until'));const end=until<0?planning.periods.findIndex(x=>x.isCurrent)+1:until+1;const selected=planning.periods.slice(Math.max(0,end-Number(q.get('count')||6)),end);return json({periods:selected.map(period=>{const v=planning.budgetView(period);return {periodId:period.id,startDate:period.startDate,endDate:period.endDate,assigned:v.header.totalAssigned,activity:v.header.totalActivity,available:v.header.totalAvailable,carriedIn:0,lines:v.lines.map(({lineId,assigned,activity,available})=>({lineId,assigned,activity,available}))};})});}
 if(p.startsWith('/budget-plans/'+planning.plan.id+'/periods/')){const parts=p.split('/'),period=planning.periods.find(x=>x.id===parts[4]);if(!period)return json('Periode tidak ditemukan',404);return json(parts[5]==='scheduled'?planning.scheduled(period):planning.budgetView(period));}
 if(p==='/goals')return json(planning.goals);
 if(p.startsWith('/goals/')){const goal=planning.goals.find(x=>x.id===p.split('/')[2]);return goal?json(goal):json('Tujuan tidak ditemukan',404);}
 if(p==='/trackers')return json(planning.trackers.filter(x=>!q.get('status')||q.get('status').split(',').includes(x.status)));
 if(p.startsWith('/trackers/')){const parts=p.split('/'),tracker=planning.trackers.find(t=>t.id===parts[2]);if(!tracker)return json('Pelacak tidak ditemukan',404);if(parts.length===3)return json(tracker);if(parts[3]==='stats')return json(planning.trackerStats(tracker));}
 if(p==='/stats/venture-contributions')return json([]);
 if(p==='/stats/investment-contributions')return json({buckets:[],portfolios:[]});
 if(p==='/user')return json({...user,totalBalance:total()});
 if(p==='/user/settings')return json(settings);
 if(p==='/user/settings/onboarding')return json({completedTasks:[],isDismissed:true,dismissedAt:stamp});
 if(p==='/user/currencies/base')return json(base);
 if(p==='/user/currencies')return json([base]);
 if(p==='/models/currencies')return json([currency]);
 if(p==='/user/currencies/change-base/status')return json({status:'idle'});
 if(p==='/accounts')return json(accounts);
 if(p==='/categories')return json(categories);
 if(p==='/transactions'){const rows=filter(q,true);if(q.get('order')==='ASC')rows.reverse();const offset=Number(q.get('offset')||0),limit=Number(q.get('limit')||100);return json(rows.slice(offset,offset+limit));}
 if(p==='/transactions/summary')return json(flow(filter(q,true)));
 if(p==='/transactions/planned-summary')return json(plannedSummary());
 if(p==='/transactions/by-ids')return json(filter(q,true));
 if(p.startsWith('/transactions/transfer/')){const pair=tx.filter(t=>t.transferId===p.split('/').at(-1));return pair.length?json(pair):json('Transfer tidak ditemukan',404);}
 if(p.match(/^\/transactions\/[0-9a-f-]{36}$/))return json([...tx,...planned].find(t=>t.id===p.split('/').at(-1))??null);
 if(p==='/stats/earliest-transaction-date')return json(tx.at(-1)?.time??null);
 if(p==='/stats/combined-balance-history')return json(history(q).map(({byAccount,...r})=>r));
 if(p==='/stats/balance-history')return json(history(q).flatMap(r=>r.byAccount.map((amount,i)=>({date:r.date,amount,accountId:accounts[i].id}))));
 if(p==='/stats/expenses-amount-for-period')return json(flow(filter(q)).expense);
 if(p==='/stats/spendings-by-categories'){const result={};for(const t of filter(q).filter(t=>!t.transferId)){if(q.get('type')&&t.transactionType!==q.get('type'))continue;const c=t.category;const r=result[c.id]??={name:c.name,color:c.color,amount:0,income:0,expense:0};r.amount+=t.amount;r[t.transactionType]+=t.amount;}return json(result);}
 if(p==='/stats/cash-flow'){const rows=filter(q), f=flow(rows);return json({periods:[{periodStart:q.get('from')||day(monthStart),periodEnd:q.get('to')||day(now),income:f.income,expenses:f.expense,netFlow:f.net,categories:[]}],totals:{income:f.income,expenses:f.expense,netFlow:f.net,savingsRate:f.income?100*f.net/f.income:0}});}
 if(p==='/subscriptions')return json(subscriptions.filter(s=>!q.get('type')||s.type===q.get('type')));
 if(p==='/subscriptions/summary'){const list=subscriptions.filter(s=>!q.get('type')||s.type===q.get('type'));const sum=list.reduce((s,v)=>s+v.expectedAmount,0),avg=flow(tx).income/12;return json({estimatedMonthlyCost:sum,projectedYearlyCost:sum*12,expectedMonthlyIncome:0,activeCount:{expense:list.length,income:0},currencyCode:'IDR',averageMonthlyIncome:avg,percentOfIncome:sum/avg*100,lookbackMonths:Number(q.get('lookbackMonths')||6)});}
 if(p==='/notifications')return json({data:[]});
 if(p==='/notifications/unread-count')return json({count:0});
 if(p==='/auth/features')return json({emailEnabled:false,socialProviders:[],oidc:null});
 if(p==='/auth/signups-open')return json({signupsOpen:false});
 if(p==='/payees'){let rows=payeeRows(q.get('accountId')?tx.filter(t=>t.accountId===q.get('accountId')):tx);if(q.get('q'))rows=rows.filter(p=>p.normalizedName.includes(q.get('q').toLowerCase()));rows.sort((a,b)=>b.stats.transactionCount-a.stats.transactionCount);const offset=Number(q.get('offset')||0);return json(rows.slice(offset,offset+Number(q.get('limit')||50)));}
 if(emptyLists.has(p))return json([]);
 if(!seen.has(p)){seen.add(p);console.warn('[native-lab] unimplemented read:',p);}
 return json('Endpoint belum tersedia pada fixture lokal',404);
}
export function fixturePlugin(){return {name:'lajur-native-synthetic-preview',apply:'serve',configureServer(server){server.middlewares.use((req,res,next)=>{const p=req.url.split('?')[0];if(p==='/config.js'){res.setHeader('Content-Type','application/javascript');return res.end('window.__APP_CONFIG__={API_HTTP:window.location.origin,API_VER:"/api/v1",IS_SELF_HOST:"true",POSTHOG_KEY:"",SENTRY_DSN:"",LOGO_DEV_TOKEN:""};');}if(p.startsWith('/api/v1/'))return respond(req,res);next();});}};}
