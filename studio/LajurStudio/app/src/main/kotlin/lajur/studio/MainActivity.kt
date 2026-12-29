package lajur.studio

import android.os.Bundle
import id.lajur.mobile.StudioAdapter
import id.lajur.mobile.WithLajurStudio
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*

class MainActivity : ComponentActivity() {
    // A hint scoped to this window. Android still decides according to battery and display policy.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val display = window.decorView.display ?: return
        val current = display.mode
        val target = display.supportedModes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight &&
                it.refreshRate in 119f..121f
        }.maxByOrNull { it.refreshRate } ?: return
        val params = window.attributes
        if (params.preferredRefreshRate != target.refreshRate) {
            params.preferredRefreshRate = target.refreshRate
            window.attributes = params
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(0), navigationBarStyle=androidx.activity.SystemBarStyle.dark(0))
        setContent {
            val state = remember { DashboardState() }
            val face = remember { FontFamily(
                Font(R.font.jakarta400,FontWeight.Normal),
                Font(R.font.jakarta500,FontWeight.Medium),
                Font(R.font.jakarta600,FontWeight.SemiBold),
                Font(R.font.jakarta700,FontWeight.Bold)
            ) }
            val reduced=Settings.Global.getFloat(contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f
            BackHandler(state.panel!=null || state.tab!=Destination.Home) { state.back() }
            val adapter=remember{StudioAdapter(allowBackdrop=true)}
            WithLajurStudio(adapter,StudioTheme(),reduced,state.motionStyle){
                Box(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                    StudioDashboard(state,face,painterResource(R.drawable.kiri),painterResource(R.drawable.doodle),painterResource(R.drawable.travel),reduced,
                        sampleCards(listOf(
                            painterResource(R.drawable.paspor_blue),
                            painterResource(R.drawable.paspor_gold),
                            painterResource(R.drawable.paspor_platinum),
                            painterResource(R.drawable.mandiri_1),
                            painterResource(R.drawable.mandiri_2),
                            painterResource(R.drawable.mandiri_3),
                            painterResource(R.drawable.mandiri_4),
                            painterResource(R.drawable.mandiri_5),
                            painterResource(R.drawable.mandiri_6)
                        )), blurAvailable=adapter.allowBackdrop && android.os.Build.VERSION.SDK_INT>=31)
                }
            }
        }
    }
}
