package studio.evergreen.noel

import android.content.Context
import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import kotlin.math.*

typealias V = Vector3
val Y = V(0f,1f,0f)
val Z = V(0f,0f,-1f)
val ORIGIN = V(0f,0f,0f)
fun yaw(deg:Float) = Quat(Y,deg*(PI.toFloat()/180))
fun mix(a:V,b:V,t:Float) = a+(b-a)*t
fun dot(a:V,b:V) = a.x*b.x+a.y*b.y+a.z*b.z
val Entity.tr get() = components[TransformComponent::class.java]!!
fun Entity.size(s:Float) = tr.setScaleVector(V(s,s,s))
fun Entity.show(b:Boolean){ if(selfEnabled!=b) enabled=b }
fun Entity.node(name:String):Entity = requireNotNull(findEntity(name)){"找不到模型节点 "+name}
const val LOG="Noel"

class Charm(val entity:Entity, val pos:V, val rot:Quat) {
    var owner=-1
    var homeAt=-1.0
    var from=ORIGIN
    var fromQ=Quat()
    var offset=Quat()
    fun reset(){
        owner=-1
        homeAt=-1.0
        entity.tr.setPosition(pos).setQuaternion(rot)
    }
    fun release(t:Double){
        if(owner<0)return
        from=entity.tr.position
        fromQ=entity.tr.quaternion
        owner=-1
        homeAt=t
    }
    fun fly(t:Double){
        if(homeAt<0)return
        val k=ease(((t-homeAt)/.42).toFloat())
        entity.tr.setPosition(mix(from,pos,k)).setQuaternion(Quat.slerp(fromQ,rot,k))
        if(k>=1){reset();Log.i(LOG,"Charm returned")}
    }
}

