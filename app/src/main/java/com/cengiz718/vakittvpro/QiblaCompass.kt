package com.cengiz718.vakittvpro

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

object QiblaMath {
    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262

    fun calculateQiblaBearing(lat: Double, lon: Double): Float {
        val lat1 = Math.toRadians(lat)
        val lon1 = Math.toRadians(lon)
        val lat2 = Math.toRadians(KAABA_LAT)
        val lon2 = Math.toRadians(KAABA_LON)
        val dLon = lon2 - lon1
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return ((brng + 360.0) % 360.0).toFloat()
    }
}

@Composable
fun QiblaCompassScreen(lat: Double, lon: Double, accentColor: Color, textColor: Color) {
    val context = LocalContext.current
    val qiblaBearing = remember(lat, lon) { QiblaMath.calculateQiblaBearing(lat, lon) }
    var azimuth by remember { mutableStateOf(0f) }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotMatrix = FloatArray(9)
                val orient = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orient)
                azimuth = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (rotSensor != null) {
            sm.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sm.unregisterListener(listener) }
    }

    val needleAngle = qiblaBearing - azimuth

    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Kıble Pusulası (Kâbe Yönü)", color = accentColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Kıble Açısı: ${qiblaBearing.toInt()}° • Cihaz Yönü: ${azimuth.toInt()}°", color = textColor, fontSize = 13.sp)
        Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 10f
                drawCircle(color = accentColor.copy(alpha = 0.25f), radius = radius, center = center)
                rotate(degrees = needleAngle, pivot = center) {
                    drawLine(
                        color = Color(0xFFF59E0B),
                        start = center,
                        end = Offset(center.x, center.y - radius + 16f),
                        strokeWidth = 10f
                    )
                    drawCircle(color = Color(0xFF10B981), radius = 14f, center = Offset(center.x, center.y - radius + 16f))
                }
            }
        }
        Text("Yeşil nokta Kâbe yönünü gösterir.", color = textColor.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}
