package studio.evergreen.noel

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.*
import com.pico.spatial.core.math.*
import com.pico.spatial.sense.base.SemanticLabelType
import com.pico.spatial.sense.plane.PlaneTrackingManager
import com.pico.spatial.sense.world.*
import com.pico.spatial.tracking.hand.*
import com.pico.spatial.tracking.hand.HandJoint.Index.*
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import java.util.UUID
import kotlin.math.*
import kotlinx.coroutines.*

const val HAND = "com.picovr.permission.HAND_TRACKING"
const val SPACE = "com.picovr.permission.SPATIAL_DATA"
fun seconds()=SystemClock.elapsedRealtimeNanos()/1e9
tailrec fun Context.host():Activity? = when(this){
    is Activity->this
    is ContextWrapper->baseContext.host()
    else->null
}

class Show(val ctx:Context,val room:Boolean,val scope:CoroutineScope) {
    private val prefs=ctx.getSharedPreferences("spruce",0)
    var moment by mutableStateOf(if(room)Moment.SNOW else Moment.LIT)
    var snowfall by mutableStateOf(prefs.getBoolean("snow",true))
    var height by mutableFloatStateOf(prefs.getFloat("height",4.54f))
    var tint by mutableIntStateOf(prefs.getInt("tint",0))
    fun recolor(){
        tint=(tint+1)%3
        prefs.edit().putInt("tint",tint).apply()
        if(moment==Moment.GREEN)next()
    }
    fun syncPrefs(){
        tint=prefs.getInt("tint",0)
        val falling=prefs.getBoolean("snow",true)
        if(falling!=snowfall)toggle()
    }
    var error by mutableStateOf("")
    var note by mutableStateOf("")
    private var noteEnd=0.0
    var ready by mutableStateOf(false)
    var settings by mutableStateOf(false)
    var hasHands by mutableStateOf(allowed(HAND))
    var saved by mutableStateOf(prefs.contains("uuid"))
    var gather by mutableIntStateOf(-1)
    var forest:Forest?=null
    var panel:com.pico.spatial.core.ecs.Entity?=null
    var demoDone by mutableStateOf(false)
    private var demoStart=0.0
    private var litTest=false
    var now=seconds()
    private var lastWall=now
    private val start=now
    private var since=now
    var gatherAt=now
    var origin=V(0f,1.27f,-.5f)
    var finger=origin
    var place=V(0f,0f,-3.35f)
    var miniX=0f
    var miniY=0f
    var miniScale=.15f
    var angle=0f
    private var floor=0f
    var head=V(0f,1.6f,0f)
    private var forward=Z
    private var right=V(1f,0f,0f)
    private var view=Z
    private var frozen=false
    private val strokes=List(2){Stroke()}
    private var doubleSince=-1.0
    private var doubleLatch=false
    private var lastGesture=now
    private var hmd:HMDTrackingProvider?=null
    private var tracking:HandTrackingProvider?=null
    private var nextCheck=0.0
    private var planes=false
    private var spatialGranted=false
    private var stopped=false
    private var trackingReported=false
    private var requested=false
    var grabbed by mutableStateOf(false)
    var status by mutableStateOf("")
    private var busy=false

