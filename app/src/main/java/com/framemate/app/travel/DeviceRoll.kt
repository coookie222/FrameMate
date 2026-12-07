package com.framemate.app.travel

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * 휴대폰 기울기(도, 시계 방향 +)를 [onRoll]로 계속 알려 준다. 화면에서 사라지면 센서를 끈다.
 * 중력 센서가 없으면 가속도 센서를 부드럽게 걸러서 쓰고, 둘 다 없으면 null.
 * [onPitch]는 앞뒤로 숙인 각도(카메라가 아래를 보면 +)를 같은 방식으로 알려 준다.
 */
@Composable
fun DeviceRollEffect(onPitch: (Float?) -> Unit = {}, onRoll: (Float?) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onRoll)
    val latestPitch by rememberUpdatedState(onPitch)
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gravity = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val sensor = gravity ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            latest(null)
            latestPitch(null)
            onDispose { }
        } else {
            val filter = gravity == null
            var gx = 0f
            var gy = 0f
            var gz = 0f
            var started = false
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    if (!filter || !started) {
                        gx = x; gy = y; gz = z; started = true
                    } else {
                        // 손떨림 가속도를 걸러 중력 방향만 남김
                        gx = gx * 0.85f + x * 0.15f
                        gy = gy * 0.85f + y * 0.15f
                        gz = gz * 0.85f + z * 0.15f
                    }
                    latest(TravelScorer.rollFromGravity(gx, gy))
                    latestPitch(TravelScorer.pitchFromGravity(gy, gz))
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            onDispose {
                manager.unregisterListener(listener)
                latest(null)
                latestPitch(null)
            }
        }
    }
}
