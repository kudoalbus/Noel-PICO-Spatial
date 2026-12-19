// Procedural assets for PICO Spatial. Run with Node 18+; no external packages.
import {writeFileSync} from 'node:fs'
import {deflateSync} from 'node:zlib'
import {fileURLToPath} from 'node:url'
const out=fileURLToPath(new URL('../app/src/main/assets/',import.meta.url))
const {cos,sin,PI,sqrt,abs,pow,min,max}=Math, TAU=PI*2
let seed=122519
function rand(){seed=(Math.imul(1664525,seed)+1013904223)>>>0;return seed/4294967296}
const pick=a=>a[Math.floor(rand()*a.length)], range=(a,b)=>a+(b-a)*rand()
const V=(x,y,z)=>[x,y,z], add=(a,b)=>[a[0]+b[0],a[1]+b[1],a[2]+b[2]], mul=(a,s)=>[a[0]*s,a[1]*s,a[2]*s], sub=(a,b)=>add(a,mul(b,-1)), along=(p,a,s)=>add(p,mul(a,s)),mix=(p,q,t)=>along(p,sub(q,p),t)
const cross=([x,y,z],[u,v,w])=>[y*w-z*v,z*u-x*w,x*v-y*u],unit=a=>mul(a,1/(Math.hypot(...a)||1))
const up=[0,1,0], side=[1,0,0], near=[0,0,1], O=[0,0,0],rad=a=>[sin(a),0,cos(a)], ring=(a,r,h)=>[sin(a)*r,h,cos(a)*r]
const hex=s=>[0,2,4].map(i=>parseInt(s.slice(i,i+2),16))
const tone=(c,k)=>hex(c).map(n=>Math.min(255,Math.round(n*k))).map(x=>x.toString(16).padStart(2,'0')).join('')
function chunk(id,data){
 const u=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n>>>0);return b}
 const b=Buffer.concat([Buffer.from(id),data]);let crc=-1
 for(const x of b){crc^=x;for(let n=0;n<8;n++)crc=(crc>>>1)^((crc&1)?0xedb88320:0)}
 return Buffer.concat([u(data.length),b,u(~crc)])
}
function png(w,h,sample){
 const data=Buffer.alloc((1+w*4)*h), header=Buffer.alloc(13)
 header.writeUInt32BE(w);header.writeUInt32BE(h,4);header[8]=8;header[9]=6
 for(let y=0,i=0;y<h;y++){i++;for(let x=0;x<w;x++){data.set(sample(x,y),i);i+=4}}
 return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',deflateSync(data)),chunk('IEND',Buffer.alloc(0))])
}
const colors=[],lookup=new Map()
function uv(c){
 if(!lookup.has(c)){let i=colors.length;colors.push([...hex(c),255]);lookup.set(c,[(i%32+.5)/32,(Math.floor(i/32)+.5)/32])}
 return lookup.get(c)
}
const objects=new Map()
let m
function obj(name,mode=0){
 if(!objects.has(name))objects.set(name,{name,mode,p:[],n:[],t:[],i:[]})
 m=objects.get(name)
}
function vert(p,n,c){m.p.push(...p);m.n.push(...n);m.t.push(...(typeof c==='string'?uv(c):c));return m.p.length/3-1}
// Use one swatch per face. Interpolating UVs between independent swatches causes colour bleeding.
function tri(a,b,c,k,l=k,h=k){
 let n=unit(cross(sub(b,a),sub(c,a)))
 let paint=[k,l,h][(m.i.length/3)%3]
 let i=vert(a,n,paint);vert(b,n,paint);vert(c,n,paint);m.i.push(i,i+1,i+2)
}
function quad(a,b,c,d,k,l=k,h=k,j=k){
 if(typeof k==='string' && (k!==l||k!==h||k!==j)){tri(a,b,c,k,l,h);tri(a,c,d,k,h,j);return}
 let n=unit(cross(sub(b,a),sub(d,a))),i=vert(a,n,k);vert(b,n,l);vert(c,n,h);vert(d,n,j);m.i.push(i,i+1,i+2,i,i+2,i+3)
}
function sphere(p,r,col,w=10,h=7){
 if(typeof r==='number')r=[r,r,r]
 let start=m.p.length/3
 for(let j=0;j<=h;j++){
  const b=(j/h-.5)*PI
  for(let k=0;k<w;k++){
   const n=ring(k/w*TAU,cos(b),sin(b)),i=vert(add(p,n.map((v,k)=>v*r[k])),n,col)
   if(j>0){const a=i-w,b=start+(j-1)*w+(k+1)%w;if(j>1)m.i.push(a,b,i);if(j<h)m.i.push(i,b,b+w)}
  }
 }
}
function tube(points,rs,c,w=6){
 let last, prev
 for(let j=0;j<points.length;j++){
  let p=points[j],axis=unit(sub(points[min(j+1,points.length-1)],points[max(0,j-1)]))
  let x=unit(cross(prev||(abs(axis[1])>.95?near:up),axis)),y=unit(cross(axis,x));prev=y
  const idx=m.p.length/3,r=typeof rs==='number'?rs:rs[j]
  for(let k=0;k<w;k++){
   const a=k*TAU/w,n=add(mul(x,cos(a)),mul(y,sin(a)))
   vert(along(p,n,r),n,typeof c==='string'?c:c[j])
   if(j){let t=(k+1)%w; m.i.push(last+k,last+t,idx+k,idx+k,last+t,idx+t)}
  }
  last=idx
 }
}
function box(p,sz,a,c){
 let axes=[rad(a+PI/2),up,rad(a)].map((v,i)=>mul(v,sz[i]/2))
 for(let j=0;j<3;j++)for(const d of [-1,1]){
  let o=along(p,axes[j],d),u=axes[(j+1)%3],v=mul(axes[(j+2)%3],d)
  quad(sub(sub(o,u),v),sub(add(o,u),v),add(add(o,u),v),add(sub(o,u),v),c)
 }
}
function halo(p,r,angle=0){
 let u=rad(angle+PI/2),f=(a,b)=>along(along(p,u,r*a),up,r*b)
 quad(f(-1,-1),f(1,-1),f(1,1),f(-1,1),[0,0],[1,0],[1,1],[0,1])
}
const gold='efac42', butter='ffe4a0', pearl='fff4d9', berry='c51635', red='ef3440', wine='80152b', ice='d9f2ec'
function bow(p,a,s,c=berry,e=red,flat=false){
 let u=rad(a+PI/2),v=flat?rad(a):up,z=flat?up:rad(a)
 let f=(x,y,w)=>along(along(along(p,u,s*x),v,s*y),z,s*w)
 for(let d of [-1,1]){
  let prev
  for(let i=0;i<=16;i++){
   const b=i*PI/8,t=.54-.46*cos(b),y=.24*sin(b)+.25*t,z=.15*sin(b)+.12*t
   let q=[f(d*t,y-.115-.08*t,z),f(d*t,y+.115+.08*t,z+.06)]
   if(prev)quad(prev[0],q[0],q[1],prev[1],i<9?e:c)
   prev=q
  }
  let t=f(d*.47,-.8,.05),q=f(d*.3,-.9,.05),j=f(d*.65,-1.03,.06)
  let x=f(d*.15,0,0),y=f(d*.43,-.53,.13),k=f(d*.09,-.42,.13)
  quad(x,f(d*.29,0,0),y,k,c);quad(k,y,j,t,e);tri(k,t,q,e)
 }
 sphere(f(0,0,.15),[s*.23,s*.2,s*.18],c,10,6)
}
function cane(s){
 const at=t=> t<0?[0,t,0]:[s*(1-cos(t)),s*sin(t),0]
 const r=s*.29
 for(let i=0;i<22;i++){
  let f=t=>i<13?(t/13-1)*s*5:(t-13)*PI/9
  let a=at(f(i)),b=at(f(i+1)),ax=unit(sub(b,a)),v=unit(cross(ax,near))
  for(let j=0;j<10;j++){
   let dir=k=>add(mul(v,cos(k*TAU/10)),mul(near,sin(k*TAU/10)))
   let g=(p,k)=>along(p,dir(k),r*1.035)
   quad(g(a,j),g(a,j+1),g(b,j+2),g(b,j+1),((j-i+30)%10)<4?red:pearl)
  }
 }
 sphere(at(-5*s),r,red);sphere(at(PI),r,pearl)
}
function exportGLB(file){
 if(colors.length>1024)throw Error('palette overflow')
 let json={asset:{version:'2.0',generator:'Noel / procedural forest'},scene:0,scenes:[{nodes:[]}],nodes:[],meshes:[],accessors:[],bufferViews:[],buffers:[],materials:[],images:[],textures:[],samplers:[{magFilter:9728,minFilter:9728,wrapS:33071,wrapT:33071},{magFilter:9729,minFilter:9729,wrapS:33071,wrapT:33071}]}
 let chunks=[],bytes=0
 function put(data){
  const b=Buffer.from(data.buffer,data.byteOffset,data.byteLength),i=json.bufferViews.push({buffer:0,byteOffset:bytes,byteLength:b.length})-1
  let padding=(4-b.length%4)%4;chunks.push(b,Buffer.alloc(padding));bytes+=b.length+padding;return i
 }
 function acc(data,n,type,bounds=false){
  const a={bufferView:put(data),componentType:type,count:data.length/n,type:n===1?'SCALAR':'VEC'+n}
  if(bounds){a.min=[1e5,1e5,1e5];a.max=[-1e5,-1e5,-1e5];for(let i=0;i<data.length;i++){const k=i%3;if(!Number.isFinite(data[i]))throw Error('NaN');a.min[k]=min(data[i],a.min[k]);a.max[k]=max(data[i],a.max[k])}}
  return json.accessors.push(a)-1
 }
 function tex(b){const id=json.images.push({bufferView:put(b),mimeType:'image/png'})-1;json.textures.push({source:id,sampler:id})}
 // Each swatch spans 8x8 texels to tolerate quantization and bilinear filtering.
 tex(png(256,256,(x,y)=>colors[(y>>3)*32+(x>>3)]||[255,255,255,255]))
 tex(png(64,64,(x,y)=>{let r=Math.hypot(x-31.5,y-31.5)/32;return [255,186,78,Math.round(202*pow(max(0,1-r),3))]}))
 for(let [name,albedo,emit,metal,rough] of [['Spruce',.64,.44,0,.82],['Brass',.72,.38,.47,.22],['Light',.35,1,0,.35],['Bloom',.35,.95,0,.95],['Velvet',.72,.29,.08,.6]]){
  let glow=name==='Bloom',index=glow?1:0
  json.materials.push({name,doubleSided:true,alphaMode:glow?'BLEND':'OPAQUE',pbrMetallicRoughness:{baseColorTexture:{index},baseColorFactor:[albedo,albedo,albedo,1],metallicFactor:metal,roughnessFactor:rough},emissiveTexture:{index},emissiveFactor:[emit,emit,emit]})
 }
 let count=0
 for(let {name,mode,p,n,t,i} of objects.values()){
  if(!i.length)continue
  let short=p.length/3<65535,primitive={attributes:{POSITION:acc(Float32Array.from(p),3,5126,true),NORMAL:acc(Float32Array.from(n),3,5126),TEXCOORD_0:acc(Float32Array.from(t),2,5126)},indices:acc(short?Uint16Array.from(i):Uint32Array.from(i),1,short?5123:5125),material:mode}
  count+=i.length/3
  json.scenes[0].nodes.push(json.nodes.push({name,mesh:json.meshes.push({name,primitives:[primitive]})-1})-1)
 }
 json.buffers.push({byteLength:bytes})
 let b=Buffer.from(JSON.stringify(json));b=Buffer.concat([b,Buffer.alloc((4-b.length%4)%4,32)])
 let header=Buffer.alloc(20),tail=Buffer.alloc(8);header.write('glTF');header.writeUInt32LE(2,4);header.writeUInt32LE(28+b.length+bytes,8);header.writeUInt32LE(b.length,12);header.write('JSON',16);tail.writeUInt32LE(bytes);tail.write('BIN',4)
 writeFileSync(out+file+'.glb',Buffer.concat([header,b,tail,...chunks]))
 console.log(file,objects.size,'objects',count,'triangles',bytes,'bytes')
 objects.clear()
}
// The curve starts at the trunk. Snow bends lower branches down, the last 20% turns upward.
const levels=[],tips=[]
for(let k=0;k<17;k++){
 let f=k/16,base=.82+k*.203-.20*pow(f,5), radius=1.405*pow(1-f*.943,.82)
 let branches=16-Math.round(f*9),tipsHere=[]
 levels.push(base);tips.push(tipsHere)
 for(let j=0;j<branches;j++){
  const a=(j+range(-.12,.12))/branches*TAU+k*137.5*PI/180, length=radius*range(.82,1.04)
  const reach=rad(a),perp=rad(a+PI/2), dip=range(.26,.43)*(1-f)+.01, lift=.13+.14*f, sway=range(-.09,.09)
  const branch=t=>along(ring(a,length*t,base-dip*sin(t*1.65)+lift*pow(t,5)),perp,t*t*sway)
  const local=p=>along(p,up,-base)
  const tip=branch(1);tipsHere.push({tip,a,branch})
  obj('Pine'+k)
  tube([0,.26,.5,.77,1].map(t=>local(branch(t))),[.024,.018,.013,.009,.003].map(t=>t*(1-.45*f)),'534332',4)
  let steps=8-Math.round(f*4)
  // Feathered, serrated sprays, with an additional broken layer of snow along the raised spine.
  for(let s=0;s<steps;s++)for(let d of [-1,1]){
   let t=.11+.89*(s+rand()*.42)/steps, start=local(branch(t))
   let dir=rad(a+d*range(.47,1.12)),across=rad(a+d*.78+PI/2)
   let len=(.095+.24*(1-f))*(1.17-.5*t)*range(.76,1.2)
   let height=range(.02,.155)+.04*f, end=along(along(start,dir,len),up,height)
   let mid=along(mix(start,end,.57),up,-.032)
   let cc=pick(['125741','165d49','266e52','135849','227556','1e6755','387c61','207357'])
   const shade=t<.4?'0a342e':'104635', bright=pick(['41845d','529272','397d64','6b9a6c','438c70'])
   let width=(.066+.049*(1-f))*(1.2-.33*t)
   for(let b of [1,-1]){
    let edge=along(mid,across,width*.74*b)
    tri(start,end,edge,shade,bright,cc)
    for(let p=0;p<5;p++){
     const t=p*.164,ctr=mix(start,mid,Math.min(t*2,1))
     let anchor=t<.5?ctr:mix(mid,end,(t-.5)*2)
     const w=width*b*(1-.62*t),r=range(.77,1.16)
     let point=along(along(along(anchor,across,w*r),dir,len*.36+.024),up,range(-.025,.064))
     let root=along(anchor,across,w*.3), other=along(along(anchor,dir,len*.32),across,w*.41)
     tri(anchor,point,other,cc,bright,cc)
     tri(root,along(point,up,.028),along(other,up,.015),shade,bright,cc)
    }
   }
   const dust=t>.43&&rand()<.29
   if(!dust)obj('Frost'+k)
   const r=width*(dust?.40:1.08)
   let start2=along(mix(start,mid,dust?.58:.09),up,.053),e=along(end,up,.059),m2=along(mid,up,.095)
   for(let b of [-1,1]){
    let l=along(along(mid,up,.05),across,r*b)
    let tip2=along(mix(l,e,.62),across,b*r*.23)
    tri(start2,l,m2,ice,'bedcd9','fffced')
    quad(l,tip2,e,m2,'b6d3d4',ice,pearl,'fffef9')
    if(!dust)for(let g=1;g<=3;g++){
     let v=g*.23,p=mix(start2,e,v),sz=r*(1-v*.6)
     tri(along(p,up,.049),along(along(p,across,b*sz*1.28),dir,.081),along(p,dir,.083),'fffdf2',ice,ice)
    }
   }
   obj('Pine'+k)
  }
 }
}
obj('Stem');tube([O,[0,3.8,0],[0,4.23,0]],[.102,.025,.004],'63351f',9)
obj('Skirt',4);sphere([0,.046,0],[1.02,.062,1.02],wine,40,6)
for(let r of [.86,.93,.985])tube(Array.from({length:57},(_,i)=>ring(TAU*i/56,r,.047+.062*sqrt(1-r*r/1.04))),.008,gold,4)
obj('Decor',1)
for(let k=0;k<16;k++){
 let row=tips[k]
 for(let j=0;j<row.length;j++){
  const {tip,a}=row[j]
  if((j+k)%3===2&&k!==0)continue
  let r=range(.041,.088)*(1-k*.021),p=along(along(tip,rad(a),.033),up,-.064-r)
  const c=pick([berry,red,gold,'ca132b','ebc675','ffefcf','558889','42a391','962d45'])
  tube([tip,p],[.004,.004],butter,4)
  tube([along(p,up,r*.82),along(p,up,r*1.19)],[.017,.014],gold,7)
  sphere(p,r,c,12,8)
  sphere(add(p,[-r*.38,r*.55,r*.68]),r*.134,pearl,6,4)
  if(j%3===0)tube(Array.from({length:14},(_,i)=>add(p,ring(i*TAU/13,r*1.01,.01*sin(i*TAU*3/13)))),.004,butter,4)
 }
}
const homes=[]
for(let i=0;i<20;i++){
 let k=[1,3,5,7,9,11,13][i%7],a=i*2.4+.23
 let row=tips[k], chosen=[...row].sort((l,r)=>cos(r.a-a)-cos(l.a-a))[0]
 let p=along(along(chosen.tip,rad(chosen.a),.118),up,-.038)
 obj('Charm'+i,4)
 if(i%2===0)bow(O,0,.141-.003*k)
 else cane(.053-.0011*k)
 homes.push([i,...p,chosen.a*180/PI].map(x=>Number(x.toFixed(5))).join(','))
}
writeFileSync(out+'homes.csv',homes.join('\n'))
obj('Presents',4)
for(let [p,sz,a,c,t] of [
 [[-.5,.247,.62],[.54,.39,.45],-.31,'9f182f',gold],
 [[.4,.29,.51],[.46,.47,.42],.21,'eac592',berry],
 [[.07,.174,.88],[.39,.25,.33],-.14,'167368',butter]]){
 box(p,sz,a,c);box(along(p,up,sz[1]*.44),[sz[0]+.019,.066,sz[2]+.019],a,c)
 box(p,[sz[0]+.027,sz[1]+.008,.067],a,t)
 box(p,[.069,sz[1]+.011,sz[2]+.029],a,t)
 bow(along(p,up,sz[1]*.5+.02),a,sz[0]*.34,t,t===berry?red:butter,true)
}
obj('Star',2)
for(let i=0;i<10;i++){
 let f=j=>[.223*sin(PI*j/5)*(j%2?.47:1),.223*cos(PI*j/5)*(j%2?.47:1),0]
 for(let s of [-1,1])tri(f(i),f(i+1),[0,0,s*.078],i%2?'ffb237':'ffeb99',i%2?'ff9e1a':'ffefb3',pearl)
}
obj('Crown',3)
for(let j=0;j<3;j++)halo(O,.54,j*PI/3)
// Two close turns are joined into each hanging scallop along the boughs.
// Reparameterize by measured arc length so the spacing follows the narrower tree top.
const cable=[],distance=[0],bulbs=[]
for(let j=0;j<=1200;j++){
 const t=j/1200, a=TAU*(8.7*t+.054), f=t*.94
 const base=.79+3.24*f-.20*pow(f,5)
 const h=base-.181*(1-f)+(.079-.037*f)*cos(a*7.0+.8)
 const radius=1.37*pow(1-f*.943,.82)+(.041*sin(5*a)+.018*cos(12*a))*(1-.72*f)
 const p=ring(a,radius,h)
 cable.push(p)
 if(j)distance.push(distance[j-1]+Math.hypot(...sub(p,cable[j-1])))
}
obj('Decor',1);tube(cable,.0033,'997244',3)
for(let i=0,j=1;i<560;i++){
 const s=(i+.5)/560*distance.at(-1)
 while(distance[j]<s)j++
 bulbs.push(mix(cable[j-1],cable[j],(s-distance[j-1])/(distance[j]-distance[j-1])))
}
// Pre-batch the lights by ignition group. 560 perimeter, 1,480 interior, 360 coloured.
for(let i=0;i<2400;i++){
 let k=Math.min(16,Math.floor((1-sqrt(rand()))*17.7)),row=tips[k],b=pick(row)
 let u=i<560?range(.92,1.03):i<2040?range(.36,.99):range(.8,1.035)
 let p=along(along(along(b.branch(u),rad(b.a+PI/2),range(-.125,.125)),up,range(-.075,.141)),rad(b.a),.025)
 if(i<560)p=bulbs[i]
 const c=i>=2040?['ff3124','24d892','3788ff'][Math.floor((b.a%TAU)*3/TAU+k)%3]:pick(['ffd064','fffcd7','fff1b1','ffb83d'])
 let r=range(.008,.017)*(i<560?1.22:1)
 let type=i<560?'Rim':i<2040?'Heart':'Color'
 obj(type,2);sphere(p,r,c,5,3)
 if(i>=2040){obj('Warm',2);sphere(p,r,pearl,5,3);obj('Ice',2);sphere(p,r,i%2?'abebff':'579dff',5,3)}
 if(i<560||u>.8){obj(type+'Aura',3);halo(p,r*4.6,Math.atan2(p[0],p[2]))}
}
exportGLB('evergreen')
for(let j=0;j<4;j++){
 obj('Flurry'+j,2)
 for(let i=0;i<142;i++){
  let p=[range(-2.95,2.95),range(0,2.72),range(-2.85,2.85)]
  sphere(p,range(.004,.012),pick(['c9e6ed',pearl,'fffeff']),4,2)
 }
}
for(let i=0;i<6;i++){
 obj('Wisp'+i,2)
 for(let j=0;j<22;j++){
  let a=range(0,TAU),p=ring(a,range(.017,.12),range(-.065,.065))
  sphere(p,range(.0025,.007),pick([pearl,butter,ice]),5,3)
 }
}
obj('Comet',3);halo(O,.175);halo(O,.175,PI/2)
exportGLB('weather')