    fun say(text:String,seconds:Double=2.8){
        note=text
        noteEnd=now+seconds
        Log.i(LOG,text)
    }
    private fun allowed(key:String)=ctx.checkSelfPermission(key)==PackageManager.PERMISSION_GRANTED
    fun ask(key:String){
        val host=ctx.host()?:return say("请在头显设置中允许权限")
        if(!allowed(key))runCatching{host.requestPermissions(arrayOf(key),if(key==HAND)241 else 242)}
            .onFailure{say("请在系统设置中允许权限")}
    }
    private fun scan(){
        if(!room||stopped)return
        hasHands=allowed(HAND)
        if(hmd==null)runCatching{
            hmd=HMDTrackingProvider().also{Log.i(LOG,"HMD "+it.start())}
        }.onFailure{Log.w(LOG,"HMD unavailable",it)}
        if(LaunchActivity.still!=0)return
        if(hasHands && tracking==null){
            runCatching{
                tracking=HandTrackingProvider().also{Log.i(LOG,"hand tracking "+it.start())}
            }.onFailure{Log.w(LOG,"Cannot start hand provider",it)}
        }
        if(!hasHands && tracking!=null){
            runCatching{tracking?.stop()};tracking=null
        }
        if(!hasHands && !requested && now-start>1.0 && ready && !LaunchActivity.rehearsal){
            requested=true
            ask(HAND)
        }
        if(allowed(SPACE) && !spatialGranted){
            spatialGranted=true
            scope.launch{detectFloor();if(saved && moment==Moment.SNOW)loadPlace()}
        }
        status=if(!hasHands)"未授权" else if(trackingReported)"已就绪" else "等待双手"
    }
    suspend fun detectFloor(){
        if(!allowed(SPACE))return
        try{
            PlaneTrackingManager.start()
            planes=true
            delay(700)
            val snapshot=withTimeoutOrNull(4000){PlaneTrackingManager.loadAllAnchors()}
            val y=snapshot?.firstOrNull{it.semantics==SemanticLabelType.FLOOR}?.transform?.position?.y
            if(y!=null && abs(y)<.65f){
                floor=y
                if(!frozen && moment==Moment.SNOW)place=V(place.x,floor,place.z)
                say("已对齐房间地面")
            }else say("使用头显标定的地面高度")
        }catch(e:CancellationException){throw e}
        catch(e:Exception){Log.w(LOG,"Plane detection",e);say("使用头显标定的地面高度")}
        finally{if(planes){runCatching{PlaneTrackingManager.stop()};planes=false}}
    }
    fun position(){
        // Place on the floor along the horizontal projection of the user's viewing direction.
        val p=head+forward*3.35f
        place=V(p.x,floor,p.z)
    }
    fun restoreFront(){
        frozen=false
        position()
        say("已放到面前 3.35 米")
    }
    fun loadPlace(){
        if(!allowed(SPACE))return ask(SPACE)
        if(busy)return
        val id=prefs.getString("uuid",null)?:return say("还没有保存的位置")
        busy=true
        scope.launch{
            try{
                val ans=withTimeoutOrNull(4500){WorldTrackingManager.loadAnchor(arrayOf(UUID.fromString(id)))}
                val p=(ans as? WorldTrackingResult.Success)?.data?.firstOrNull()?.transform?.position
                if(p!=null && p.isFinite() && (p-head).length()<12f){
                    place=p;frozen=true;say("已找到上次的树位")
                }else say("未定位到原房间，可重新放置")
            }catch(e:CancellationException){throw e}
            catch(e:Exception){say("未能读取树位")}
            finally{busy=false}
        }
    }
    fun savePlace(){
        if(!allowed(SPACE)){say("允许空间数据后，再点保存树位");return ask(SPACE)}
        if(busy)return
        val p=place
        busy=true
        scope.launch{
            try{
                val old=prefs.getString("uuid",null)
                val ans=withTimeoutOrNull(5000){WorldTrackingManager.createAnchor(p,EulerAngles(0f,0f,0f),"Noel")}
                val anchor=(ans as? WorldTrackingResult.Success)?.data
                if(anchor==null){say("保存失败，请确认房间已扫描");return@launch}
                prefs.edit().putString("uuid",anchor.anchorUUID.toString()).apply()
                frozen=true;saved=true;say("树位已保存")
                if(old!=null && old!=anchor.anchorUUID.toString())withTimeoutOrNull(3000){WorldTrackingManager.removeAnchor(UUID.fromString(old))}
            }catch(e:CancellationException){throw e}
            catch(e:Exception){Log.w(LOG,"Anchor",e);say("保存失败，请确认空间权限")}
            finally{busy=false}
        }
    }
    fun close(){
        stopped=true
        runCatching{tracking?.stop()}
        runCatching{hmd?.stop()}
        if(planes){runCatching{PlaneTrackingManager.stop()};planes=false}
        forest=null
    }
    fun resize(){
        height=when{height>3.3f->1.8f;height<2f->2.4f;else->4.54f}
        prefs.edit().putFloat("height",height).apply()
        if(!room)miniScale=when(height){1.8f->.109f;2.4f->.132f;else->.15f}
    }
    fun toggle(){
        snowfall=!snowfall
        forest?.weather?.let{ w->repeat(4){w.node("Flurry"+it).show(snowfall)} }
        prefs.edit().putBoolean("snow",snowfall).apply()
    }
    fun elapsed()=max(0f,(now-since).toFloat())
    fun change(next:Moment){
        moment=next;since=now;lastGesture=now;gather=-1
        Log.i(LOG,"mode="+(if(room)"stage" else "shared")+" phase="+next)
    }
    fun reset(){
        forest?.reset();grabbed=false
        if(!snowfall)toggle()
        change(Moment.SNOW)
    }
    fun preview(){
        if(moment==Moment.SNOW && !frozen)position()
        forest?.reset();grabbed=false;change(Moment.LIT)
    }
    fun next(){
        when(moment){
            Moment.SNOW->{
                if(!frozen)position()
                origin=if(gather>=0)finger else head+forward*.48f-Y*.23f
                change(Moment.CAST)
            }
            Moment.WHITE->change(Moment.SPIN)
            Moment.GREEN->change(Moment.LIGHT)
            Moment.LIT->if(!grabbed)change(Moment.AGAIN)
            else->Unit
        }
    }
    fun tick(){
        // Suspend the animation clock while the visor sleeps. Never turn a tracking gap into a fling.
        val wall=seconds()
        if(wall-lastWall>.16){
            strokes.forEach{it.clear()}
            doubleSince=-1.0
            gather=-1
            forest?.charms?.forEach{it.release(now)}
        }
        now+=(wall-lastWall).coerceIn(0.0,.065)
        lastWall=wall
        if(note.isNotEmpty()&&now>noteEnd)note=""
        if(room && now>=nextCheck){scan();nextCheck=now+.7}
        val f=forest?:return
        if(LaunchActivity.still==0 && duration(moment)<=elapsed())change(after(moment))
        if(room){
            hmd?.latestData?.hmdPose?.let{ pose->
                if(pose.position.isFinite() && pose.position.y>.25f)head=pose.position
                val v=pose.rotation.rotateVector(Z)
                if(v.isFinite() && v.length()>.5f){
                    view=v.normalize()
                    if(hypot(v.x,v.z)>.15f){
                        forward=V(v.x,0f,v.z).normalize()
                        right=V(-forward.z,0f,forward.x)
                    }
                }
            }
            if(LaunchActivity.still!=0){
                stillFrame(f,LaunchActivity.still)
                return
            }
            if(LaunchActivity.rehearsal)simulate(f)
            else if(!settings && hasHands)tracking?.latestData?.let{hands(it,f)}
        }
        f.render(this,(now-start).toFloat())
    }

