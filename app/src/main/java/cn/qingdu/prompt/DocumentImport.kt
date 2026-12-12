package cn.qingdu.prompt

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipFile

internal const val MAX_CHARS = 512 * 1024
internal val TOO_LONG = R.string.long_text
internal val ENCRYPTED = R.string.encrypted
internal class ImportError(val messageId: Int) : Exception()

internal object DocumentImport {
    private const val WORD_LIMIT = 16 * 1024 * 1024
    private val INVALID = R.string.invalid_word
    private val UNSUPPORTED = R.string.unsupported
    private val ole = byteArrayOf(0xd0.toByte(),0xcf.toByte(),0x11,0xe0.toByte(),0xa1.toByte(),0xb1.toByte(),0x1a,0xe1.toByte())
    private val zip = byteArrayOf(0x50,0x4b,3,4)
    private fun ByteArray.starts(prefix:ByteArray) = size>=prefix.size && prefix.indices.all { this[it]==prefix[it] }

    fun read(context: Context, uri: Uri): Script {
        if (uri.scheme != "content") throw ImportError(R.string.use_picker)
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                if(it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull().orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()
        val temp = File.createTempFile("import-", ".tmp", context.cacheDir)
        try {
            val header = ByteArray(8)
            val length = resolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val block = ByteArray(16384)
                    var total = 0
                    while (true) {
                        val n = input.read(block)
                        if (n < 0) break
                        if (total < 8) block.copyInto(header,total,0,minOf(8-total,n))
                        total += n
                        if (total > WORD_LIMIT) throw ImportError(R.string.too_large)
                        output.write(block,0,n)
                    }
                    total
                }
            } ?: throw ImportError(R.string.download_first)
            val text = when {
                header.starts(ole) || header.starts(zip) -> try {
                    if (header.starts(ole)) BinaryWord.extract(temp.readBytes()) else readDocx(temp)
                } catch (e:ImportError) { throw e }
                  catch (_:Exception) { throw ImportError(INVALID) }
                ext in listOf("doc","docx") -> throw ImportError(INVALID)
                ext in listOf("txt","md","markdown","text") ||
                    resolver.getType(uri)?.startsWith("text/")==true -> {
                    if(length > MAX_CHARS) throw ImportError(R.string.text_limit)
                    decodeText(temp.readBytes())
                }
                else -> throw ImportError(UNSUPPORTED)
            }.replace("\r\n","\n").replace('\r','\n').trim()
            if (text.isBlank()) throw ImportError(R.string.no_text)
            if ('\u0000' in text) throw ImportError(UNSUPPORTED)
            if (text.length > MAX_CHARS) throw ImportError(TOO_LONG)
            return Script(title=name.substringBeforeLast('.').take(100),body=text,art=(0..3).random())
        } finally { temp.delete() }
    }

    private fun decodeText(bytes:ByteArray): String {
        if(bytes.starts(byteArrayOf(-1,-2)) || bytes.starts(byteArrayOf(-2,-1))) return bytes.toString(Charsets.UTF_16)
        val utf = bytes.toString(Charsets.UTF_8)
        return if ('�' in utf) bytes.toString(Charset.forName("GB18030")) else utf.removePrefix("\uFEFF")
    }

    // Only read the body part. Never extract attachments or follow relationships.
    private fun readDocx(file:File):String = ZipFile(file).use { archive ->
        val entry = archive.getEntry("word/document.xml") ?: throw ImportError(INVALID)
        if (entry.size > WORD_LIMIT) throw ImportError(TOO_LONG)
        archive.getInputStream(entry).use { source ->
            val xml = Xml.newPullParser()
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true)
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false)
            xml.setInput(LimitedXml(source),null)
            val out = StringBuilder()
            var skip = 0
            var body = false
            while (xml.nextToken()!=XmlPullParser.END_DOCUMENT) {
                if (xml.eventType==XmlPullParser.DOCDECL || xml.depth>128) throw ImportError(INVALID)
                if (skip>0) {
                    if (xml.eventType==XmlPullParser.END_TAG && xml.depth==skip) skip=0
                    continue
                }
                if (xml.eventType!=XmlPullParser.START_TAG && xml.eventType!=XmlPullParser.END_TAG) continue
                if (xml.namespace=="http://schemas.openxmlformats.org/markup-compatibility/2006" &&
                    xml.name=="Fallback" && xml.eventType==XmlPullParser.START_TAG) { skip=xml.depth; continue }
                if (xml.namespace!="http://schemas.openxmlformats.org/wordprocessingml/2006/main" &&
                    xml.namespace!="http://purl.oclc.org/ooxml/wordprocessingml/main") continue
                if (xml.name=="body") {body=xml.eventType==XmlPullParser.START_TAG;continue}
                if (!body) continue
                if (xml.eventType==XmlPullParser.START_TAG) when(xml.name) {
                    "del","moveFrom" -> skip=xml.depth
                    "t" -> out.append(xml.nextText())
                    "tab" -> out.append('\t')
                    "br","cr" -> out.append('\n')
                    "noBreakHyphen" -> out.append('-')
                } else if(xml.name=="p") out.append('\n')
                if (out.length>MAX_CHARS) throw ImportError(TOO_LONG)
            }
            out.toString()
        }
    }

    private class LimitedXml(source:InputStream):FilterInputStream(source) {
        private var remaining = WORD_LIMIT
        private fun count(n:Int) {
            if (n>0) remaining-=n
            if (remaining<0) throw ImportError(TOO_LONG)
        }
        override fun read():Int = super.read().also { if(it>=0) count(1) }
        override fun read(b:ByteArray,off:Int,len:Int):Int = super.read(b,off,len).also { count(it) }
    }
}
