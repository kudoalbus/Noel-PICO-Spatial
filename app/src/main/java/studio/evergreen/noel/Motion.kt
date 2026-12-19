package studio.evergreen.noel

import kotlin.math.*

enum class Moment(val action: String, val hint: String) {
    SNOW("召唤", "伸出食指聚雪，向前轻推"),
    CAST("飞雪", "雪花正飞向落点"),
    GROW("生长", "等待积雪压弯枝梢"),
    WHITE("旋转", "向左挥手，拂去积雪"),
    SPIN("旋转中", "常青的枝叶露出来了"),
    GREEN("点灯", "向右挥手，点亮星光"),
    LIGHT("点亮中", "从枝头到树顶"),
    LIT("再转一圈", "捏起挂饰，转腕查看 · 双手捏住重来"),
    AGAIN("旋转中", "星光绕树一周")
}

fun Float.unit() = coerceIn(0f, 1f)
fun ease(t: Float) = t.unit().let { it * it * (3f - 2f * it) }
fun lerp(a: Float,b: Float,t: Float) = a + (b-a)*t
fun between(t: Float,from: Float,to: Float) = ease((t-from)/(to-from))
fun duration(m: Moment) = when(m) {
    Moment.CAST -> .76f
    Moment.GROW -> 3.55f
    Moment.SPIN, Moment.AGAIN -> 2.8f
    Moment.LIGHT -> 1.7f
    else -> Float.POSITIVE_INFINITY
}
fun after(m: Moment) = when(m) {
    Moment.CAST -> Moment.GROW
    Moment.GROW -> Moment.WHITE
    Moment.SPIN -> Moment.GREEN
    Moment.LIGHT, Moment.AGAIN -> Moment.LIT
    else -> m
}

// Samples are relative to the viewer's horizontal axes. Distances are metres, time in seconds.
class Stroke {
    private data class Sample(val x:Float,val y:Float,val z:Float,val t:Double)
    private val history = ArrayDeque<Sample>()
    var pointSince = -1.0
    var pinch = false
    var down = false
    var push = false
    var swipe = 0
    var lost = 0.0
    fun clear(){
        history.clear()
        pointSince = -1.0
        pinch = false
        down = false
        push = false
        swipe = 0
    }
    fun update(t:Double,x:Float,y:Float,z:Float,extended:Boolean,aperture:Float,strength:Float){
        if(history.isNotEmpty() && t-history.last().t>.18) clear()
        val before=pinch
        pinch=if(before) aperture<.041f || strength>.59f else aperture<.023f || strength>.88f
        down=pinch && !before
        if(extended && !pinch) {
            if(pointSince<0)pointSince=t
        } else pointSince=-1.0
        history.addLast(Sample(x,y,z,t))
        while(history.size>1 && t-history.first().t>.26) history.removeFirst()
        val start=history.first()
        val dx=x-start.x; val dy=y-start.y; val dz=z-start.z
        val dt=t-start.t
        push=dt>.055 && dz>.083f && dz>abs(dx)*.95f && dz/dt>.36
        swipe=if(!pinch && dt>.06 && abs(dx)>.156f && abs(dx)>abs(dy)*1.35 &&
             abs(dx)>abs(dz)*1.12 && abs(dx)/dt>.74) dx.sign.toInt() else 0
    }
}
