package studio.evergreen.noel

import android.util.Log
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.*
import com.pico.spatial.ui.platform.containers.*
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.*

private val pearl=Color(0xFFFFF6E0)
private val honey=Color(0xFFF8CD85)
private val mist=Color(0xFFB8DCCF)
private val deep=Color(0xFF082925)
private var inRoom by mutableStateOf(false)
private val tints=listOf("缤纷","暖金","冰蓝")

@Composable private fun Pill(title:String, primary:Boolean=false, onClick:()->Unit){
    Box(Modifier.height(69.dp).clip(RoundedCornerShape(38.dp))
        .background(if(primary) honey else Color(0xFF234A44))
        .clickable(onClick=onClick).padding(horizontal=25.dp),
        contentAlignment=Alignment.Center){
        Text(title,color=if(primary)deep else pearl,fontSize=26.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}

@Composable private fun Pavilion(c:Show, switch:()->Unit){
    val title=when{
        c.error.isNotEmpty()->"场景加载失败"
        !c.ready->"正在布置松枝…"
        !c.room->"雪夜奇树"
        c.settings->"树与房间"
        c.grabbed->"转动手腕，松开归位"
        c.gather>=0->"向前轻推"
        else->c.moment.hint
    }
    val sub=when{
        c.error.isNotEmpty()->c.error
        c.note.isNotEmpty()->c.note
        !c.room->"NOËL    /    捏住拖动 · 双手缩放"
        c.settings->"手部追踪"+c.status+"    ·    保存树位需要空间权限"
        !c.hasHands->"允许手部追踪，或用下方按钮体验"
        else->"NOËL    /    "+c.status+"    ·    "+c.height+" m"
    }
    val cut=RoundedCornerShape(46.dp)
    Column(Modifier.width(if(c.room)958.dp else 866.dp)
        .clip(cut).background(Brush.horizontalGradient(listOf(Color(0xF508272D),Color(0xF3103934))))
        .border(1.5.dp,Color(0x8899B79E),cut).padding(horizontal=28.dp,vertical=21.dp),
        verticalArrangement=Arrangement.spacedBy(15.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("✦",fontSize=47.sp,color=honey)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)){
                Text(title,color=pearl,fontSize=32.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                Text(sub,color=mist,fontSize=22.sp,maxLines=1)
            }
            if(c.room)Pill(if(c.settings)"返回" else "设置"){
                c.settings=!c.settings
                c.forest?.charms?.forEach{it.release(c.now)}
                c.grabbed=false
            }
            else Pill("转一圈"){if(c.moment==Moment.LIT)c.next() else c.angle+=45f}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)){
            if(!c.room){
                Pill("进入房间",true,switch)
                Pill(if(c.snowfall)"停雪" else "下雪"){c.toggle()}
                Pill(if(c.moment==Moment.LIT)"熄灯" else "点灯"){
                    if(c.moment==Moment.LIT)c.change(Moment.GREEN) else c.preview()
                }
                Pill(tints[c.tint]){c.recolor()}
                Pill("归位"){c.miniX=0f;c.miniY=0f;c.miniScale=.15f;c.angle=0f}
            }else if(c.settings){
                Pill(c.height.toString()+" 米",true){c.resize()}
                Pill("放到面前"){c.restoreFront()}
                Pill("存树位"){c.savePlace()}
                if(c.saved)Pill("读树位"){c.loadPlace()}
                Pill(tints[c.tint]){c.recolor()}
                if(!c.hasHands)Pill("手势授权"){c.ask(HAND)}
                else Pill(if(c.snowfall)"停雪" else "下雪"){c.toggle()}
            }else{
                Pill(c.moment.action,true){if(c.ready)c.next()}
                Pill("全亮预览"){c.preview()}
                Pill("重来"){c.reset()}
                if(!c.hasHands)Pill("手势授权"){c.ask(HAND)}
                Pill("回到桌面",onClick=switch)
            }
        }
    }
}