class Forest(ctx:Context, val tree:Entity, val weather:Entity, val room:Boolean){
    private val pine=List(17){tree.node("Pine"+it)}
    private val frost=List(17){tree.node("Frost"+it)}
    private val rim=listOf("Rim","RimAura").map(tree::node)
    private val inner=listOf("Heart","HeartAura").map(tree::node)
    private val colors=listOf("Color","Warm","Ice").map(tree::node)
    private val colorAura=tree.node("ColorAura")
    private val star=listOf(tree.node("Star"),tree.node("Crown"))
    private val trim=listOf("Decor","Presents","Skirt").map(tree::node)
    private val stem=tree.node("Stem")
    private val snow=List(4){weather.node("Flurry"+it)}
    private val spark=List(6){weather.node("Wisp"+it)}
    private val comet=weather.node("Comet")
    val charms=ctx.assets.open("homes.csv").bufferedReader().useLines { lines ->
        lines.filter{it.isNotBlank()}.map { line ->
            val r=line.split(",").map(String::toFloat)
            Charm(tree.node("Charm"+r[0].toInt()), V(r[1],r[2],r[3]),yaw(r[4]))
        }.toList()
    }
    val hit=Entity()
    private var lastMoment:Moment?=null
    private var lastTime=-1f
    private var lastSize=0f
    private var lastAngle=Float.NaN
    private var lastPosition:V?=null
    private var lastGroup=-1
    private var lastTint=-1
    private var lastSpark:Boolean?=null
    private var lastComet:Boolean?=null
    init{
        charms.forEach{it.reset()}
        star.forEach{it.tr.setPosition(V(0f,4.317f,0f))}
        if(!room){
            hit.tr.setPosition(V(0f,2.12f,0f))
            hit.components.set(CollisionComponent(listOf(ShapeResource.createBox(V(2.42f,4.07f,2.42f))),PhysicsMaterialResource()))
            hit.components.set(InteractableComponent())
            tree.addChild(hit)
        }
        Log.i(LOG,"Native GLB hierarchy ready, charms="+charms.size)
    }
    fun reset(){ charms.forEach{it.reset()} }
    fun render(c:Show, sec:Float){
        val m=c.moment
        val t=c.elapsed()
        val roomScale=if(room)c.height/4.54f else c.miniScale
        val spin=if(m==Moment.SPIN || m==Moment.AGAIN) -360f*ease(t/2.8f) else 0f
        val angle=spin+c.angle
        if(angle!=lastAngle){tree.tr.setQuaternion(yaw(angle));lastAngle=angle}
        if(roomScale!=lastSize){tree.size(roomScale);lastSize=roomScale}
        val point=if(room)c.place else V(c.miniX,-.292f+c.miniY,0f)
        if(point!=lastPosition){tree.tr.setPosition(point);lastPosition=point}
        val visible=m!=Moment.SNOW && m!=Moment.CAST
        if(m!=lastMoment)tree.show(visible)
        if(visible && (lastMoment!=m || lastTint!=c.tint || duration(m).isFinite() && lastTime!=t)){
            val forming=m==Moment.GROW
            val cover=when(m){
                Moment.GROW,Moment.WHITE->1f
                Moment.SPIN->1f-between(t,.08f,2.53f)
                else->0f
            }
            val reveal=when(m){
                Moment.GROW,Moment.WHITE->0f
                Moment.SPIN->between(t,.34f,1.91f)
                else->1f
            }
            if(lastMoment!=m || forming || m==Moment.SPIN){
                for(i in pine.indices){
                    val base=.82f+i*.203f-.20f*(i/16f).pow(5)
                    val f=if(forming)((t-i*.154f)/1.086f).unit() else 1f
                    val growth=between(f,0f,.72f)
                    val sag=sin((f-.42f)*10f)*between(f,.42f,.58f)*(1f-between(f,.66f,1f))
                    val y=base*(.86f+.14f*growth)-.089f*sag
                    val wide=max(.003f,growth+.057f*sag)
                    val thick=max(.003f,growth+.17f*sag)
                    if(forming||lastMoment!=m){
                        pine[i].show(f>.01f)
                        pine[i].tr.setPosition(V(0f,y,0f)).setScaleVector(V(wide,thick,wide))
                    }
                    val melt=if(cover==1f)1f else between(cover,i*.023f,.57f+i*.023f)
                    frost[i].show(f>.01f && melt>.015f)
                    if(melt>.015f){
                        frost[i].tr.setPosition(V(0f,y-.047f*(1f-melt),0f))
                          .setScaleVector(V(wide*(.5f+.5f*melt),thick*melt,wide*(.5f+.5f*melt)))
                    }
                }
                stem.tr.setScaleVector(V(1f,if(forming)max(.003f,between(t,0f,3.08f)) else 1f,1f))
                trim.forEach{it.show(reveal>.03f);if(reveal>.03f)it.size(reveal)}
                charms.forEach{it.entity.show(reveal>.04f);if(reveal>.04f)it.entity.size(reveal)}
            }
            val lit=when(m){
                Moment.LIT,Moment.AGAIN->1.7f
                Moment.LIGHT->t
                else->-1f
            }
            val group=when{lit>=1.31f->4;lit>=.92f->3;lit>=.46f->2;lit>=0f->1;else->0}
            if(group!=lastGroup || c.tint!=lastTint){
                rim.forEach{it.show(group>=1)}
                inner.forEach{it.show(group>=2)}
                colors.forEachIndexed{i,e->e.show(group>=3 && i==c.tint)}
                colorAura.show(group>=3 && c.tint!=2)
                lastTint=c.tint
                star.forEach{it.show(group>=4)}
                lastGroup=group
            }
            if(group==4)star.forEach{it.size(max(.01f,between(lit,1.31f,1.7f)))}
        }
        lastMoment=m;lastTime=t
        if(visible)charms.forEach{it.fly(c.now)}
        if(c.snowfall){
            val s=if(room)1f else .074f
            snow.forEachIndexed { i, cloud ->
                val a=sec*(.078f+.014f*i)+i*1.472f
                val h=2.72f-((sec*(.22f+.03f*(i%2))+(i/2)*2.72f+(i%2)*1.07f)%5.44f)
                if(lastSpark==null)cloud.size(s)
                cloud.tr.setPosition(V(.18f*sin(a)*s,h*s+(if(room)0f else -.04f),if(room)-1.68f else 0f))
                    .setQuaternion(yaw(a*16f))
            }
        }
        val live=c.gather>=0 || m==Moment.CAST || (m==Moment.GROW && t<3.52f)
        spark.forEachIndexed { i,w ->
            if(live!=lastSpark)w.show(live)
            if(live){
                val a=sec*3.4f+i*1.0472f
                val f=if(m==Moment.GROW) (t/3.55f).unit() else 0f
                val k=if(m==Moment.CAST) t/.76f else 0f
                val d=if(c.gather>=0) .035f+.49f*(1-between((c.now-c.gatherAt).toFloat(),0f,.79f)) else .055f
                val p=when(m){
                    Moment.CAST->mix(c.origin,c.place,k)+Y*(.06f+k*(1f-k)*2.48f)
                    Moment.GROW->c.place+Y*(c.height*f*.92f)
                    else->c.finger
                }
                val r=if(m==Moment.GROW)(1-f)*.94f*c.height/4.54f else d
                w.tr.setPosition(p+V(cos(a)*r,sin(2f*a)*r*.48f,sin(a)*r)).setQuaternion(yaw(a*118f))
                w.size(if(m==Moment.GROW)1.74f*(1-f)+.08f else .64f)
                if(i==0)comet.tr.setPosition(p)
            }
        }
        lastSpark=live
        val glow=live && m!=Moment.GROW
        if(glow!=lastComet)comet.show(glow)
        lastComet=glow
    }
}
