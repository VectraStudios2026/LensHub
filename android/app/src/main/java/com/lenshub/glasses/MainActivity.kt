package com.lenshub.glasses

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.lenshub.glasses.ui.theme.AccentOrange
import com.lenshub.glasses.ui.theme.BgDark
import com.lenshub.glasses.ui.theme.LensHubTheme
import com.lenshub.glasses.ui.theme.SurfaceDark
import com.lenshub.glasses.ui.theme.TextPrimary
import com.lenshub.glasses.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    private val vm: LensHubViewModel by viewModels()
    private var volumePttActive = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.restartHub()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRuntimePermissions()

        setContent {
            LensHubTheme {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                val banner by vm.statusBanner.collectAsState()

                Scaffold(
                    containerColor = BgDark,
                    bottomBar = {
                        NavigationBar(containerColor = SurfaceDark) {
                            val tabs = listOf(
                                "Hub & PTT" to Icons.Default.Headphones,
                                "Glasses" to Icons.Default.Home,
                                "AI" to Icons.Default.AutoAwesome,
                                "Album" to Icons.Default.PhotoLibrary,
                                "Me" to Icons.Default.Person
                            )
                            tabs.forEachIndexed { idx, (label, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = AccentOrange,
                                        indicatorColor = AccentOrange,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .background(BgDark)
                    ) {
                        AnimatedVisibility(visible = banner != null) {
                            Surface(
                                color = AccentOrange,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = banner ?: "",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }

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
                }
            }
        }
    }

    /**
     * Hardware Push-to-Talk: Holding Volume Down pushes the glasses microphone
     * exclusively to the currently selected device while keeping Listen-All active.
     */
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