    // Frame the existing animation in an opaque Stage for privacy-safe screenshots.
    // No camera image, external models or mocked UI are used.
    private var framed=false
    private fun stillFrame(f:Forest,index:Int){
        val q=hmd?.latestData?.hmdPose?.rotation ?: return
        if(!q.isFinite() || q.length()<.9f)return
        val axis=q.rotateVector(V(1f,0f,0f))
        val up=q.rotateVector(Y)
        if(!framed){
            change(when(index){1->Moment.GROW;2->Moment.SPIN;else->Moment.LIT})
            Log.i(LOG,"Still scene "+index+" initialized")
            panel?.show(index==6)
            framed=true
        }
        val close=index in 4..5
        height=if(close)3.5f else 2.4f
        val distance=if(close)3.30f else if(index==6)3.65f else 2.93f
        place=head+view*distance+axis*(if(close)2.02f else if(index==6)1.68f else 1.42f)-Y*(height*.5f)+up*.07f
        angle=when(index){1->-12f;2->37f;3->-29f;4->18f;5->-50f;else->6f}
        since=now-when(index){1->3.08;2->1.77;else->4.5}
        f.render(this,1.82f+index*.42f)
        if(close){
            val bow=index==4
            val ornament=f.charms[if(bow)0 else 1].entity
            val pt=head+view*.499f+axis*(if(bow).110f else .121f)+up*(if(bow).005f else .060f)
            ornament.tr.setPosition(f.tree.convertPositionFrom(pt,null))
                .setQuaternion(f.tree.convertRotationFrom(q*Quat(V(0f,0f,1f),if(bow).22f else -.36f)*yaw(-12f),null))
        }
    }
    private fun hands(data:HandTrackingData,f:Forest){
        val pose=arrayOf(data.left,data.right)
        val pinch=arrayOf(data.leftPinch,data.rightPinch)
        val aim=arrayOf(data.leftAim,data.rightAim)
        var pointed=false
        for(i in 0..1){
            val s=strokes[i]
            val hand=pose[i]
            val held=f.charms.firstOrNull{it.owner==i}
            if(hand==null || hand.handJoints.size<26){
                if(now-s.lost>.16){s.clear();held?.release(now)}
                continue
            }
            trackingReported=true
            s.lost=now
            val wrist=hand[WRIST].position
            val tip=hand[INDEX_TIP].position
            val thumb=hand[THUMB_TIP].position
            val palm=hand[PALM].position
            if(!tip.isFinite() || !wrist.isFinite() || !palm.isFinite() || !thumb.isFinite())continue
            val d=palm-head
            val extended=(tip-wrist).length()>(hand[INDEX_PROXIMAL].position-wrist).length()+.046f &&
                (tip-hand[INDEX_PROXIMAL].position).length()>.057f
            val pin=pinch[i]?.takeIf{it.isReady}
            s.update(now,dot(d,right),d.y,dot(d,forward),extended,(thumb-tip).length(),pin?.pinchValue?:0f)
            if(moment==Moment.SNOW && (gather<0 || i==gather)){
                if(s.pointSince>=0 && now-s.pointSince>.12){
                    if(gather<0){gather=i;gatherAt=now}
                    finger=tip
                    pointed=true
                }
                if(gather==i && now-gatherAt>.14 && s.push && now-lastGesture>.5)next()
            }
            if(s.swipe!=0 && !grabbed && now-lastGesture>.42){
                if(s.swipe<0 && (moment==Moment.WHITE||moment==Moment.LIT))next()
                if(s.swipe>0 && moment==Moment.GREEN)next()
            }
            val center=pin?.pinchPose?.position?.takeIf{it.isFinite()}?:mix(tip,thumb,.5f)
            val q=hand[WRIST].rotation
            if(!q.isFinite()||q.length()<.1f)continue
            if(held!=null){
                if(!s.pinch)held.release(now)
                else{
                    val local=f.tree.convertPositionFrom(center,null)
                    val rot=f.tree.convertRotationFrom(q,null)*held.offset
                    val tf=held.entity.tr
                    tf.setPosition(mix(tf.position,local,.38f)).setQuaternion(Quat.slerp(tf.quaternion,rot,.44f))
                }
            }else if(s.down && now-lastGesture>.32 && (moment==Moment.LIT || moment==Moment.GREEN)){
                val ray=aim[i]?.takeIf{it.isReady}?.aimPose
                val start=ray?.position?:head
                val dir=ray?.rotation?.rotateVector(Z)?:view
                var best=Float.MAX_VALUE
                var near:Charm?=null
                for(ch in f.charms){
                    if(ch.owner>=0)continue
                    val p=f.tree.convertPositionTo(ch.pos,null)
                    val dist=(p-center).length()
                    val rel=p-start
                    val z=dot(rel,dir)
                    val miss=(rel-dir*z).length()
                    val gaze=(p-head)
                    val missGaze=(gaze-view*dot(gaze,view)).length()
                    val score=when{
                        dist<.19f->dist
                        z>0f && miss<.08f+.057f*z->.3f+miss+z*.038f
                        dot(gaze,view)>0f && missGaze<.24f->.8f+missGaze+gaze.length()*.027f
                        else->continue
                    }
                    if(score<best){near=ch;best=score}
                }
                near?.apply{
                    owner=i;homeAt=-1.0
                    offset=f.tree.convertRotationFrom(q,null).normalize().conjugate()*entity.tr.quaternion
                    Log.i(LOG,"Grabbed a charm")
                }
            }
        }
        if(!pointed && gather>=0 && (now-strokes[gather].lost>.16||strokes[gather].pointSince<0))gather=-1
        val both=strokes.all{it.pinch}
        if(both){
            if(doubleSince<0)doubleSince=now
            if(!doubleLatch && now-doubleSince>.55){
                doubleLatch=true;reset();say("重新降雪")
            }
        }else{doubleSince=-1.0;doubleLatch=false}
        grabbed=f.charms.any{it.owner>=0}
    }

