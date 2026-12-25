package com.lenshub.glasses

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lenshub.glasses.ui.LensHubViewModel
import com.lenshub.glasses.ui.screens.AiAssistantScreen
import com.lenshub.glasses.ui.screens.AlbumScreen
import com.lenshub.glasses.ui.screens.GlassesHomeScreen
import com.lenshub.glasses.ui.screens.HubPttScreen
import com.lenshub.glasses.ui.screens.SettingsScreen
import com.lenshub.glasses.ui.theme.LensHubTheme
import com.lenshub.glasses.ui.theme.LocalApplePalette
import com.lenshub.glasses.widget.LensHubWidgetProvider

class MainActivity : ComponentActivity() {

    private val vm: LensHubViewModel by viewModels()
    private var volumePttActive = false
    private var selectedTab by mutableIntStateOf(0)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.restartHub()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRuntimePermissions()
        handleWidgetIntent(intent)

        setContent {
            val settings by vm.settings.collectAsState()
            LensHubTheme(darkTheme = settings.darkAppearance) {
                val p = LocalApplePalette.current
                val banner by vm.statusBanner.collectAsState()

                Scaffold(
                    containerColor = p.canvas,
                    bottomBar = {
                        Surface(
                            color = p.tabBarBg,
                            border = BorderStroke(0.5.dp, p.separator)
                        ) {
                            NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
                                val tabs = listOf(
                                    "Hub" to Icons.Default.Headphones,
                                    "Glasses" to Icons.Default.Home,
                                    "AI" to Icons.Default.AutoAwesome,
                                    "Library" to Icons.Default.PhotoLibrary,
                                    "Settings" to Icons.Default.Tune
                                )
                                tabs.forEachIndexed { idx, (label, icon) ->
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label, fontSize = 11.sp, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = p.blue,
                                            selectedTextColor = p.blue,
                                            indicatorColor = p.blue.copy(alpha = 0.12f),
                                            unselectedIconColor = p.tertiaryLabel,
                                            unselectedTextColor = p.tertiaryLabel
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .background(p.canvas)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (selectedTab) {
                                    0 -> HubPttScreen(vm)
                                    1 -> GlassesHomeScreen(
                                        vm = vm,
                                        onNavigateToAi = { selectedTab = 2 },
                                        onNavigateToAlbum = { selectedTab = 3 }
                                    )
                                    2 -> AiAssistantScreen(vm)
                                    3 -> AlbumScreen(vm)
                                    4 -> SettingsScreen(vm)
                                }
                            }
                        }

                        // Dynamic Island-inspired Floating Toast Pill
                        AnimatedVisibility(
                            visible = banner != null,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp, start = 20.dp, end = 20.dp)
                        ) {
                            Surface(
                                color = Color(0xFF1D1D1F),
                                shape = RoundedCornerShape(999.dp),
                                shadowElevation = 8.dp
                            ) {
                                Text(
                                    text = banner ?: "",
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        when (intent?.getStringExtra(LensHubWidgetProvider.EXTRA_WIDGET_ACTION)) {
            LensHubWidgetProvider.ACTION_OPEN_PTT -> selectedTab = 0
            LensHubWidgetProvider.ACTION_OPEN_ALBUM -> selectedTab = 3
            LensHubWidgetProvider.ACTION_TAKE_PHOTO -> {
                selectedTab = 3
                vm.takePhoto()
            }
            LensHubWidgetProvider.ACTION_RECORD_AUDIO -> {
                selectedTab = 1
                vm.toggleAudioRecording()
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && vm.settings.value.volumeDownAsPtt) {
            if (!volumePttActive) {
                volumePttActive = true
                val targetId = vm.selectedDeviceId.value ?: vm.devices.value.firstOrNull()?.id
                if (targetId != null) {
                    vm.beginPushToTalk(targetId)
                }
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && volumePttActive) {
            volumePttActive = false
            vm.endPushToTalk()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_SCAN
            perms += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            perms += Manifest.permission.ACCESS_FINE_LOCATION
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}
