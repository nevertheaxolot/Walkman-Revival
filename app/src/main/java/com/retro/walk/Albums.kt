package com.retro.walk

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import org.json.JSONArray
import org.json.JSONObject

// Álbumes creados por el usuario. Solo guardan referencias: borrar un álbum no borra canciones
data class Album(val id: Long, val name: String, val songs: List<String>) {
    val key get() = "$ALBUM_PREFIX$id"
}

const val ALBUM_PREFIX = "mialbum:"

object Albums {
    var list by mutableStateOf(emptyList<Album>())
    var editing by mutableStateOf<Album?>(null)

    fun load(c: Context) {
        list = runCatching {
            val all = JSONArray(c.getSharedPreferences("albums", 0).getString("list", "[]"))
            (0 until all.length()).map { i ->
                val a = all.getJSONObject(i)
                val s = a.getJSONArray("songs")
                Album(a.getLong("id"), a.getString("name"), (0 until s.length()).map { s.getString(it) })
            }
        }.getOrDefault(emptyList())
    }

    private fun write(c: Context, new: List<Album>) {
        list = new
        val all = JSONArray()
        new.forEach { all.put(JSONObject().put("id", it.id).put("name", it.name).put("songs", JSONArray(it.songs))) }
        c.getSharedPreferences("albums", 0).edit().putString("list", all.toString()).apply()
    }

    fun save(c: Context, a: Album) =
        write(c, if (list.any { it.id == a.id }) list.map { if (it.id == a.id) a else it } else list + a)

    fun delete(c: Context, a: Album) = write(c, list.filter { it.id != a.id })

    fun create() { editing = Album(System.currentTimeMillis(), "", emptyList()) }
}

private val frame = Color(0x55FFFFFF)

// Botón de vidrio negro, igual que el menú de 3 puntos
@Composable
fun GlassButton(text: String, color: Color = Color.White, onClick: () -> Unit) {
    Text(text, Modifier.glass().clickable(onClick = onClick).padding(16.dp, 9.dp), color = color, fontSize = 15.sp, maxLines = 1)
}

// Portada con reflejo, como la del reproductor
@Composable
fun MirrorCover(song: Song?, size: Dp) {
    Column {
        Cover(song, Modifier.size(size).border(1.dp, frame), 320)
        Box(Modifier.padding(top = 3.dp).size(size, size * 0.3f).clipToBounds()) {
            Reflection(song, Modifier.wrapContentHeight(Alignment.Top, unbounded = true).size(size))
        }
    }
}

// Franja negra con el nombre, como en los cuadros de "Mi música"
@Composable
private fun BoxScope.Label(title: String, detail: String) {
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0x99000000)).padding(5.dp)) {
        Text(title, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, fontSize = 12.sp, color = Color.LightGray, maxLines = 1)
    }
}

@Composable
fun AlbumShelf(byUri: Map<String, Song>, open: (Album) -> Unit) {
    val size = 112.dp
    Column(Modifier.fillMaxWidth()) {
        Text("Mis álbumes", Modifier.padding(16.dp, 10.dp), fontSize = 24.sp, fontWeight = FontWeight.Light)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Box(Modifier.size(size).border(1.dp, frame).clickable { Albums.create() }) {
                    Image(painterResource(R.drawable.w_t_albums), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Label("Crear álbum", "Nuevo")
                }
            }
            items(Albums.list, key = { it.id }) { a ->
                val songs = a.songs.mapNotNull { byUri[it] }
                Box(Modifier.clickable { open(a) }) {
                    MirrorCover(songs.firstOrNull(), size)
                    Box(Modifier.size(size)) { Label(a.name, "Canciones: ${songs.size}") }
                }
            }
        }
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(frame))
    }
}