    // Debug-only deterministic samples pass through exactly the same gesture recogniser.
    private fun simulate(f:Forest){
        if(!BuildConfig.DEBUG || demoDone)return
        if(demoStart==0.0)demoStart=now
        val time=elapsed()
        val at=moment
        if(at==Moment.SNOW && litTest){
            Log.i(LOG,"Rehearsal: double-pinch completed")
            demoDone=true
            return
        }
        val neutral=head+forward*.39f-Y*.27f
        val push=between((now-demoStart).toFloat(),1.34f,1.56f)
        val dx=when(at){
            Moment.WHITE->-.31f
            Moment.GREEN->.31f
            else->0f
        }*between(time,.65f,.87f)
        val grab=at==Moment.LIT && time in .62f..1.61f
        val reset=at==Moment.LIT && time>2.39f
        if(at==Moment.LIT)litTest=true
        val center=if(grab)mix(f.tree.convertPositionTo(f.charms.first().pos,null),neutral,between(time,.69f,1.07f))
          else neutral+right*dx+forward*(if(at==Moment.SNOW)push*.17f else 0f)
        fun sample(p:V,pinch:Boolean):HandPose {
            val q=yaw(if(grab)between(time,.78f,1.51f)*152f else 0f)
            return HandPose(HandJoint.Index.values().map{index->
                val pos=when(index){
                    WRIST->p-forward*.132f
                    INDEX_PROXIMAL->p-forward*.072f
                    INDEX_TIP->p
                    THUMB_TIP->p+right*(if(pinch).008f else .071f)
                    else->p-forward*.045f
                }
                HandJoint(pos,q,index)
            })
        }
        hands(HandTrackingData(if(reset)sample(neutral-right*.18f,true) else null,
            sample(center,grab||reset),SystemClock.elapsedRealtimeNanos()),f)
    }
}