@Composable fun SnowScene(room:Boolean){
    val context=LocalContext.current
    val nav=LocalSpatialNavigator.current
    val scope=rememberCoroutineScope()
    val c=remember(room){Show(context,room,scope)}
    val owner=LocalLifecycleOwner.current
    var active by remember{mutableStateOf(true)}
    var closing by remember{mutableStateOf(false)}
    val parked=!room && inRoom
    val switch:()->Unit={
        scope.launch{
            try{
                if(room){
                    if(closing)return@launch
                    closing=true
                    // Let Android remove the attachment surface before destroying the Stage host.
                    withFrameNanos{}
                    withFrameNanos{}
                    delay(190)
                    nav.closeStage()
                }
                else {
                    if(!c.ready || inRoom)return@launch
                    val style=if(LaunchActivity.still!=0)StageStyle.Full else StageStyle.Mixed
                    val result=nav.openStage(ROOM,style,upperLimbRenderMode=UpperLimbRenderMode.Visible)
                    Log.i(LOG,"openStage: "+result)
                    if(result!=OpenStageResult.Allowed)c.say("暂时无法进入，请再次点击")
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){closing=false;Log.e(LOG,"Switch",e);c.say("模式切换未完成")}
        };Unit
    }
    DisposableEffect(c,owner){
        if(room)inRoom=true
        val observer=LifecycleEventObserver { _,event->
            when(event){
                Lifecycle.Event.ON_START->active=true
                Lifecycle.Event.ON_STOP->active=false
                else->Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose{
            owner.lifecycle.removeObserver(observer)
            c.close()
            if(room)inRoom=false
            Log.i(LOG,"disposed room="+room)
        }
    }
    LaunchedEffect(c,active,c.ready,parked,closing){
        if(!active || !c.ready || closing)return@LaunchedEffect
        if(!room){
            c.panel?.show(!parked)
            c.forest?.tree?.show(!parked)
            c.forest?.weather?.show(!parked)
            if(parked)return@LaunchedEffect
            c.syncPrefs()
        }
        var frame=0L
        var frames=0
        var began=seconds()
        while(isActive){
            val nanos=withFrameNanos{it}
            if(!room && nanos-frame<30_000_000L)continue
            frame=nanos
            try{
                c.tick()
                if(++frames%240==0){
                    val end=seconds()
                    Log.i(LOG,"room="+room+" phase="+c.moment+" updates/s="+(240/(end-began)).toInt())
                    began=end
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){Log.e(LOG,"Frame",e);c.error="动画暂停，请重新打开";break}
        }
    }
    LaunchedEffect(c,c.ready){
        if(LaunchActivity.still!=0 && c.ready){
            if(!room){delay(350);switch()}
            return@LaunchedEffect
        }
        if(!LaunchActivity.rehearsal||!c.ready)return@LaunchedEffect
        if(!room){
            delay(2400);switch()
        }else{
            val ok=withTimeoutOrNull(26500){snapshotFlow{c.demoDone}.first{it}}
            Log.i(LOG,"Rehearsal complete="+ok+" last="+c.moment)
            c.preview()
            delay(1100);LaunchActivity.rehearsal=false;switch()
        }
    }
    if(closing)return
    SpatialView(
        modifier=if(room)Modifier else Modifier.pointerInput(c){
            detectSpatialTransformGesture(context,TargetEntity.any()){event->
                val d=event.dragAmount
                val r=event.rotation
                c.angle+=r.degree*r.axis.y
                val zoom=event.scaleValue
                if(zoom.isFinite() && zoom in .45f..2.1f)c.miniScale=(c.miniScale*zoom).coerceIn(.077f,.157f)
                val x=.74f/max(1,size.width)
                c.miniX=(c.miniX+d.x*x).coerceIn(-.094f,.094f)
                c.miniY=(c.miniY-d.y*x).coerceIn(-.012f,min(.16f,.745f-c.miniScale*4.54f))
            }
        },
        attachments={AttachmentPanel(id="control"){Pavilion(c,switch)}},
        initial={content,panels->
            try{
                val panel=panels.entity("control")
                c.panel=panel
                if(panel!=null){
                    panel.tr.setPosition(if(room)V(0f,1.01f,-1.38f) else V(0f,-.371f,.15f))
                    if(room)panel.tr.setEulerAngles(EulerAngles(-19f,0f,0f))
                    content.addEntity(panel)
                }
                Log.i(LOG,"initial room="+room+" panel="+(panel!=null))
                val tree=Entity.loadSuspend("asset://evergreen.glb")
                val weather=Entity.loadSuspend("asset://weather.glb")
                if(room && LaunchActivity.still!=0){
                    // The opaque capture Stage receives no ambient light from the real room.
                    val sun=Entity()
                    sun.components.set(com.pico.spatial.core.ecs.DirectionalLightComponent(
                        com.pico.spatial.core.math.Color4(1f,.92f,.82f,1f),920f))
                    sun.tr.setEulerAngles(EulerAngles(-28f,-20f,0f))
                    content.addEntity(sun)
                }
                content.addEntity(tree);content.addEntity(weather)
                val f=Forest(context,tree,weather,room)
                c.forest=f
                if(!c.snowfall)repeat(4){weather.node("Flurry"+it).show(false)}
                f.render(c,0f)
                c.ready=true
                Log.i(LOG,"ready room="+room+" stage="+c.moment+" permissions="+c.hasHands)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                Log.e(LOG,"Scene failed",e)
                c.error=e.message?.take(40)?:"请退出重试"
            }
        }
    )
}
