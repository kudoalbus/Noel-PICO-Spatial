package studio.evergreen.noel

import org.junit.Test
import org.junit.Assert.*

class MotionTest{
    @Test fun timing(){
        assertEquals(3.55f,duration(Moment.GROW),0f)
        assertEquals(2.8f,duration(Moment.SPIN),0f)
        assertEquals(1.7f,duration(Moment.LIGHT),0f)
        assertEquals(Moment.WHITE,after(Moment.GROW))
        assertEquals(Moment.GREEN,after(Moment.SPIN))
        assertEquals(Moment.LIT,after(Moment.LIGHT))
    }
    @Test fun tiltAndSwipe(){
        for (dir in listOf(-1,1)){
            val s=Stroke()
            for(i in 0..20)s.update(i*.01,dir*i*.012f,i*.002f,.3f,true,.055f,0f)
            assertEquals(dir,s.swipe); assertFalse(s.push)
        }
        val s=Stroke()
        for(i in 0..20)s.update(i*.01,i*.001f,i*.014f,.3f,false,.05f,0f)
        assertEquals(0,s.swipe);assertFalse(s.push)
    }
    @Test fun pushAndTrackingLoss(){
        val s=Stroke()
        for(i in 0..30)s.update(i*.01,0f,0f,.28f+i*.006f,true,.06f,0f)
        assertTrue(s.push);assertTrue(s.pointSince==0.0)
        s.update(1.0,0f,0f,.65f,false,.06f,0f)
        assertFalse(s.push);assertEquals(0,s.swipe);assertEquals(-1.0,s.pointSince,0.0)
    }
    @Test fun pinchHasHysteresis(){
        val s=Stroke()
        fun step(t:Double,d:Float,a:Float=0f)=s.update(t,0f,0f,.25f,false,d,a)
        step(.01,.021f); assertTrue(s.down);assertTrue(s.pinch)
        step(.02,.03f); assertFalse(s.down);assertTrue(s.pinch)
        step(.03,.052f);assertFalse(s.pinch)
        step(.04,.052f,.94f);assertTrue(s.pinch)
    }
}
