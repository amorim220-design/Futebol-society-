package com.example.game.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.data.ReferencePhoto
import com.example.game.engine.AppearancePresets
import com.example.game.engine.PlayerProfile
import com.example.game.engine.closestPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ReferencePanel(update: ((PlayerProfile) -> PlayerProfile) -> Unit) {
    val app = LocalContext.current.applicationContext
    val store = remember(app) { ReferencePhoto(app) }
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var hair by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val applyProfile by rememberUpdatedState(update)
    fun load(action: suspend () -> Bitmap?) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try {
                photo = action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) load { store.replace(uri) }
    }
    LaunchedEffect(store) { load { store.read() } }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            enabled = !busy,
            modifier = Modifier.testTag("select_reference")
        ) { Text(if (photo == null) "Escolher foto" else "Trocar foto") }
        if (photo != null) TextButton(
            onClick = { load { store.remove(); null } }, enabled = !busy
        ) { Text("Remover", color = Color.White) }
    }
    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    if (error) Text("Não foi possível acessar a foto. Tente outra imagem.", color = Color(0xFFFFB5AE))
    val bitmap = photo
    if (bitmap == null) {
        Text("Use uma foto de referência. A prévia fica só neste aparelho.",
            style = MaterialTheme.typography.bodySmall, color = Color(0xFFB8DAFA))
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (isHair in listOf(false, true)) {
                FilterChip(selected = hair == isHair, onClick = { hair = isHair },
                    label = { Text(if (isHair) "Cabelo" else "Pele", color = if (hair == isHair) Color.Black else Color.White) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF75EFC3)))
            }
        }
        Text("Toque na foto para aplicar o tom mais próximo ao modelo 3D.",
            style = MaterialTheme.typography.bodySmall, color = Color.White)
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        Image(image, contentDescription = "Foto de referência do jogador", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF07172A)).testTag("reference_photo")
                .pointerInput(bitmap, hair) {
                    detectTapGestures { tap ->
                        val scale = minOf(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                        val x = (tap.x - size.width / 2f) / scale + bitmap.width / 2f
                        val y = (tap.y - size.height / 2f) / scale + bitmap.height / 2f
                        if (x < 0f || y < 0f || x >= bitmap.width || y >= bitmap.height) return@detectTapGestures
                        val color = bitmap.getPixel(x.toInt(), y.toInt())
                        val preset = closestPreset(color, if (hair) AppearancePresets.hairColors else AppearancePresets.skinTones)
                        applyProfile { if (hair) it.copy(hairColorIdx = preset) else it.copy(skinToneIdx = preset) }
                    }
                })
    }
}
