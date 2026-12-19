package studio.evergreen.noel

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.*
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.pico.spatial.ui.design.PicoTheme

class LaunchActivity : SpatialLaunchActivity() {
    companion object {
        var rehearsal=false
        var still=0
    }
    override fun onCreate(savedInstanceState:android.os.Bundle?){
        rehearsal=BuildConfig.DEBUG && intent?.getBooleanExtra("rehearsal",false)==true
        still=if(BuildConfig.DEBUG)intent.getIntExtra("still",0).coerceIn(0,6) else 0
        super.onCreate(savedInstanceState)
    }
}
class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::register)
    }
}
const val ROOM = "winter_room"
fun register(scope: SpatialAppScope) = with(scope) {
    DefaultWindowContainer { PicoTheme { SnowScene(false) } }
    Stage(id = ROOM) { PicoTheme { SnowScene(true) } }
}
