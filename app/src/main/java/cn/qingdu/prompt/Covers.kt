package cn.qingdu.prompt

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

// Keep a downsampled private copy. No persistent access to the user's album.
class Covers(private val context:Context) {
    private val dir=File(context.filesDir,"covers")
    private fun file(key:String)=File(dir,"$key.jpg")
    private val cache=object : android.util.LruCache<String,Bitmap>(12*1024*1024) {
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    fun remove(key:String) {
        cache.remove(key)
        file(key).delete()
    }
    fun read(key:String):Bitmap? = cache.get(key) ?: BitmapFactory.decodeFile(file(key).path)?.also { cache.put(key,it) }

    fun save(uri:Uri):String {
        val resolver=context.contentResolver
        val image=if(Build.VERSION.SDK_INT>=28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)) { decoder,info,_ ->
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                val w=info.size.width
                val h=info.size.height
                val scale=max(w,h)/1024f
                if(scale>1f) decoder.setTargetSize(max(1,(w/scale).toInt()),max(1,(h/scale).toInt()))
            }
        } else {
            val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
            resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,opts) }
            require(opts.outWidth>0 && opts.outHeight>0)
            opts.inJustDecodeBounds=false
            while(max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1024) opts.inSampleSize*=2
            val bitmap=resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,opts) }!!
            val orientation=runCatching {
                resolver.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1) }
            }.getOrDefault(1)
            val transform=Matrix().apply {
                when(orientation) {
                    2 -> setScale(-1f,1f)
                    3 -> setRotate(180f)
                    4 -> setScale(1f,-1f)
                    5 -> {setRotate(90f);postScale(-1f,1f)}
                    6 -> setRotate(90f)
                    7 -> {setRotate(-90f);postScale(-1f,1f)}
                    8 -> setRotate(-90f)
                }
            }
            if(transform.isIdentity) bitmap else Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,transform,true)
        }
        val key=UUID.randomUUID().toString()
        dir.mkdirs()
        try {
            file(key).outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG,90,it)) }
            cache.put(key,image)
            return key
        } catch(e:Exception) {
            remove(key)
            throw e
        }
    }
}

@Composable
fun ScriptCover(store:Store,script:Script,modifier:Modifier,hero:Boolean=false) {
    val coverId=script.cover
    val photo=key(coverId) {
        produceState<Bitmap?>(null,coverId) {
            if(coverId.isNotBlank()) value=withContext(Dispatchers.IO) { store.covers.read(coverId) }
        }.value
    }
    if(photo==null) Scenery(script.art,modifier,hero)
    else Box(modifier) {
        Image(photo.asImageBitmap(),null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
        if(hero) Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to Paper, .48f to Paper.copy(alpha=.91f), .82f to Paper.copy(alpha=.47f),1f to Color.Transparent)))
    }
}