@Composable
fun AlbumHeader(c: Context, a: Album, songs: List<Song>, play: () -> Unit, deleted: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MirrorCover(songs.firstOrNull(), 96.dp)
        Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Canciones: ${songs.size}", fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton("▶ Reproducir", Color(0xFF66E020)) { if (songs.isNotEmpty()) play() }
                GlassButton("Editar") { Albums.editing = a }
            }
            GlassButton("Borrar álbum", Color(0xFFFF6B5E)) { asking = true }
        }
    }
    if (asking) Dialog(onDismissRequest = { asking = false }) {
        Column(Modifier.fillMaxWidth().glass().padding(20.dp)) {
            Text("¿Borrar este álbum?", fontSize = 22.sp, color = Color.White)
            Text("Tus canciones se quedan en el teléfono.", Modifier.padding(vertical = 14.dp), color = Color.LightGray)
            Row(Modifier.fillMaxWidth(), Arrangement.End) {
                Text("Cancelar", Modifier.clickable { asking = false }.padding(14.dp), color = Color.White)
                Text("Borrar", Modifier.clickable { asking = false; Albums.delete(c, a); deleted() }.padding(14.dp), color = Color(0xFFFF6B5E))
            }
        }
    }
}

@Composable
private fun Field(value: String, hint: String, onChange: (String) -> Unit) {
    BasicTextField(value, onChange, Modifier.fillMaxWidth().padding(16.dp, 6.dp),
        textStyle = TextStyle(Color.White, 18.sp), cursorBrush = SolidColor(Color.White), singleLine = true,
        decorationBox = { inner ->
            Box(Modifier.background(Color(0x99000000)).border(1.dp, Color(0x88FFFFFF)).padding(10.dp)) {
                if (value.isEmpty()) Text(hint, color = Color.Gray, fontSize = 18.sp)
                inner()
            }
        })
}

// Pantalla para crear o editar: nombre y canciones (en el orden en que se marcan)
@Composable
fun AlbumEditor(c: Context, songs: List<Song>) {
    val album = Albums.editing ?: return
    var name by remember(album.id) { mutableStateOf(album.name) }
    var chosen by remember(album.id) { mutableStateOf(album.songs) }
    var query by remember(album.id) { mutableStateOf("") }
    val found = songs.filter { "${it.title} ${it.artist} ${it.album}".contains(query, true) }
    BackHandler { Albums.editing = null }
    val pattern = ImageBitmap.imageResource(R.drawable.w_pattern)
    val stripes = remember(pattern) { ShaderBrush(ImageShader(pattern, TileMode.Repeated, TileMode.Repeated)) }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black, 1f to Color(0xFF5A6670))).background(stripes)
            .pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding().displayCutoutPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().background(Color.Black).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico("back", 36.dp) { Albums.editing = null }
                Image(painterResource(R.drawable.w_t_albums), null, Modifier.size(40.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text("Mi música", fontSize = 13.sp)
                    Text(if (album.name.isEmpty()) "Nuevo álbum" else "Editar álbum", fontSize = 24.sp, fontWeight = FontWeight.Light, maxLines = 1)
                }
                GlassButton("Guardar") {
                    when {
                        name.isBlank() -> toast(c, "Ponle un nombre al álbum")
                        chosen.isEmpty() -> toast(c, "Elige al menos una canción")
                        else -> {
                            Albums.save(c, album.copy(name = name.trim(), songs = chosen))
                            Albums.editing = null
                            toast(c, "Álbum guardado")
                        }
                    }
                }
            }
            Field(name, "Nombre del álbum") { name = it }
            Field(query, "Buscar canciones") { query = it }
            Text("Seleccionadas: ${chosen.size}", Modifier.padding(16.dp, 4.dp), fontSize = 13.sp)
            LazyColumn(Modifier.weight(1f)) {
                items(found, key = { it.uri }) { song ->
                    val position = chosen.indexOf(song.uri)
                    val on = position >= 0
                    Row(Modifier.fillMaxWidth().background(if (on) Color(0x552F8FD0) else Color.Transparent)
                        .clickable { chosen = if (on) chosen - song.uri else chosen + song.uri }.padding(12.dp, 7.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Cover(song, Modifier.size(44.dp), 112)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(song.title, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, fontSize = 13.sp, maxLines = 1)
                        }
                        Box(Modifier.size(30.dp).glass(), Alignment.Center) {
                            if (on) Text("${position + 1}", fontSize = 14.sp, color = Color(0xFF66E020))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x22FFFFFF)))
                }
            }
        }
    }
}
